package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;

/** Radio-Button mit gemaltem Glas-Ring und Liquid-Punkt — Gegenstück zu {@link FCheckBox}. */
public class FRadioButton extends JRadioButton {

    public FRadioButton() { this(""); }

    public FRadioButton(String text) {
        super(text);
        setOpaque(false);
        setForeground(FTheme.TEXT);
        setFont(FTheme.FONT);
        setFocusPainted(false);
        setRolloverEnabled(true);
        setIcon(new RingIcon());
        setIconTextGap(8);
    }

    private class RingIcon implements Icon {
        @Override public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            FTheme.hints(g2);
            Ellipse2D r = new Ellipse2D.Float(x + 1, y + 1, 16, 16);
            g2.setColor(new Color(0x0B0F14));
            g2.fill(r);
            if (isSelected()) {
                g2.setPaint(new GradientPaint(0, y + 5, FTheme.TEAL, 0, y + 13, FTheme.WINE));
                g2.fill(new Ellipse2D.Float(x + 5, y + 5, 8, 8));
            }
            Color ring = !isEnabled() ? FTheme.LINE : getModel().isRollover() || isSelected() ? FTheme.TEAL : FTheme.LINE_STRONG;
            g2.setColor(ring);
            g2.setStroke(new BasicStroke(1f));
            g2.draw(r);
            g2.dispose();
        }
        @Override public int getIconWidth() { return 18; }
        @Override public int getIconHeight() { return 18; }
    }
}
