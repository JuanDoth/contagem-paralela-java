import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// Executa Serial, ParallelCPU (varia threads) e ParallelGPU (varia work-group) e grava CSVs, PNGs e RESULTADOS.md.
public final class Benchmark {

    static final int MIN_AMOSTRAS = 3;

    record Medicao(String arquivo, long bytes, String palavra, String metodo, String config,
                   int amostra, long ocorrencias, double tempoMs, double kernelMs) {
    }

    record Resumo(String arquivo, long bytes, String metodo, String config, int n, double media,
                  double desvio, double min, double max, double kernelMedia, long ocorrencias,
                  double speedup) {
    }

    interface Execucao {
        Resultado run() throws Exception;
    }

    private Benchmark() {
    }

    public static void executar(Path dados, Path saida, String palavra, int amostras, boolean janela)
            throws Exception {
        if (amostras < MIN_AMOSTRAS) {
            throw new IllegalArgumentException("O número de amostras deve ser no mínimo " + MIN_AMOSTRAS
                    + " (recebido: " + amostras + ").");
        }
        final byte[] p = Texto.palavra(palavra);
        List<Path> arquivos = listar(dados);
        if (arquivos.isEmpty()) {
            GeradorTexto.gerarPadrao(dados);
            arquivos = listar(dados);
        }
        final int nucleos = Runtime.getRuntime().availableProcessors();
        final List<Integer> threads = configThreads(nucleos);

        final ParallelGPU gpu = tentarGpu();
        final List<Integer> locais = gpu == null ? List.of() : gpu.locaisSuportados();
        final int localPadrao = gpu == null ? 0 : gpu.localPadrao();

        System.out.println("Núcleos lógicos: " + nucleos + " | threads testadas: " + threads);
        System.out.println("GPU: " + (gpu == null ? "indisponível" : gpu.nome() + " | work-groups: " + locais));
        System.out.println("Palavra: '" + palavra + "' | amostras por configuração: " + amostras);

        List<Medicao> med = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        try {
            for (Path a : arquivos) {
                final byte[] t = Texto.carregar(a);
                final String nome = a.getFileName().toString().replaceFirst("(?i)\\.txt$", "");
                final long bytes = Files.size(a);
                System.out.println("\n== " + nome + " (" + tamanho(bytes) + ") ==");

                medir(med, nome, bytes, palavra, "SerialCPU", "-", amostras, () -> SerialCPU.executar(t, p));
                for (int th : threads) {
                    medir(med, nome, bytes, palavra, "ParallelCPU", "threads=" + th, amostras,
                            () -> ParallelCPU.executar(t, p, th));
                }
                if (gpu != null) {
                    for (int l : locais) {
                        try {
                            medir(med, nome, bytes, palavra, "ParallelGPU", "local=" + l, amostras,
                                    () -> gpu.executar(t, p, l));
                        } catch (Exception e) {
                            String msg = nome + ": ParallelGPU local=" + l + " falhou e foi descartada (" + e.getMessage() + ")";
                            System.out.println("  AVISO: " + msg);
                            avisos.add(msg);
                        }
                    }
                }
            }
        } finally {
            if (gpu != null) {
                gpu.close();
            }
        }

        final boolean gpuComDados = med.stream().anyMatch(m -> m.metodo().equals("ParallelGPU"));
        if (gpu == null) {
            avisos.add("GPU/OpenCL indisponível: resultados e gráfico da GPU não foram gerados.");
        } else if (!gpuComDados) {
            avisos.add("Nenhuma execução da GPU foi concluída: resultados e gráfico da GPU não foram gerados.");
        }
        avisos.addAll(verificarConsistencia(med));

        Files.createDirectories(saida.resolve("graficos"));
        gravarCsvMedicoes(med, saida.resolve("medicoes.csv"));
        List<Resumo> resumos = resumir(med);
        gravarCsvResumo(resumos, saida.resolve("resumo.csv"));

        Map<String, Grafico> graficos = criarGraficos(resumos, nucleos, threads, locais, localPadrao, gpuComDados);
        for (var e : graficos.entrySet()) {
            e.getValue().salvarPng(saida.resolve("graficos").resolve(e.getKey()), 1000, 600);
        }
        gravarMarkdown(resumos, saida.resolve("RESULTADOS.md"), palavra, amostras, nucleos,
                gpu == null ? null : gpu.nome(), new ArrayList<>(graficos.keySet()), avisos);

        System.out.println();
        avisos.forEach(a -> System.out.println("AVISO: " + a));
        System.out.println("Arquivos gerados em " + saida.toAbsolutePath()
                + ": medicoes.csv, resumo.csv, RESULTADOS.md, graficos/ (" + graficos.size() + " gráficos)");
        if (janela) {
            Grafico.mostrarJanela(new ArrayList<>(graficos.values()));
        }
    }

    // As amostras só são gravadas se TODAS concluírem, para não deixar configurações incompletas nos CSVs.
    private static void medir(List<Medicao> out, String arq, long bytes, String pal, String metodo,
                              String cfg, int amostras, Execucao ex) throws Exception {
        ex.run(); // aquecimento descartado (JIT / driver)
        List<Medicao> tmp = new ArrayList<>();
        double soma = 0;
        long oc = 0;
        for (int s = 1; s <= amostras; s++) {
            Resultado r = ex.run();
            tmp.add(new Medicao(arq, bytes, pal, metodo, cfg, s, r.ocorrencias(), r.tempoMs(), r.kernelMs()));
            soma += r.tempoMs();
            oc = r.ocorrencias();
        }
        out.addAll(tmp);
        System.out.printf(Locale.ROOT, "  %-12s %-11s %9d ocorrências | média %.3f ms%n", metodo, cfg, oc, soma / amostras);
    }

    private static ParallelGPU tentarGpu() {
        try {
            return new ParallelGPU();
        } catch (Throwable e) {
            System.out.println("GPU/OpenCL indisponível (" + e + "). Seguindo apenas com CPU.");
            return null;
        }
    }

    // Potências de 2 até 2x o número de núcleos lógicos, mais o próprio número de núcleos.
    static List<Integer> configThreads(int nucleos) {
        TreeSet<Integer> s = new TreeSet<>();
        for (int t = 1; t <= 2 * nucleos; t *= 2) {
            s.add(t);
        }
        s.add(nucleos);
        return new ArrayList<>(s);
    }

    private static List<Path> listar(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return new ArrayList<>();
        }
        try (Stream<Path> st = Files.list(dir)) {
            return st.filter(f -> f.getFileName().toString().toLowerCase().endsWith(".txt"))
                    .sorted((a, b) -> {
                        try {
                            return Long.compare(Files.size(a), Files.size(b));
                        } catch (IOException e) {
                            return 0;
                        }
                    }).collect(Collectors.toList());
        }
    }

    // Compara toda amostra com a contagem da execução serial do mesmo arquivo e diz quem divergiu.
    private static List<String> verificarConsistencia(List<Medicao> med) {
        Map<String, Long> serial = new HashMap<>();
        for (Medicao m : med) {
            if (m.metodo().equals("SerialCPU")) {
                serial.putIfAbsent(m.arquivo(), m.ocorrencias());
            }
        }
        TreeSet<String> div = new TreeSet<>();
        for (Medicao m : med) {
            Long ref = serial.get(m.arquivo());
            if (ref != null && ref.longValue() != m.ocorrencias()) {
                div.add("DIVERGÊNCIA em " + m.arquivo() + ": " + m.metodo() + " " + m.config() + " contou "
                        + m.ocorrencias() + " (serial: " + ref + ")");
            }
        }
        if (div.isEmpty()) {
            System.out.println("\nVerificação: todos os métodos e configurações contaram o mesmo valor em cada arquivo.");
        }
        return new ArrayList<>(div);
    }

    private static List<Resumo> resumir(List<Medicao> med) {
        Map<String, List<Medicao>> grupos = new LinkedHashMap<>();
        for (Medicao m : med) {
            grupos.computeIfAbsent(m.arquivo() + "|" + m.metodo() + "|" + m.config(), k -> new ArrayList<>()).add(m);
        }
        Map<String, Double> serial = new HashMap<>();
        for (List<Medicao> g : grupos.values()) {
            if (g.get(0).metodo().equals("SerialCPU")) {
                serial.put(g.get(0).arquivo(), media(g.stream().mapToDouble(Medicao::tempoMs).toArray()));
            }
        }
        List<Resumo> res = new ArrayList<>();
        for (List<Medicao> g : grupos.values()) {
            Medicao m0 = g.get(0);
            double[] t = g.stream().mapToDouble(Medicao::tempoMs).toArray();
            double[] k = g.stream().mapToDouble(Medicao::kernelMs).toArray();
            double mt = media(t);
            double sp = serial.containsKey(m0.arquivo()) ? serial.get(m0.arquivo()) / mt : Double.NaN;
            res.add(new Resumo(m0.arquivo(), m0.bytes(), m0.metodo(), m0.config(), t.length, mt, desvio(t),
                    Arrays.stream(t).min().orElse(Double.NaN), Arrays.stream(t).max().orElse(Double.NaN),
                    media(k), m0.ocorrencias(), sp));
        }
        return res;
    }

    static double media(double[] v) {
        double s = 0;
        for (double d : v) {
            s += d;
        }
        return v.length == 0 ? Double.NaN : s / v.length;
    }

    // desvio padrão amostral (n-1)
    static double desvio(double[] v) {
        if (v.length < 2) {
            return 0;
        }
        double m = media(v);
        double s = 0;
        for (double d : v) {
            s += (d - m) * (d - m);
        }
        return Math.sqrt(s / (v.length - 1));
    }

    private static String num(double d) {
        return Double.isNaN(d) ? "" : String.format(Locale.ROOT, "%.4f", d);
    }

    private static void gravarCsvMedicoes(List<Medicao> med, Path destino) throws IOException {
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(destino, StandardCharsets.UTF_8))) {
            w.println("arquivo,tamanho_bytes,palavra,metodo,configuracao,amostra,ocorrencias,tempo_ms,kernel_ms");
            for (Medicao m : med) {
                w.println(String.join(",", m.arquivo(), String.valueOf(m.bytes()), m.palavra(), m.metodo(),
                        m.config(), String.valueOf(m.amostra()), String.valueOf(m.ocorrencias()),
                        num(m.tempoMs()), num(m.kernelMs())));
            }
        }
    }

    private static void gravarCsvResumo(List<Resumo> rs, Path destino) throws IOException {
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(destino, StandardCharsets.UTF_8))) {
            w.println("arquivo,tamanho_bytes,metodo,configuracao,amostras,media_ms,desvio_ms,min_ms,max_ms,"
                    + "kernel_medio_ms,ocorrencias,speedup_vs_serial");
            for (Resumo r : rs) {
                w.println(String.join(",", r.arquivo(), String.valueOf(r.bytes()), r.metodo(), r.config(),
                        String.valueOf(r.n()), num(r.media()), num(r.desvio()), num(r.min()), num(r.max()),
                        num(r.kernelMedia()), String.valueOf(r.ocorrencias()), num(r.speedup())));
            }
        }
    }

    private static Resumo achar(List<Resumo> rs, String arq, String metodo, String cfg) {
        for (Resumo r : rs) {
            if (r.arquivo().equals(arq) && r.metodo().equals(metodo) && r.config().equals(cfg)) {
                return r;
            }
        }
        return null;
    }

    // O gráfico da GPU só é criado se houver dados reais de GPU.
    private static Map<String, Grafico> criarGraficos(List<Resumo> rs, int nucleos, List<Integer> threads,
                                                      List<Integer> locais, int localPadrao, boolean temGpu) {
        Map<String, Long> arquivos = new LinkedHashMap<>();
        for (Resumo r : rs) {
            arquivos.putIfAbsent(r.arquivo(), r.bytes());
        }
        List<String> cats = new ArrayList<>();
        for (var e : arquivos.entrySet()) {
            cats.add(e.getKey() + "\n(" + tamanho(e.getValue()) + ")");
        }
        Map<String, Grafico> out = new LinkedHashMap<>();

        List<Grafico.Serie> s1 = new ArrayList<>();
        s1.add(serie("SerialCPU", arquivos, rs, "SerialCPU", "-", false));
        s1.add(serie("ParallelCPU (" + nucleos + " threads)", arquivos, rs, "ParallelCPU", "threads=" + nucleos, false));
        if (temGpu) {
            s1.add(serie("ParallelGPU total (local=" + localPadrao + ")", arquivos, rs, "ParallelGPU", "local=" + localPadrao, false));
            s1.add(serie("ParallelGPU só kernel", arquivos, rs, "ParallelGPU", "local=" + localPadrao, true));
        }
        out.put("01_tempo_por_arquivo.png", new Grafico("Tempo médio por arquivo", "Arquivo de entrada",
                "Tempo (ms) - escala log", cats, s1, false, true));

        List<String> catT = new ArrayList<>();
        for (int t : threads) {
            catT.add(String.valueOf(t));
        }
        List<Grafico.Serie> s2 = new ArrayList<>();
        for (String arq : arquivos.keySet()) {
            double[] v = new double[threads.size()];
            for (int i = 0; i < v.length; i++) {
                Resumo r = achar(rs, arq, "ParallelCPU", "threads=" + threads.get(i));
                v[i] = r == null ? Double.NaN : r.speedup();
            }
            s2.add(new Grafico.Serie(arq, v, null));
        }
        out.put("02_speedup_threads.png", new Grafico("Speedup da CPU paralela vs serial", "Número de threads",
                "Speedup (x)", catT, s2, true, false));

        if (temGpu) {
            List<String> catL = new ArrayList<>();
            for (int l : locais) {
                catL.add(String.valueOf(l));
            }
            List<Grafico.Serie> s3 = new ArrayList<>();
            for (String arq : arquivos.keySet()) {
                double[] v = new double[locais.size()];
                for (int i = 0; i < v.length; i++) {
                    Resumo r = achar(rs, arq, "ParallelGPU", "local=" + locais.get(i));
                    v[i] = r == null ? Double.NaN : r.media();
                }
                s3.add(new Grafico.Serie(arq, v, null));
            }
            out.put("03_gpu_local_size.png", new Grafico("GPU: tempo x tamanho do work-group", "Local work size",
                    "Tempo (ms) - escala log", catL, s3, true, true));
        }
        return out;
    }

    private static Grafico.Serie serie(String nome, Map<String, Long> arquivos, List<Resumo> rs,
                                       String metodo, String cfg, boolean kernel) {
        double[] v = new double[arquivos.size()];
        double[] e = new double[arquivos.size()];
        int i = 0;
        for (String arq : arquivos.keySet()) {
            Resumo r = achar(rs, arq, metodo, cfg);
            v[i] = r == null ? Double.NaN : (kernel ? r.kernelMedia() : r.media());
            e[i] = (r == null || kernel) ? 0 : r.desvio();
            i++;
        }
        return new Grafico.Serie(nome, v, e);
    }

    static String tamanho(long bytes) {
        if (bytes < (1L << 20)) {
            return String.format(Locale.ROOT, "%.0f KB", bytes / 1024.0);
        }
        return String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0);
    }

    private static void gravarMarkdown(List<Resumo> rs, Path destino, String palavra, int amostras, int nucleos,
                                       String gpuNome, List<String> imagens, List<String> avisos) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("# Resultados gerados automaticamente\n\n## Ambiente de teste\n\n");
        sb.append("- Sistema: ").append(System.getProperty("os.name")).append(" ")
                .append(System.getProperty("os.arch")).append("\n");
        sb.append("- Java: ").append(System.getProperty("java.version")).append("\n");
        sb.append("- Núcleos lógicos da CPU: ").append(nucleos).append("\n");
        sb.append("- Memória máxima da JVM: ").append(Runtime.getRuntime().maxMemory() >> 20).append(" MB\n");
        sb.append("- GPU (OpenCL): ").append(gpuNome == null ? "não disponível nesta execução" : gpuNome).append("\n");
        sb.append("- Palavra buscada: `").append(palavra).append("`\n");
        sb.append("- Amostras por configuração: ").append(amostras).append(" (mais 1 execução de aquecimento descartada)\n\n");
        if (!avisos.isEmpty()) {
            sb.append("## Avisos\n\n");
            avisos.forEach(a -> sb.append("- ").append(a).append("\n"));
            sb.append("\n");
        }

        Map<String, List<Resumo>> porArq = new LinkedHashMap<>();
        for (Resumo r : rs) {
            porArq.computeIfAbsent(r.arquivo(), k -> new ArrayList<>()).add(r);
        }
        sb.append("## Tabelas (tempo em ms; média e desvio padrão)\n\n");
        for (var e : porArq.entrySet()) {
            sb.append("### ").append(e.getKey()).append(" (").append(tamanho(e.getValue().get(0).bytes())).append(")\n\n");
            sb.append("| Método | Configuração | Ocorrências | Média (ms) | Desvio (ms) | Mín (ms) | Máx (ms) | Kernel médio (ms) | Speedup vs serial |\n");
            sb.append("|---|---|---:|---:|---:|---:|---:|---:|---:|\n");
            for (Resumo r : e.getValue()) {
                sb.append(String.format(Locale.ROOT, "| %s | %s | %d | %.3f | %.3f | %.3f | %.3f | %s | %s |%n",
                        r.metodo(), r.config(), r.ocorrencias(), r.media(), r.desvio(), r.min(), r.max(),
                        Double.isNaN(r.kernelMedia()) ? "-" : String.format(Locale.ROOT, "%.3f", r.kernelMedia()),
                        Double.isNaN(r.speedup()) ? "-" : String.format(Locale.ROOT, "%.2fx", r.speedup())));
            }
            sb.append("\n");
        }
        sb.append("## Gráficos\n\n");
        for (String img : imagens) {
            sb.append("![").append(img).append("](graficos/").append(img).append(")\n\n");
        }
        Files.writeString(destino, sb.toString(), StandardCharsets.UTF_8);
    }
}
