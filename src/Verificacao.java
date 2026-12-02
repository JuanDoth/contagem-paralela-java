import java.nio.charset.StandardCharsets;
import java.util.Arrays;

// Confere se Serial, CPU paralela e GPU contam igual em textos de borda
// (maiúsculas, pontuação, acentos, palavra no início/fim e cortada na fronteira dos blocos).
public final class Verificacao {

    private Verificacao() {
    }

    public static void executar() throws Exception {
        String[] palavras = {"de", "ação", "casa"};
        ParallelGPU gpu = null;
        try {
            gpu = new ParallelGPU();
            System.out.println("GPU: " + gpu.nome());
        } catch (Throwable e) {
            System.out.println("GPU indisponível (" + e + "): verificando apenas CPU.");
        }
        int casos = 0;
        int falhasSerial = 0;
        int falhasCpu = 0;
        int falhasGpu = 0;
        try {
            // o preenchimento varia de 0 a 600 bytes para cruzar várias fronteiras de bloco (256 e 512)
            for (int pad = 0; pad <= 600; pad++) {
                String s = "De, " + "a".repeat(pad) + " de. Ação! coração informação (casa) "
                        + "x".repeat(pad % 13) + " DE\nCasa,ação-de \"de\" desde dê de";
                for (String w : palavras) {
                    byte[] t = Texto.normalizar(s);
                    byte[] p = Texto.palavra(w);
                    long esperado = esperado(t, p);
                    casos++;
                    if (SerialCPU.executar(t, p).ocorrencias() != esperado) {
                        falhasSerial++;
                    }
                    for (int th : new int[] {2, 3, 8}) {
                        if (ParallelCPU.executar(t, p, th).ocorrencias() != esperado) {
                            falhasCpu++;
                        }
                    }
                    if (gpu != null) {
                        for (int l : gpu.locaisSuportados()) {
                            if (gpu.executar(t, p, l).ocorrencias() != esperado) {
                                falhasGpu++;
                            }
                        }
                    }
                }
            }
        } finally {
            if (gpu != null) {
                gpu.close();
            }
        }
        System.out.println("Casos de teste: " + casos);
        System.out.println("Falhas SerialCPU: " + falhasSerial + " | ParallelCPU: " + falhasCpu
                + " | ParallelGPU: " + (gpu == null ? "não testado" : String.valueOf(falhasGpu)));
        boolean ok = falhasSerial + falhasCpu + falhasGpu == 0;
        System.out.println(ok ? "VERIFICAÇÃO OK: todos os métodos contam igual." : "VERIFICAÇÃO FALHOU.");
    }

    // Referência independente do algoritmo testado: divide o texto normalizado por espaços.
    private static long esperado(byte[] t, byte[] p) {
        String palavra = new String(p, StandardCharsets.UTF_8);
        return Arrays.stream(new String(t, StandardCharsets.UTF_8).split(" +")).filter(palavra::equals).count();
    }
}
