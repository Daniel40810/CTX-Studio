package com.dan.ctxstudio.ui;

import java.awt.*;

/**
 * Stapelt die Kinder untereinander, jedes in voller Breite und in seiner aktuellen bevorzugten Höhe.
 * Anders als BoxLayout mit festgeschriebener Maximalhöhe wächst eine Zeile mit, wenn sich ihr Inhalt ändert
 * (zweizeiliger Hinweis, Prüfliste, die erst später gefüllt wird).
 */
public final class FColumnLayout implements LayoutManager {

    private final int gap;

    public FColumnLayout(int gap) {
        this.gap = gap;
    }

    @Override public void addLayoutComponent(String name, Component comp) { }

    @Override public void removeLayoutComponent(Component comp) { }

    @Override
    public Dimension preferredLayoutSize(Container parent) {
        return size(parent, true);
    }

    @Override
    public Dimension minimumLayoutSize(Container parent) {
        return size(parent, false);
    }

    private Dimension size(Container parent, boolean preferred) {
        Insets in = parent.getInsets();
        int w = 0, h = 0, n = 0;
        for (Component c : parent.getComponents()) {
            if (!c.isVisible()) continue;
            Dimension p = c.getPreferredSize();
            w = Math.max(w, preferred ? p.width : c.getMinimumSize().width);
            h += p.height;
            n++;
        }
        if (n > 1) h += gap * (n - 1);
        return new Dimension(w + in.left + in.right, h + in.top + in.bottom);
    }

    @Override
    public void layoutContainer(Container parent) {
        Insets in = parent.getInsets();
        int x = in.left, y = in.top, w = parent.getWidth() - in.left - in.right;
        boolean first = true;
        for (Component c : parent.getComponents()) {
            if (!c.isVisible()) continue;
            if (!first) y += gap;
            first = false;
            int h = c.getPreferredSize().height;
            c.setBounds(x, y, w, h);
            y += h;
        }
    }
}
