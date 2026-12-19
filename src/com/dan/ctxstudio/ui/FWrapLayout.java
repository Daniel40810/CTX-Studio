package com.dan.ctxstudio.ui;

import java.awt.*;
import javax.swing.SwingUtilities;

/**
 * FlowLayout, das umbricht und das auch in seiner bevorzugten Größe sagt: passen die Knöpfe nicht in eine Zeile,
 * wird die Leiste zwei (oder mehr) Zeilen hoch, statt die hinteren Knöpfe unsichtbar abzuschneiden.
 */
public final class FWrapLayout extends FlowLayout {

    private int askedWidth = -1;

    public FWrapLayout(int align, int hgap, int vgap) {
        super(align, hgap, vgap);
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {
        return size(target, true);
    }

    @Override
    public Dimension minimumLayoutSize(Container target) {
        Dimension d = size(target, false);
        d.width -= getHgap() + 1;
        return d;
    }

    private Dimension size(Container target, boolean preferred) {
        synchronized (target.getTreeLock()) {
            // Breite: die eigene, sonst die des nächsten Vorfahren, der schon eine hat
            Container c = target;
            while (c.getWidth() == 0 && c.getParent() != null) c = c.getParent();
            int targetWidth = c.getWidth() == 0 ? Integer.MAX_VALUE : c.getWidth();
            Insets in = target.getInsets();
            int hgap = getHgap(), vgap = getVgap();
            int maxWidth = targetWidth - in.left - in.right - hgap * 2;
            int w = 0, h = 0, rowW = 0, rowH = 0;
            for (Component m : target.getComponents()) {
                if (!m.isVisible()) continue;
                Dimension d = preferred ? m.getPreferredSize() : m.getMinimumSize();
                // wie FlowLayout.layoutContainer: der Abstand vor dem neuen Knopf zählt beim Umbruch nicht mit
                if (rowW > 0 && rowW + d.width > maxWidth) {
                    w = Math.max(w, rowW);
                    h += (h > 0 ? vgap : 0) + rowH;
                    rowW = rowH = 0;
                }
                rowW += (rowW > 0 ? hgap : 0) + d.width;
                rowH = Math.max(rowH, d.height);
            }
            w = Math.max(w, rowW);
            h += (h > 0 ? vgap : 0) + rowH;
            return new Dimension(w + in.left + in.right + hgap * 2, h + in.top + in.bottom + vgap * 2);
        }
    }

    @Override
    public void layoutContainer(Container target) {
        super.layoutContainer(target);
        // Breite hat sich geändert und damit die Zeilenzahl: Eltern einmal je Breite neu fragen lassen
        int w = target.getWidth();
        if (w > 0 && w != askedWidth && preferredLayoutSize(target).height != target.getHeight()) {
            askedWidth = w;
            SwingUtilities.invokeLater(() -> {
                target.revalidate();
                target.repaint();
            });
        }
    }
}
