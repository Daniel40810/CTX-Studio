package com.dan.ctxstudio.ui;

import com.dan.fscrollpane.FScrollBarUI;
import java.awt.*;
import java.awt.event.MouseWheelEvent;
import javax.swing.*;

/**
 * Der Scrollbereich aus FStyle ({@link com.dan.fscrollpane.FScrollPane}: Glaskörper, Rand, Rollbalken) in den Farben
 * des Studios. Dazu kommt zweierlei: Liegt er in einem anderen Scrollbereich (Tabelle oder Chart auf einer
 * scrollenden Seite), gibt er das Mausrad an den äußeren weiter, wenn er selbst nicht scrollen kann oder am Rand
 * angekommen ist – sonst bliebe die Seite unter dem Mauszeiger stehen. Und {@link #setBare} nimmt ihm das Glas, wenn
 * er nur eine Seite scrollt, die ihre eigenen Karten mitbringt.
 */
public class FScrollPane extends com.dan.fscrollpane.FScrollPane {

    private boolean bare;

    public FScrollPane() { this(null); }

    public FScrollPane(Component view) {
        super(view);
        setBodyColor(FTheme.PANEL);
        setRimColor(FTheme.GLASS_RIM);
        setAccentColor(FTheme.TEAL);
        getVerticalScrollBar().setUnitIncrement(16);
        getHorizontalScrollBar().setUnitIncrement(16);
    }

    /** {@code true}: ohne Rand und Glaskörper, nur der Inhalt und die Rollbalken. */
    public void setBare(boolean bare) {
        this.bare = bare;
        if (bare) setBorder(BorderFactory.createEmptyBorder());
        repaint();
    }

    public boolean isBare() { return bare; }

    @Override
    protected void paintComponent(Graphics g) {
        if (bare) return;
        Component view = getViewport().getView();
        // der Glaskörper trägt den Grund des Inhalts, sonst stünde um Editor und Protokoll ein hellerer Streifen
        if (view != null && view.isOpaque() && !view.getBackground().equals(getBodyColor())) setBodyColor(view.getBackground());
        super.paintComponent(g);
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

    /** Gibt einem gewöhnlichen Scrollbereich, den Swing selbst anlegt (Klappliste), die Rollbalken von FStyle. */
    public static void style(JScrollPane sp) {
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(FTheme.PANEL_2);
        sp.setBackground(FTheme.PANEL_2);
        for (JScrollBar b : new JScrollBar[]{sp.getVerticalScrollBar(), sp.getHorizontalScrollBar()}) {
            if (b == null) continue;
            b.setUI(new FScrollBarUI(FTheme.TEAL));
            b.setBackground(FTheme.PANEL_2);
            b.setPreferredSize(new Dimension(10, 10)); // die Länge gibt die Fläche vor
            b.setUnitIncrement(16);
        }
    }
}
