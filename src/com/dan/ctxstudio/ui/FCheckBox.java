package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;

/** Checkbox mit gemaltem Glas-Kästchen und Liquid-Haken. */
public class FCheckBox extends JCheckBox {

    public FCheckBox() { this(""); }

    public FCheckBox(String text) {
        super(text);
        setOpaque(false);
        setForeground(FTheme.TEXT);
        setFont(FTheme.FONT);
        setFocusPainted(false);
        setRolloverEnabled(true);
        setIcon(new BoxIcon());
        setIconTextGap(8);
    }

    private class BoxIcon implements Icon {
        @Override public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            FTheme.hints(g2);
            RoundRectangle2D r = new RoundRectangle2D.Float(x + 1, y + 1, 16, 16, 6, 6);
            g2.setColor(new Color(0x0B0F14));
            g2.fill(r);
            if (isSelected()) {
                g2.setPaint(new GradientPaint(0, y, FTheme.TEAL, 0, y + 17, FTheme.WINE));
                g2.fill(r);
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                Path2D p = new Path2D.Float();
                p.moveTo(x + 5, y + 9); p.lineTo(x + 8, y + 12); p.lineTo(x + 13, y + 6);
                g2.draw(p);
            }
            g2.setColor(getModel().isRollover() ? FTheme.TEAL : FTheme.LINE_STRONG);
            g2.setStroke(new BasicStroke(1f));
            g2.draw(r);
            g2.dispose();
        }
        @Override public int getIconWidth() { return 18; }
        @Override public int getIconHeight() { return 18; }
    }
}
