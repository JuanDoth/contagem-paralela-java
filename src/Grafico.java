import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;

// Gráfico de barras ou linhas em Swing/Java2D; exibe em janela ou salva em PNG.
public class Grafico extends JPanel {

    public record Serie(String nome, double[] valores, double[] erros) {
    }

    private static final Color[] CORES = {
        new Color(0x1f77b4), new Color(0xff7f0e), new Color(0x2ca02c), new Color(0xd62728),
        new Color(0x9467bd), new Color(0x8c564b), new Color(0xe377c2), new Color(0x7f7f7f)
    };

    private final String titulo;
    private final String eixoX;
    private final String eixoY;
    private final List<String> categorias;
    private final List<Serie> series;
    private final boolean linhas;
    private final boolean escalaLog;

    public Grafico(String titulo, String eixoX, String eixoY, List<String> categorias,
                   List<Serie> series, boolean linhas, boolean escalaLog) {
        this.titulo = titulo;
        this.eixoX = eixoX;
        this.eixoY = eixoY;
        this.categorias = categorias;
        this.series = series;
        this.linhas = linhas;
        this.escalaLog = escalaLog;
        setBackground(Color.WHITE);
        setPreferredSize(new Dimension(1000, 600));
    }

    public String titulo() {
        return titulo;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        final int W = getWidth();
        final int H = getHeight();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, W, H);

        Font base = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
        g.setFont(base.deriveFont(Font.BOLD, 17f));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(Color.BLACK);
        g.drawString(titulo, (W - fm.stringWidth(titulo)) / 2, 28);

        g.setFont(base);
        fm = g.getFontMetrics();
        int lx = 30;
        int ly = 52;
        for (int s = 0; s < series.size(); s++) {
            int larg = 22 + fm.stringWidth(series.get(s).nome()) + 20;
            if (lx + larg > W - 20) {
                lx = 30;
                ly += 20;
            }
            g.setColor(CORES[s % CORES.length]);
            g.fillRect(lx, ly - 11, 13, 13);
            g.setColor(Color.BLACK);
            g.drawString(series.get(s).nome(), lx + 19, ly);
            lx += larg;
        }

        final int x0 = 90;
        final int x1 = W - 30;
        final int y0 = ly + 22;
        final int y1 = H - 75;

        double max = 0;
        double minPos = Double.POSITIVE_INFINITY;
        for (Serie s : series) {
            for (int i = 0; i < s.valores().length; i++) {
                double v = s.valores()[i];
                if (Double.isNaN(v)) {
                    continue;
                }
                double e = (s.erros() != null && !Double.isNaN(s.erros()[i])) ? s.erros()[i] : 0;
                max = Math.max(max, v + e);
                if (v > 0) {
                    minPos = Math.min(minPos, v);
                }
            }
        }
        if (max <= 0) {
            max = 1;
        }
        if (Double.isInfinite(minPos)) {
            minPos = 1;
        }
        double lo;
        double hi;
        if (escalaLog) {
            lo = Math.pow(10, Math.floor(Math.log10(minPos)));
            hi = Math.pow(10, Math.ceil(Math.log10(max)));
            if (hi <= lo) {
                hi = lo * 10;
            }
        } else {
            lo = 0;
            hi = bonito(max * 1.05);
        }

        DecimalFormat fmt = new DecimalFormat("0.###", DecimalFormatSymbols.getInstance(Locale.ROOT));
        g.setStroke(new BasicStroke(1f));
        if (escalaLog) {
            for (double v = lo; v <= hi * 1.0001; v *= 10) {
                int y = mapY(v, lo, hi, y0, y1);
                grade(g, fm, fmt.format(v), x0, x1, y);
            }
        } else {
            for (int k = 0; k <= 5; k++) {
                double v = hi * k / 5.0;
                grade(g, fm, fmt.format(v), x0, x1, mapY(v, lo, hi, y0, y1));
            }
        }
        g.setColor(Color.BLACK);
        g.drawLine(x0, y0, x0, y1);
        g.drawLine(x0, y1, x1, y1);

        g.drawString(eixoX, (x0 + x1) / 2 - fm.stringWidth(eixoX) / 2, H - 12);
        Graphics2D gr = (Graphics2D) g.create();
        gr.rotate(-Math.PI / 2);
        gr.drawString(eixoY, -((y0 + y1) / 2 + fm.stringWidth(eixoY) / 2), 22);
        gr.dispose();

        int nc = Math.max(1, categorias.size());
        double gw = (x1 - x0) / (double) nc;
        int ns = Math.max(1, series.size());

        for (int c = 0; c < categorias.size(); c++) {
            int cx = (int) (x0 + gw * (c + 0.5));
            String[] partes = categorias.get(c).split("\n");
            for (int p = 0; p < partes.length; p++) {
                g.drawString(partes[p], cx - fm.stringWidth(partes[p]) / 2, y1 + 18 + 16 * p);
            }
        }

        for (int s = 0; s < series.size(); s++) {
            Serie se = series.get(s);
            Color cor = CORES[s % CORES.length];
            if (linhas) {
                g.setStroke(new BasicStroke(2.5f));
                int px = -1;
                int py = -1;
                for (int c = 0; c < se.valores().length; c++) {
                    double v = se.valores()[c];
                    if (Double.isNaN(v)) {
                        px = -1;
                        continue;
                    }
                    int x = (int) (x0 + gw * (c + 0.5));
                    int y = mapY(v, lo, hi, y0, y1);
                    g.setColor(cor);
                    if (px >= 0) {
                        g.drawLine(px, py, x, y);
                    }
                    g.fillOval(x - 5, y - 5, 10, 10);
                    px = x;
                    py = y;
                }
            } else {
                double bw = gw * 0.8 / ns;
                for (int c = 0; c < se.valores().length; c++) {
                    double v = se.valores()[c];
                    if (Double.isNaN(v)) {
                        continue;
                    }
                    double bx = x0 + gw * c + gw * 0.1 + bw * s;
                    int y = mapY(v, lo, hi, y0, y1);
                    g.setColor(cor);
                    g.fillRect((int) bx, y, Math.max(1, (int) bw - 1), y1 - y);
                    double e = (se.erros() != null) ? se.erros()[c] : 0;
                    if (!Double.isNaN(e) && e > 0) {
                        int ya = mapY(v + e, lo, hi, y0, y1);
                        int yb = mapY(Math.max(v - e, lo), lo, hi, y0, y1);
                        int xm = (int) (bx + bw / 2);
                        g.setColor(Color.BLACK);
                        g.setStroke(new BasicStroke(1.2f));
                        g.drawLine(xm, ya, xm, yb);
                        g.drawLine(xm - 3, ya, xm + 3, ya);
                        g.drawLine(xm - 3, yb, xm + 3, yb);
                    }
                }
            }
        }
        g.dispose();
    }

    private static void grade(Graphics2D g, FontMetrics fm, String rotulo, int x0, int x1, int y) {
        g.setColor(new Color(0xdddddd));
        g.drawLine(x0, y, x1, y);
        g.setColor(Color.BLACK);
        g.drawString(rotulo, x0 - 8 - fm.stringWidth(rotulo), y + 5);
    }

    private int mapY(double v, double lo, double hi, int y0, int y1) {
        double f;
        if (escalaLog) {
            v = Math.max(v, lo);
            f = (Math.log10(v) - Math.log10(lo)) / (Math.log10(hi) - Math.log10(lo));
        } else {
            f = (v - lo) / (hi - lo);
        }
        f = Math.max(0, Math.min(1, f));
        return (int) Math.round(y1 - f * (y1 - y0));
    }

    private static double bonito(double v) {
        double exp = Math.pow(10, Math.floor(Math.log10(v)));
        double f = v / exp;
        double n = f <= 1 ? 1 : f <= 2 ? 2 : f <= 5 ? 5 : 10;
        return n * exp;
    }

    public void salvarPng(Path destino, int largura, int altura) throws IOException {
        setSize(largura, altura);
        BufferedImage img = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        paint(g);
        g.dispose();
        ImageIO.write(img, "png", destino.toFile());
    }

    public static void mostrarJanela(List<Grafico> graficos) {
        SwingUtilities.invokeLater(() -> {
            JFrame f = new JFrame("Contagem de palavras - Serial x CPU paralela x GPU");
            JTabbedPane abas = new JTabbedPane();
            for (Grafico gr : graficos) {
                abas.addTab(gr.titulo(), gr);
            }
            f.add(abas);
            f.pack();
            f.setLocationRelativeTo(null);
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            f.setVisible(true);
        });
    }
}
