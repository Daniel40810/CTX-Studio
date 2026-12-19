package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import javax.swing.*;
import javax.swing.plaf.basic.BasicTabbedPaneUI;

/** Tab-Delegate: transparente Tabs, Liquid-Unterstrich für den aktiven Tab. */
public class FTabbedPaneUI extends BasicTabbedPaneUI {

    @Override
    protected void installDefaults() {
        super.installDefaults();
        tabInsets = new Insets(8, 12, 8, 12);
        selectedTabPadInsets = new Insets(0, 0, 0, 0);
        contentBorderInsets = new Insets(8, 0, 0, 0);
        tabAreaInsets = new Insets(2, 4, 0, 4);
        tabPane.setForeground(FTheme.TEXT_DIM);
        tabPane.setFont(FTheme.FONT_BOLD);
    }

    @Override
    protected void paintTabBackground(Graphics g, int placement, int idx, int x, int y, int w, int h, boolean sel) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        if (sel) {
            g2.setColor(FTheme.alpha(FTheme.TEAL, 26));
            g2.fill(new RoundRectangle2D.Float(x + 2, y + 2, w - 4, h - 2, 10, 10));
            g2.setPaint(new GradientPaint(x, 0, FTheme.TEAL, x + w, 0, FTheme.WINE));
            g2.fill(new RoundRectangle2D.Float(x + 6, y + h - 3, w - 12, 3, 3, 3));
        } else if (idx == getRolloverTab()) {
            g2.setColor(FTheme.alpha(Color.WHITE, 12));
            g2.fill(new RoundRectangle2D.Float(x + 2, y + 2, w - 4, h - 2, 10, 10));
        }
        g2.dispose();
    }

    @Override
    protected void paintTabBorder(Graphics g, int placement, int idx, int x, int y, int w, int h, boolean sel) { }

    @Override
    protected void paintFocusIndicator(Graphics g, int placement, Rectangle[] rects, int idx, Rectangle iconRect, Rectangle textRect, boolean sel) { }

    @Override
    protected void paintContentBorder(Graphics g, int placement, int selectedIndex) {
        g.setColor(FTheme.LINE);
        int y = calculateTabAreaHeight(placement, runCount, maxTabHeight);
        g.fillRect(0, y, tabPane.getWidth(), 1);
    }

    @Override
    protected void paintText(Graphics g, int placement, Font font, FontMetrics fm, int idx, String title, Rectangle textRect, boolean sel) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        g2.setFont(font);
        g2.setColor(sel ? FTheme.TEXT : (tabPane.isEnabledAt(idx) ? FTheme.TEXT_DIM : FTheme.TEXT_MUTED));
        g2.drawString(title, textRect.x, textRect.y + fm.getAscent());
        g2.dispose();
    }

    /** Fertig gestyltes JTabbedPane. */
    public static JTabbedPane create() {
        JTabbedPane tp = new JTabbedPane() {
            @Override public void updateUI() { setUI(new FTabbedPaneUI()); }
        };
        tp.setOpaque(false);
        return tp;
    }
}
