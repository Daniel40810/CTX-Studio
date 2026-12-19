package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.event.MouseWheelEvent;
import javax.swing.*;

/**
 * Dunkle ScrollPane mit FScrollBars. Liegt sie in einer anderen ScrollPane (Tabelle oder Chart auf einer
 * scrollenden Seite), gibt sie das Mausrad an die äußere weiter, wenn sie selbst nicht scrollen kann oder am
 * Rand angekommen ist – sonst bliebe die Seite unter dem Mauszeiger stehen.
 */
public class FScrollPane extends JScrollPane {

    public FScrollPane() { this(null); }

    public FScrollPane(Component view) {
        super(view);
        style(this);
    }

    @Override
    protected void processMouseWheelEvent(MouseWheelEvent e) {
        if (!e.isShiftDown() && !canScroll(e.getPreciseWheelRotation() < 0 ? -1 : 1)) {
            JScrollPane outer = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, this);
            if (outer != null) {
                outer.dispatchEvent(SwingUtilities.convertMouseEvent(this, e, outer));
                e.consume();
                return;
            }
        }
        super.processMouseWheelEvent(e);
    }

    /** Kann die senkrechte Leiste in diese Richtung (negativ = nach oben) noch scrollen? */
    private boolean canScroll(int direction) {
        JScrollBar v = getVerticalScrollBar();
        if (v == null || !isWheelScrollingEnabled()) return false;
        BoundedRangeModel m = v.getModel();
        if (m.getMaximum() - m.getExtent() <= m.getMinimum()) return false;
        return direction < 0 ? m.getValue() > m.getMinimum() : m.getValue() + m.getExtent() < m.getMaximum();
    }

    public static void style(JScrollPane sp) {
        sp.setBorder(BorderFactory.createLineBorder(FTheme.LINE));
        sp.getViewport().setBackground(FTheme.PANEL);
        sp.setBackground(FTheme.PANEL);
        JScrollBar v = sp.getVerticalScrollBar();
        if (v != null) {
            v.setUI(new FScrollBarUI());
            v.setPreferredSize(new Dimension(11, 0));
            v.setUnitIncrement(16);
        }
        JScrollBar h = sp.getHorizontalScrollBar();
        if (h != null) {
            h.setUI(new FScrollBarUI());
            h.setPreferredSize(new Dimension(0, 11));
            h.setUnitIncrement(16);
        }
        JPanel corner = new JPanel();
        corner.setBackground(FTheme.PANEL);
        sp.setCorner(JScrollPane.UPPER_RIGHT_CORNER, corner);
        sp.setCorner(JScrollPane.LOWER_RIGHT_CORNER, new JPanel() {{ setBackground(FTheme.PANEL); }});
    }
}
