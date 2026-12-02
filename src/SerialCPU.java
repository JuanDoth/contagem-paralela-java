// Versão serial: um laço percorre o texto e compara cada palavra com a buscada.
public final class SerialCPU {

    private SerialCPU() {
    }

    static boolean ePalavra(byte b) {
        return (b >= 'a' && b <= 'z') || (b >= '0' && b <= '9') || b < 0;
    }

    // Conta as palavras que COMEÇAM em [ini, fim); assim os blocos paralelos não duplicam nem perdem palavras cortadas.
    static long contarIntervalo(byte[] t, byte[] p, int ini, int fim) {
        final int n = t.length;
        long cont = 0;
        int i = ini;
        while (i < fim) {
            if (ePalavra(t[i]) && (i == 0 || !ePalavra(t[i - 1]))) {
                int j = i + 1;
                while (j < n && ePalavra(t[j])) {
                    j++;
                }
                if (j - i == p.length && iguais(t, i, p)) {
                    cont++;
                }
                i = j;
            } else {
                i++;
            }
        }
        return cont;
    }

    private static boolean iguais(byte[] t, int pos, byte[] p) {
        for (int k = 0; k < p.length; k++) {
            if (t[pos + k] != p[k]) {
                return false;
            }
        }
        return true;
    }

    public static Resultado executar(byte[] texto, byte[] palavra) {
        long t0 = System.nanoTime();
        long c = contarIntervalo(texto, palavra, 0, texto.length);
        double ms = (System.nanoTime() - t0) / 1e6;
        return new Resultado(c, ms, Double.NaN);
    }
}
