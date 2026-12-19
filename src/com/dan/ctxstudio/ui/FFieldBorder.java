package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import javax.swing.border.AbstractBorder;

/** Glas-Rahmen für Eingabefelder; Glow nur als Halo-Ring außerhalb. */
public class FFieldBorder extends AbstractBorder {

    private final int arc;

    public FFieldBorder() { this(10); }

    public FFieldBorder(int arc) { this.arc = arc; }

    @Override
    public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        RoundRectangle2D r = new RoundRectangle2D.Float(x + 4, y + 4, w - 9, h - 9, arc, arc);
        boolean focus = c.isFocusOwner();
        if (focus) FTheme.halo(g2, r, FTheme.TEAL, 0.8f);
        g2.setColor(focus ? FTheme.TEAL : (c.isEnabled() ? FTheme.LINE_STRONG : FTheme.LINE));
        g2.setStroke(new BasicStroke(focus ? 1.4f : 1f));
        g2.draw(r);
        g2.dispose();
    }

    @Override
    public Insets getBorderInsets(Component c) {
        return new Insets(9, 12, 9, 12);
    }

    @Override
    public Insets getBorderInsets(Component c, Insets i) {
        i.set(9, 12, 9, 12);
        return i;
    }

    /** Malt den Feldhintergrund (abgerundet) — aus paintComponent der Felder aufrufen. */
    public static void paintFieldBackground(Graphics g, Component c) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        g2.setColor(c.isEnabled() ? new Color(0x0B0F14) : FTheme.PANEL_2);
        g2.fill(new RoundRectangle2D.Float(4, 4, c.getWidth() - 9, c.getHeight() - 9, 10, 10));
        g2.dispose();
    }
}
