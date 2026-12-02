import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;

// Pré-processamento (fora do tempo medido): minúsculas e tudo que não é letra/dígito vira espaço.
public final class Texto {

    private Texto() {
    }

    public static byte[] carregar(Path arquivo) throws IOException {
        byte[] bruto = Files.readAllBytes(arquivo);
        String s;
        try {
            s = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bruto)).toString();
        } catch (CharacterCodingException e) {
            s = new String(bruto, StandardCharsets.ISO_8859_1);
        }
        return normalizar(s);
    }

    public static byte[] normalizar(String s) {
        s = Normalizer.normalize(s, Normalizer.Form.NFC);
        StringBuilder sb = new StringBuilder(s.length());
        s.codePoints().forEach(cp -> {
            if (Character.isLetterOrDigit(cp)) {
                sb.appendCodePoint(Character.toLowerCase(cp));
            } else {
                sb.append(' ');
            }
        });
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] palavra(String p) {
        String n = new String(normalizar(p.trim()), StandardCharsets.UTF_8).trim();
        if (n.isEmpty() || n.indexOf(' ') >= 0) {
            throw new IllegalArgumentException("Informe uma única palavra (apenas letras/dígitos): '" + p + "'");
        }
        return n.getBytes(StandardCharsets.UTF_8);
    }
}
