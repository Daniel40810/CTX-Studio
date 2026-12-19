package com.dan.ctxstudio.icons;

import java.awt.*;
import java.awt.image.BufferedImage;

/** Vertrag für gemalte F-Glyphs: Symbol in [0,0 .. dim,dim] malen. */
public interface FIcon {

    void paintGlyph(Graphics2D g2, int dim);

    default BufferedImage toImage(int dim) {
        BufferedImage img = new BufferedImage(dim, dim, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        paintGlyph(g2, dim);
        g2.dispose();
        return img;
    }

    /** Adapter auf javax.swing.Icon, z. B. für Buttons und Tree-Renderer. */
    default javax.swing.Icon asSwingIcon(final int dim) {
        final FIcon self = this;
        return new javax.swing.Icon() {
            @Override public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.translate(x, y);
                self.paintGlyph(g2, dim);
                g2.dispose();
            }
            @Override public int getIconWidth() { return dim; }
            @Override public int getIconHeight() { return dim; }
        };
    }
}
