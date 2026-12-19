package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.ui.FTheme;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import javax.swing.*;

/**
 * Verteilung der Werte (−100 … +100, Fächer zu 10) als gestapelte Säulen nach Soll-Label: positiv grün, negativ rot,
 * neutral grau. Gestrichelt das Neutral-Band. Gut getrennte Klassen liegen links und rechts des Bands.
 */
final class SentimentHistogram extends JComponent {

    private static final int BINS = 20;
    private final int[][] counts = new int[BINS][3];
    private int band;
    private boolean empty = true;

    SentimentHistogram() {
        setOpaque(false);
        setPreferredSize(new Dimension(300, 200));
        ToolTipManager.sharedInstance().registerComponent(this);
    }

    /** Werte mit Soll-Label (1 positiv, 2 negativ, 0 neutral); null-Werte zählen nicht. */
    void set(List<double[]> valueAndLabel, int band) {
        for (int[] c : counts) java.util.Arrays.fill(c, 0);
        for (double[] v : valueAndLabel) {
            int b = Math.max(0, Math.min(BINS - 1, (int) Math.floor((Math.max(-100, Math.min(100, v[0])) + 100) / 10.0)));
            if (v[0] >= 100) b = BINS - 1;
            int lbl = (int) v[1];
            counts[b][lbl == 1 ? 0 : lbl == 2 ? 1 : 2]++;
        }
        this.band = band;
        empty = valueAndLabel.isEmpty();
        repaint();
    }

    void setBand(int band) {
        this.band = band;
        repaint();
    }

    void clear() {
        empty = true;
        repaint();
    }

    private int left() { return 30; }

    /** Rand rechts – Platz für die halbe Beschriftung „+100“. */
    private int right() { return 18; }

    private int bottom() { return getHeight() - 22; }

    @Override
    public String getToolTipText(java.awt.event.MouseEvent e) {
        if (empty) return null;
        float bw = (float) (getWidth() - left() - right()) / BINS;
        int b = (int) ((e.getX() - left()) / bw);
        if (b < 0 || b >= BINS) return null;
        int from = -100 + b * 10;
        return "<html>" + from + " … " + (from + 10) + "<br><font color='#2ECC8F'>" + counts[b][0] + " positiv</font><br><font color='#E04058'>"
                + counts[b][1] + " negativ</font><br>" + counts[b][2] + " neutral</html>";
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        g2.setFont(FTheme.FONT_SMALL);
        if (empty) {
            g2.setColor(FTheme.TEXT_MUTED);
            g2.drawString("Noch keine Werte.", 12, 24);
            g2.dispose();
            return;
        }
        int max = 1;
        for (int[] c : counts) max = Math.max(max, c[0] + c[1] + c[2]);
        int l = left(), bot = bottom(), top = 18, w = getWidth() - l - right();
        float bw = (float) w / BINS;
        // Band
        float x0 = l + (float) (-band + 100) / 200f * w, x1 = l + (float) (band + 100) / 200f * w;
        g2.setColor(FTheme.alpha(FTheme.TEXT_MUTED, 40));
        g2.fill(new Rectangle.Float(x0, top, Math.max(1, x1 - x0), bot - top));
        Stroke dash = new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{4f, 4f}, 0f);
        g2.setStroke(dash);
        g2.setColor(FTheme.LINE_STRONG);
        g2.draw(new java.awt.geom.Line2D.Float(x0, top, x0, bot));
        g2.draw(new java.awt.geom.Line2D.Float(x1, top, x1, bot));
        g2.setStroke(new BasicStroke(1f));
        // Säulen
        Color[] col = {FTheme.OK, FTheme.ERROR, FTheme.TEXT_DIM};
        for (int b = 0; b < BINS; b++) {
            float y = bot;
            for (int k = 0; k < 3; k++) {
                int n = counts[b][k];
                if (n == 0) continue;
                float h = (float) n / max * (bot - top);
                g2.setColor(FTheme.alpha(col[k], 200));
                g2.fill(new RoundRectangle2D.Float(l + b * bw + 1.5f, y - h, bw - 3f, h, 4, 4));
                y -= h;
            }
        }
        // Achsen
        g2.setColor(FTheme.LINE_STRONG);
        g2.drawLine(l, bot, l + w, bot);
        g2.setColor(FTheme.TEXT_DIM);
        FontMetrics fm = g2.getFontMetrics();
        for (int v = -100; v <= 100; v += 50) {
            int x = l + (int) ((v + 100) / 200f * w);
            String s = v > 0 ? "+" + v : String.valueOf(v);
            g2.drawLine(x, bot, x, bot + 3);
            g2.drawString(s, x - fm.stringWidth(s) / 2, bot + 15);
        }
        g2.drawString(String.valueOf(max), 4, top + fm.getAscent());
        g2.drawString("0", 4, bot);
        // Legende
        int lx = l + 4;
        String[] names = {"positiv", "negativ", "neutral"};
        for (int k = 0; k < 3; k++) {
            g2.setColor(col[k]);
            g2.fillRoundRect(lx, 4, 9, 9, 3, 3);
            g2.setColor(FTheme.TEXT_DIM);
            g2.drawString(names[k], lx + 13, 12);
            lx += 13 + fm.stringWidth(names[k]) + 12;
        }
        g2.setColor(FTheme.TEXT_MUTED);
        String bs = "Band ±" + band;
        g2.drawString(bs, l + w - fm.stringWidth(bs), 12);
        g2.dispose();
    }
}
