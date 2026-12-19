package com.dan.ctxstudio.icons;

import com.dan.ctxstudio.ui.FTheme;
import java.awt.*;
import java.awt.geom.*;

/** Mal-Helfer für Glyphs (Liquid, Shine, Rim). */
public final class FIconPaint {

    public static final Color INK = new Color(0xF2F8FF);
    public static final Color DARK_HOLE = new Color(0x0E1218);

    private FIconPaint() { }

    public static void hints(Graphics2D g2) {
        FTheme.hints(g2);
    }

    public static Paint liquid(float x, float y, float w, float h) {
        return new GradientPaint(x, y, FTheme.TEAL_LIGHT, x, y + h, FTheme.WINE);
    }

    public static Paint liquidDiagonal(float x, float y, float w, float h) {
        return new GradientPaint(x, y, FTheme.TEAL_LIGHT, x + w, y + h, FTheme.WINE);
    }

    public static void shine(Graphics2D g2, Shape s) {
        Shape old = g2.getClip();
        g2.clip(s);
        Rectangle2D b = s.getBounds2D();
        g2.setPaint(new GradientPaint(0, (float) b.getY(), new Color(255, 255, 255, 120),
                0, (float) (b.getY() + b.getHeight() * 0.5), new Color(255, 255, 255, 0)));
        g2.fill(new Rectangle2D.Double(b.getX(), b.getY(), b.getWidth() * 0.55, b.getHeight()));
        g2.setClip(old);
    }

    public static void rim(Graphics2D g2, Shape s, float w) {
        g2.setStroke(new BasicStroke(Math.max(0.8f, w), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(FTheme.GLASS_RIM);
        g2.draw(s);
    }

    public static void filled(Graphics2D g2, Shape s, int dim) {
        Rectangle2D b = s.getBounds2D();
        g2.setPaint(liquid((float) b.getX(), (float) b.getY(), (float) b.getWidth(), (float) b.getHeight()));
        g2.fill(s);
        shine(g2, s);
        rim(g2, s, dim * 0.04f);
    }

    public static Stroke stroke(int dim, float factor) {
        return new BasicStroke(Math.max(1f, dim * factor), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }
}
