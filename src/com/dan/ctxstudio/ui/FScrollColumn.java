package com.dan.ctxstudio.ui;

import java.awt.*;
import javax.swing.*;

/**
 * Inhalt für einen senkrecht scrollenden Bereich: nimmt immer die Breite des Viewports (nie waagerecht scrollen)
 * und füllt dessen Höhe, solange sie für die bevorzugte Höhe reicht – erst darunter erscheint der Rollbalken.
 */
public class FScrollColumn extends JPanel implements Scrollable {

    public FScrollColumn(LayoutManager layout) {
        super(layout);
        setOpaque(false);
    }

    /** Packt den Inhalt in einen randlosen, transparenten FScrollPane. */
    public FScrollPane scroller() {
        FScrollPane s = new FScrollPane(this);
        s.setBorder(BorderFactory.createEmptyBorder());
        s.setOpaque(false);
        s.getViewport().setOpaque(false);
        s.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        return s;
    }

    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }

    @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 24; }

    @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(24, r.height - 48); }

    @Override public boolean getScrollableTracksViewportWidth() { return true; }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        Container p = getParent();
        return p instanceof JViewport && p.getHeight() >= getPreferredSize().height;
    }
}
