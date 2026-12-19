package com.dan.ctxstudio.ui;

import com.dan.ctxstudio.icons.FIcon;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import javax.swing.*;

/** KPI-Kachel: Glyph, Caption, große Zahl, Untertitel. Zahl zählt animiert hoch. */
public class FStatCard extends JComponent {

    private FIcon glyph;
    private String caption = "";
    private String subtitle = "";
    private double value, shown;
    private String textValue;
    private Color accent = FTheme.TEAL;
    private final Timer timer;

    public FStatCard() {
        this(null, "");
    }

    public FStatCard(FIcon glyph, String caption) {
        this.glyph = glyph;
        this.caption = caption;
        setOpaque(false);
        setPreferredSize(new Dimension(190, 96));
        timer = new Timer(16, e -> {
            shown += (value - shown) * 0.18;
            if (Math.abs(value - shown) < 0.5) { shown = value; ((Timer) e.getSource()).stop(); }
            repaint();
        });
    }

    public void setValue(double v) {
        textValue = null;
        value = v;
        if (!timer.isRunning()) timer.start();
    }

    public void setText(String t) {
        textValue = t;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        RoundRectangle2D r = new RoundRectangle2D.Float(1, 1, getWidth() - 3, getHeight() - 4, 16, 16);
        FTheme.shadow(g2, r, 3);
        FTheme.glass(g2, r, 0f);
        g2.setPaint(new GradientPaint(0, 8, accent, 0, getHeight() - 8, FTheme.WINE));
        g2.fill(new RoundRectangle2D.Float(1, 12, 4, getHeight() - 28, 4, 4));
        int x = 16;
        if (glyph != null) {
            Graphics2D gi = (Graphics2D) g2.create();
            gi.translate(getWidth() - 36, 12);
            glyph.paintGlyph(gi, 22);
            gi.dispose();
        }
        g2.setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD));
        g2.setColor(FTheme.TEXT_DIM);
        g2.drawString(caption.toUpperCase(), x, 24);
        g2.setFont(FTheme.FONT_HERO);
        g2.setColor(FTheme.TEXT);
        String v = textValue != null ? textValue : String.format("%,d", Math.round(shown));
        g2.drawString(v, x, 58);
        g2.setFont(FTheme.FONT_SMALL);
        g2.setColor(FTheme.TEXT_MUTED);
        g2.drawString(subtitle, x, getHeight() - 14);
        g2.dispose();
    }

    public String getCaption() { return caption; }
    public void setCaption(String c) { this.caption = c; repaint(); }
    public String getSubtitle() { return subtitle; }
    public void setSubtitle(String s) { this.subtitle = s == null ? "" : s; repaint(); }
    public Color getAccent() { return accent; }
    public void setAccent(Color c) { this.accent = c; repaint(); }
    public FIcon getGlyph() { return glyph; }
    public void setGlyph(FIcon g) { this.glyph = g; repaint(); }
}
