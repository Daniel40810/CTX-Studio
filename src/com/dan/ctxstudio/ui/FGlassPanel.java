package com.dan.ctxstudio.ui;

import com.dan.ctxstudio.icons.FIcon;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Glas-Karte mit optionalem Titel und Glyph. Inhalt via BorderLayout. */
public class FGlassPanel extends JPanel {

    private String title;
    private FIcon glyph;
    private int arc = 18;
    private boolean accentLine = true;

    public FGlassPanel() {
        this(null, null);
    }

    public FGlassPanel(String title, FIcon glyph) {
        super(new BorderLayout());
        this.title = title;
        this.glyph = glyph;
        setOpaque(false);
        updateInsets();
    }

    private void updateInsets() {
        setBorder(new EmptyBorder(title != null ? 40 : 12, 14, 12, 14));
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        RoundRectangle2D r = new RoundRectangle2D.Float(1, 1, getWidth() - 3, getHeight() - 4, arc, arc);
        FTheme.shadow(g2, r, 3);
        FTheme.glass(g2, r, 0f);
        if (title != null) {
            int x = 16;
            if (glyph != null) {
                Graphics2D gi = (Graphics2D) g2.create();
                gi.translate(14, 10);
                glyph.paintGlyph(gi, 18);
                gi.dispose();
                x = 40;
            }
            g2.setFont(FTheme.FONT_BOLD);
            g2.setColor(FTheme.TEXT);
            g2.drawString(title, x, 24);
            if (accentLine) {
                g2.setPaint(new GradientPaint(14, 0, FTheme.alpha(FTheme.TEAL, 160), getWidth() - 14, 0, FTheme.alpha(FTheme.WINE, 0)));
                g2.fillRect(14, 33, getWidth() - 28, 1);
            }
        }
        g2.dispose();
    }

    public String getTitle() { return title; }
    public void setTitle(String t) { this.title = t; updateInsets(); revalidate(); repaint(); }
    public FIcon getGlyph() { return glyph; }
    public void setGlyph(FIcon g) { this.glyph = g; repaint(); }
    public int getArc() { return arc; }
    public void setArc(int a) { this.arc = a; repaint(); }
    public boolean isAccentLine() { return accentLine; }
    public void setAccentLine(boolean b) { this.accentLine = b; repaint(); }
}
