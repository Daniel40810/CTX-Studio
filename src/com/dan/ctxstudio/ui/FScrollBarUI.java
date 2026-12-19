package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import javax.swing.*;
import javax.swing.plaf.basic.BasicScrollBarUI;

/** Schmale Glas-Scrollbar mit Liquid-Thumb, ohne Pfeile. */
public class FScrollBarUI extends BasicScrollBarUI {

    @Override
    protected JButton createDecreaseButton(int o) { return zero(); }

    @Override
    protected JButton createIncreaseButton(int o) { return zero(); }

    private static JButton zero() {
        JButton b = new JButton();
        b.setPreferredSize(new Dimension(0, 0));
        b.setMinimumSize(new Dimension(0, 0));
        b.setMaximumSize(new Dimension(0, 0));
        return b;
    }

    @Override
    protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
        g.setColor(FTheme.PANEL);
        g.fillRect(r.x, r.y, r.width, r.height);
    }

    @Override
    protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
        if (r.isEmpty() || !scrollbar.isEnabled()) return;
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        boolean vert = scrollbar.getOrientation() == JScrollBar.VERTICAL;
        RoundRectangle2D t = vert
                ? new RoundRectangle2D.Float(r.x + 3, r.y + 2, r.width - 6, r.height - 4, r.width - 6, r.width - 6)
                : new RoundRectangle2D.Float(r.x + 2, r.y + 3, r.width - 4, r.height - 6, r.height - 6, r.height - 6);
        int a = isThumbRollover() || isDragging ? 230 : 150;
        if (vert) {
            g2.setPaint(new GradientPaint(0, r.y, FTheme.alpha(FTheme.TEAL, a), 0, r.y + r.height, FTheme.alpha(FTheme.WINE, a)));
        } else {
            g2.setPaint(new GradientPaint(r.x, 0, FTheme.alpha(FTheme.WINE, a), r.x + r.width, 0, FTheme.alpha(FTheme.TEAL, a)));
        }
        g2.fill(t);
        g2.setColor(FTheme.alpha(Color.WHITE, 40));
        g2.draw(t);
        g2.dispose();
    }

    @Override
    protected Dimension getMinimumThumbSize() {
        return new Dimension(10, 30);
    }
}
