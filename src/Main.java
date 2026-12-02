import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class Main {

    public static void main(String[] argv) {
        try {
            executar(argv);
        } catch (NoSuchFileException e) {
            erro("Arquivo ou pasta não encontrado: " + e.getFile());
        } catch (IllegalArgumentException | IOException e) {
            erro(e.getMessage());
        } catch (Exception e) {
            erro("Falha inesperada: " + e);
        }
    }

    private static void erro(String msg) {
        System.err.println("Erro: " + msg);
        System.exit(1);
    }

    private static void executar(String[] argv) throws Exception {
        List<String> a = new ArrayList<>(Arrays.asList(argv));
        boolean janela = a.remove("--janela");
        if (!janela) {
            System.setProperty("java.awt.headless", "true");
        }
        if (a.isEmpty()) {
            uso();
            return;
        }
        switch (a.get(0)) {
            case "gerar" -> GeradorTexto.gerarPadrao(Path.of(opt(a, 1, "dados")));
            case "verificar" -> Verificacao.executar();
            case "contar" -> contar(a);
            case "benchmark" -> Benchmark.executar(Path.of(opt(a, 1, "dados")), Path.of("resultados"),
                    opt(a, 2, "a"), inteiro(opt(a, 3, "5"), "amostras", 3), janela);
            default -> uso();
        }
    }

    private static String opt(List<String> a, int i, String padrao) {
        return a.size() > i ? a.get(i) : padrao;
    }

    private static int inteiro(String valor, String nome, int minimo) {
        try {
            int v = Integer.parseInt(valor.trim());
            if (v >= minimo) {
                return v;
            }
        } catch (NumberFormatException e) {
            // cai na mensagem abaixo
        }
        throw new IllegalArgumentException("O valor de '" + nome + "' deve ser um inteiro >= " + minimo
                + " (recebido: '" + valor + "').");
    }

    private static void contar(List<String> a) throws Exception {
        if (a.size() < 3) {
            uso();
            return;
        }
        Path arquivo = Path.of(a.get(1));
        if (!Files.isRegularFile(arquivo)) {
            throw new IllegalArgumentException("Arquivo não encontrado: " + arquivo);
        }
        int threads = a.size() > 3 ? inteiro(a.get(3), "threads", 1) : Runtime.getRuntime().availableProcessors();
        byte[] t = Texto.carregar(arquivo);
        byte[] p = Texto.palavra(a.get(2));

        SerialCPU.executar(t, p); // aquecimento
        imprimir("SerialCPU", SerialCPU.executar(t, p));
        ParallelCPU.executar(t, p, threads);
        imprimir("ParallelCPU", ParallelCPU.executar(t, p, threads));

        try (ParallelGPU gpu = new ParallelGPU()) {
            int l = gpu.localPadrao();
            gpu.executar(t, p, l); // aquecimento
            imprimir("ParallelGPU", gpu.executar(t, p, l));
        } catch (Throwable e) {
            System.out.println("ParallelGPU: indisponível (" + e + ")");
        }
    }

    private static void imprimir(String nome, Resultado r) {
        System.out.printf(Locale.ROOT, "%s: %d ocorrências em %.2f ms%n", nome, r.ocorrencias(), r.tempoMs());
    }

    private static void uso() {
        System.out.println("""
                Uso:
                  Main gerar [pasta=dados]
                  Main verificar
                  Main contar <arquivo.txt> <palavra> [threads]
                  Main benchmark [pasta=dados] [palavra=a] [amostras=5, mínimo 3] [--janela]
                (veja build.sh/run.sh ou build.bat/run.bat)""");
    }
}
