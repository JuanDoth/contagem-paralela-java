import static org.jocl.CL.*;

import java.util.ArrayList;
import java.util.List;
import org.jocl.CL;
import org.jocl.Pointer;
import org.jocl.Sizeof;
import org.jocl.cl_command_queue;
import org.jocl.cl_context;
import org.jocl.cl_context_properties;
import org.jocl.cl_device_id;
import org.jocl.cl_event;
import org.jocl.cl_kernel;
import org.jocl.cl_mem;
import org.jocl.cl_platform_id;
import org.jocl.cl_program;

// Versão paralela na GPU (OpenCL/JOCL). Cada work-item conta as palavras que começam no seu bloco.
// A inicialização não entra no tempo; entram cópia para a GPU, kernel, leitura e soma dos parciais.
public final class ParallelGPU implements AutoCloseable {

    static final int BYTES_POR_ITEM = 256;

    private static final String KERNEL =
            "inline int ePalavra(uchar c) {\n"
          + "    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c >= 128;\n"
          + "}\n"
          + "__kernel void contar(__global const uchar* t, const int n,\n"
          + "                     __global const uchar* p, const int plen,\n"
          + "                     const int bloco, __global int* saida) {\n"
          + "    int gid = get_global_id(0);\n"
          + "    long ini64 = (long)gid * bloco;\n"
          + "    if (ini64 >= n) { saida[gid] = 0; return; }\n"
          + "    int i = (int)ini64;\n"
          + "    int fim = min(i + bloco, n);\n"
          + "    int cont = 0;\n"
          + "    while (i < fim) {\n"
          + "        if (ePalavra(t[i]) && (i == 0 || !ePalavra(t[i - 1]))) {\n"
          + "            int j = i + 1;\n"
          + "            while (j < n && ePalavra(t[j])) j++;\n"
          + "            if (j - i == plen) {\n"
          + "                int ok = 1;\n"
          + "                for (int k = 0; k < plen; k++) { if (t[i + k] != p[k]) { ok = 0; break; } }\n"
          + "                cont += ok;\n"
          + "            }\n"
          + "            i = j;\n"
          + "        } else {\n"
          + "            i++;\n"
          + "        }\n"
          + "    }\n"
          + "    saida[gid] = cont;\n"
          + "}\n";

    private cl_device_id dispositivo;
    private cl_context contexto;
    private cl_command_queue fila;
    private cl_program programa;
    private cl_kernel kernel;
    private String nomeDispositivo;
    private long limiteGrupo;
    private long maxAlocacao;

    // Usa a primeira GPU OpenCL encontrada (-Dopencl.tipo=ALL aceita qualquer dispositivo).
    public ParallelGPU() {
        CL.setExceptionsEnabled(true);
        long tipo = "ALL".equalsIgnoreCase(System.getProperty("opencl.tipo", "GPU"))
                ? CL_DEVICE_TYPE_ALL : CL_DEVICE_TYPE_GPU;

        int[] np = new int[1];
        clGetPlatformIDs(0, null, np);
        cl_platform_id[] plataformas = new cl_platform_id[np[0]];
        clGetPlatformIDs(plataformas.length, plataformas, null);

        cl_platform_id plat = null;
        for (cl_platform_id pl : plataformas) {
            try {
                int[] nd = new int[1];
                clGetDeviceIDs(pl, tipo, 0, null, nd);
                if (nd[0] > 0) {
                    cl_device_id[] ds = new cl_device_id[nd[0]];
                    clGetDeviceIDs(pl, tipo, ds.length, ds, null);
                    plat = pl;
                    dispositivo = ds[0];
                    break;
                }
            } catch (org.jocl.CLException e) {
                // plataforma sem dispositivo do tipo pedido
            }
        }
        if (dispositivo == null) {
            throw new IllegalStateException("Nenhuma GPU com suporte a OpenCL foi encontrada.");
        }

        try {
            nomeDispositivo = textoInfo(dispositivo, CL_DEVICE_NAME);
            maxAlocacao = longInfo(dispositivo, CL_DEVICE_MAX_MEM_ALLOC_SIZE, Sizeof.cl_ulong);
            long maxDispositivo = longInfo(dispositivo, CL_DEVICE_MAX_WORK_GROUP_SIZE, Sizeof.size_t);

            cl_context_properties props = new cl_context_properties();
            props.addProperty(CL_CONTEXT_PLATFORM, plat);
            contexto = clCreateContext(props, 1, new cl_device_id[] {dispositivo}, null, null, null);
            fila = clCreateCommandQueue(contexto, dispositivo, CL_QUEUE_PROFILING_ENABLE, null);
            programa = clCreateProgramWithSource(contexto, 1, new String[] {KERNEL}, null, null);
            try {
                clBuildProgram(programa, 0, null, null, null, null);
            } catch (org.jocl.CLException e) {
                throw new IllegalStateException("Erro ao compilar o kernel OpenCL:\n" + logCompilacao(), e);
            }
            kernel = clCreateKernel(programa, "contar", null);

            // o limite real do work-group é o do KERNEL, que pode ser menor que o do dispositivo
            long[] v = new long[1];
            clGetKernelWorkGroupInfo(kernel, dispositivo, CL_KERNEL_WORK_GROUP_SIZE, Sizeof.size_t, Pointer.to(v), null);
            limiteGrupo = Math.min(maxDispositivo, v[0]);
        } catch (RuntimeException e) {
            close();
            throw e;
        }
    }

    public String nome() {
        return nomeDispositivo;
    }

    // Tamanhos de work-group testados que o kernel realmente suporta neste dispositivo.
    public List<Integer> locaisSuportados() {
        List<Integer> l = new ArrayList<>();
        for (int v : new int[] {32, 64, 128, 256}) {
            if (v <= limiteGrupo) {
                l.add(v);
            }
        }
        if (l.isEmpty()) {
            l.add((int) Math.max(1, limiteGrupo));
        }
        return l;
    }

    public int localPadrao() {
        List<Integer> l = locaisSuportados();
        return l.contains(64) ? 64 : l.get(l.size() - 1);
    }

    public Resultado executar(byte[] texto, byte[] palavra, int local) {
        final int n = texto.length;
        if (local < 1 || local > limiteGrupo) {
            throw new IllegalArgumentException("Work-group " + local + " não suportado (máximo do kernel: "
                    + limiteGrupo + ").");
        }
        if (n == 0) {
            return new Resultado(0, 0, 0);
        }
        if (n > maxAlocacao) {
            throw new IllegalArgumentException("Texto (" + n + " bytes) maior que a alocação máxima da GPU ("
                    + maxAlocacao + " bytes).");
        }

        long t0 = System.nanoTime();
        long itens = (n + BYTES_POR_ITEM - 1L) / BYTES_POR_ITEM;
        long global = ((itens + local - 1) / local) * local;

        cl_mem memTexto = null;
        cl_mem memPalavra = null;
        cl_mem memSaida = null;
        cl_event evento = new cl_event();
        try {
            memTexto = clCreateBuffer(contexto, CL_MEM_READ_ONLY | CL_MEM_COPY_HOST_PTR, n, Pointer.to(texto), null);
            memPalavra = clCreateBuffer(contexto, CL_MEM_READ_ONLY | CL_MEM_COPY_HOST_PTR,
                    palavra.length, Pointer.to(palavra), null);
            memSaida = clCreateBuffer(contexto, CL_MEM_WRITE_ONLY, (long) Sizeof.cl_int * global, null, null);

            clSetKernelArg(kernel, 0, Sizeof.cl_mem, Pointer.to(memTexto));
            clSetKernelArg(kernel, 1, Sizeof.cl_int, Pointer.to(new int[] {n}));
            clSetKernelArg(kernel, 2, Sizeof.cl_mem, Pointer.to(memPalavra));
            clSetKernelArg(kernel, 3, Sizeof.cl_int, Pointer.to(new int[] {palavra.length}));
            clSetKernelArg(kernel, 4, Sizeof.cl_int, Pointer.to(new int[] {BYTES_POR_ITEM}));
            clSetKernelArg(kernel, 5, Sizeof.cl_mem, Pointer.to(memSaida));

            clEnqueueNDRangeKernel(fila, kernel, 1, null, new long[] {global}, new long[] {local}, 0, null, evento);
            clWaitForEvents(1, new cl_event[] {evento});

            int[] parciais = new int[(int) global];
            clEnqueueReadBuffer(fila, memSaida, CL_TRUE, 0, (long) Sizeof.cl_int * global,
                    Pointer.to(parciais), 0, null, null);

            long total = 0;
            for (int v : parciais) {
                total += v;
            }
            double ms = (System.nanoTime() - t0) / 1e6;

            long[] ini = new long[1];
            long[] fim = new long[1];
            clGetEventProfilingInfo(evento, CL_PROFILING_COMMAND_START, Sizeof.cl_ulong, Pointer.to(ini), null);
            clGetEventProfilingInfo(evento, CL_PROFILING_COMMAND_END, Sizeof.cl_ulong, Pointer.to(fim), null);
            return new Resultado(total, ms, (fim[0] - ini[0]) / 1e6);
        } finally {
            clReleaseEvent(evento);
            if (memTexto != null) {
                clReleaseMemObject(memTexto);
            }
            if (memPalavra != null) {
                clReleaseMemObject(memPalavra);
            }
            if (memSaida != null) {
                clReleaseMemObject(memSaida);
            }
        }
    }

    @Override
    public void close() {
        if (kernel != null) {
            clReleaseKernel(kernel);
            kernel = null;
        }
        if (programa != null) {
            clReleaseProgram(programa);
            programa = null;
        }
        if (fila != null) {
            clReleaseCommandQueue(fila);
            fila = null;
        }
        if (contexto != null) {
            clReleaseContext(contexto);
            contexto = null;
        }
    }

    private String logCompilacao() {
        long[] tam = new long[1];
        clGetProgramBuildInfo(programa, dispositivo, CL_PROGRAM_BUILD_LOG, 0, null, tam);
        byte[] log = new byte[(int) tam[0]];
        clGetProgramBuildInfo(programa, dispositivo, CL_PROGRAM_BUILD_LOG, log.length, Pointer.to(log), null);
        return new String(log);
    }

    private static String textoInfo(cl_device_id dev, int parametro) {
        long[] tam = new long[1];
        clGetDeviceInfo(dev, parametro, 0, null, tam);
        byte[] buf = new byte[(int) tam[0]];
        clGetDeviceInfo(dev, parametro, buf.length, Pointer.to(buf), null);
        return new String(buf, 0, buf.length - 1).trim();
    }

    private static long longInfo(cl_device_id dev, int parametro, int tamanhoTipo) {
        long[] v = new long[1];
        clGetDeviceInfo(dev, parametro, tamanhoTipo, Pointer.to(v), null);
        return v[0];
    }
}
