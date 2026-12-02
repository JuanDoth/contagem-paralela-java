import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;

// Gera textos sintéticos reprodutíveis: "zipf" (palavras comuns frequentes) e "uniforme".
public final class GeradorTexto {

    private GeradorTexto() {
    }

    static final String[] VOCAB = {
        "de", "a", "o", "que", "e", "do", "da", "em", "um", "para", "é", "com", "não", "uma", "os", "no",
        "se", "na", "por", "mais", "as", "dos", "como", "mas", "foi", "ao", "ele", "das", "tem", "seu",
        "sua", "ou", "ser", "quando", "muito", "nos", "já", "está", "eu", "também", "só", "pelo", "pela",
        "até", "isso", "ela", "entre", "era", "depois", "sem", "mesmo", "aos", "ter", "seus", "quem",
        "nas", "me", "esse", "eles", "você", "foram", "essa", "nem", "suas", "meu", "minha", "têm",
        "tempo", "dados", "texto", "palavra", "busca", "sistema", "programa", "processamento", "paralelo",
        "algoritmo", "memória", "desempenho", "execução", "arquivo", "contagem", "resultado", "análise",
        "linguagem", "núcleo", "eficiência", "aplicação", "pesquisa", "tecnologia", "informação", "rede",
        "cidade", "pessoa", "trabalho", "história", "mundo", "vida", "casa", "país", "governo", "escola",
        "livro", "água", "ação", "paixão", "coração", "são", "ninguém", "além", "então", "porque",
        "problema", "forma", "parte", "caso", "ano", "dia", "vez", "lugar", "momento", "grupo"
    };

    public static void gerarPadrao(Path pasta) throws IOException {
        Files.createDirectories(pasta);
        System.out.println("Gerando textos de teste em " + pasta.toAbsolutePath() + " ...");
        gerar(pasta.resolve("zipf_100KB.txt"), 100L << 10, true, 1);
        gerar(pasta.resolve("zipf_1MB.txt"), 1L << 20, true, 2);
        gerar(pasta.resolve("zipf_10MB.txt"), 10L << 20, true, 3);
        gerar(pasta.resolve("zipf_50MB.txt"), 50L << 20, true, 4);
        gerar(pasta.resolve("uniforme_10MB.txt"), 10L << 20, false, 5);
    }

    public static void gerar(Path destino, long bytes, boolean zipf, long semente) throws IOException {
        Random rnd = new Random(semente);
        double[] acum = new double[VOCAB.length];
        double soma = 0;
        for (int i = 0; i < VOCAB.length; i++) {
            soma += zipf ? 1.0 / (i + 1) : 1.0;
            acum[i] = soma;
        }
        long escritos = 0;
        StringBuilder sb = new StringBuilder();
        try (Writer w = new BufferedWriter(new OutputStreamWriter(Files.newOutputStream(destino),
                StandardCharsets.UTF_8), 1 << 16)) {
            while (escritos < bytes) {
                sb.setLength(0);
                int nPal = 8 + rnd.nextInt(13);
                for (int i = 0; i < nPal; i++) {
                    int idx = Arrays.binarySearch(acum, rnd.nextDouble() * soma);
                    if (idx < 0) {
                        idx = -idx - 1;
                    }
                    String pal = VOCAB[Math.min(idx, VOCAB.length - 1)];
                    if (i == 0) {
                        pal = Character.toUpperCase(pal.charAt(0)) + pal.substring(1);
                    }
                    sb.append(pal);
                    if (i == nPal - 1) {
                        sb.append(rnd.nextInt(4) == 0 ? ".\n" : ". ");
                    } else {
                        sb.append(rnd.nextInt(12) == 0 ? ", " : " ");
                    }
                }
                String s = sb.toString();
                w.write(s);
                escritos += s.getBytes(StandardCharsets.UTF_8).length;
            }
        }
    }
}
