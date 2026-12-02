import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

// Versão paralela: pool fixo de threads, cada uma conta uma parte do texto.
public final class ParallelCPU {

    private ParallelCPU() {
    }

    public static Resultado executar(byte[] texto, byte[] palavra, int threads) throws Exception {
        long t0 = System.nanoTime();
        if (threads < 1) {
            throw new IllegalArgumentException("O número de threads deve ser maior que zero (recebido: " + threads + ").");
        }
        final int n = texto.length;
        final int tam = (n + threads - 1) / threads;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        long total = 0;
        try {
            List<Future<Long>> futuros = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                final int ini = i * tam;
                final int fim = Math.min(n, ini + tam);
                if (ini >= n) {
                    break;
                }
                Callable<Long> tarefa = () -> SerialCPU.contarIntervalo(texto, palavra, ini, fim);
                futuros.add(pool.submit(tarefa));
            }
            for (Future<Long> f : futuros) {
                total += f.get();
            }
        } finally {
            pool.shutdown();
        }
        double ms = (System.nanoTime() - t0) / 1e6;
        return new Resultado(total, ms, Double.NaN);
    }
}
