package com.dan.ctxstudio.modules.classify;

import com.dan.ctxstudio.ui.FTheme;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import javax.swing.*;

/** Kompakte Kennzahlen-Leiste: gläserne Kacheln mit Beschriftung, Wert und Untertitel in einer Zeile. */
public final class KpiStrip extends JComponent {

    private final String[] captions;
    private final String[] values;
    private final String[] subs;
    private final Color[] accents;

    public KpiStrip(String... captions) {
        this.captions = captions;
        values = new String[captions.length];
        subs = new String[captions.length];
        accents = new Color[captions.length];
        for (int i = 0; i < captions.length; i++) {
            values[i] = "–";
            subs[i] = "";
            accents[i] = FTheme.TEAL;
        }
        setOpaque(false);
        setPreferredSize(new Dimension(400, 58));
    }

    public void set(int i, String value, String sub) {
        values[i] = value;
        subs[i] = sub == null ? "" : sub;
        repaint();
    }

    public void accent(int i, Color c) {
        accents[i] = c;
        repaint();
    }

    public void clear() {
        for (int i = 0; i < values.length; i++) set(i, "–", "");
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        int n = captions.length, gap = 8;
        float w = (getWidth() - gap * (n - 1f)) / n;
        for (int i = 0; i < n; i++) {
            float x = i * (w + gap);
            RoundRectangle2D r = new RoundRectangle2D.Float(x, 1, w - 1, getHeight() - 3, 12, 12);
            FTheme.glass(g2, r, 0f);
            g2.setPaint(new GradientPaint(0, 6, accents[i], 0, getHeight() - 6, FTheme.WINE));
            g2.fill(new RoundRectangle2D.Float(x, 8, 3, getHeight() - 18, 3, 3));
            g2.setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD, 10f));
            g2.setColor(FTheme.TEXT_DIM);
            g2.drawString(fit(g2, captions[i].toUpperCase(), w - 16), x + 11, 16);
            g2.setFont(FTheme.FONT_TITLE.deriveFont(17f));
            g2.setColor(FTheme.TEXT);
            g2.drawString(values[i], x + 11, 38);
            g2.setFont(FTheme.FONT_SMALL.deriveFont(10f));
            g2.setColor(FTheme.TEXT_MUTED);
            g2.drawString(fit(g2, subs[i], w - 16), x + 11, getHeight() - 7);
        }
        g2.dispose();
    }

    private static String fit(Graphics2D g2, String s, float w) {
        FontMetrics fm = g2.getFontMetrics();
        if (fm.stringWidth(s) <= w) return s;
        while (s.length() > 2 && fm.stringWidth(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }
}
