package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.geom.*;

/**
 * Zentrale Farben, Fonts und Mal-Helfer im F-Style (Laboratory Dark Look).
 */
public final class FTheme {

    private FTheme() { }

    // ---- Grundflächen ----
    public static final Color BG          = new Color(0x0E1218);
    public static final Color PANEL       = new Color(0x141A23);
    public static final Color PANEL_2     = new Color(0x1A222D);
    public static final Color PANEL_3     = new Color(0x222C39);
    public static final Color LINE        = new Color(140, 200, 255, 45);
    public static final Color LINE_STRONG = new Color(140, 200, 255, 110);

    // ---- Text ----
    public static final Color TEXT        = new Color(0xE6EEF5);
    public static final Color TEXT_DIM    = new Color(0x8A9AAA);
    /** Leise Schrift: Nebenzeilen, Achsen, Hinweise. In HTML-Texten steht derselbe Wert als {@code #8595A4}. */
    public static final Color TEXT_MUTED  = new Color(0x8595A4);
    /** Gesperrte Bedienelemente; dunkler als die leise Schrift, damit sie als gesperrt zu erkennen sind. */
    public static final Color TEXT_OFF    = new Color(0x5C6B7A);

    // ---- ReagenzglasBar-Palette ----
    public static final Color TEAL        = new Color(0x00B5AD);
    public static final Color TEAL_LIGHT  = new Color(0x4FE0D8);
    public static final Color WINE        = new Color(0x8B0024);
    public static final Color MAGENTA     = new Color(0xCC0066);
    public static final Color DARK_CYAN   = new Color(0x01676A);
    public static final Color GLASS_BODY  = new Color(180, 220, 255, 22);
    public static final Color GLASS_RIM   = new Color(140, 200, 255, 140);
    public static final Color GLASS_SHINE = new Color(255, 255, 255, 70);

    // ---- Status ----
    public static final Color OK    = new Color(0x2ECC8F);
    public static final Color WARN  = new Color(0xF0A030);
    public static final Color ERROR = new Color(0xE04058);
    public static final Color INFO  = new Color(0x4AA8FF);

    // ---- SQL-Syntax ----
    public static final Color SYN_KEYWORD = new Color(0x4FE0D8);
    public static final Color SYN_CTX     = new Color(0xFF6FAE);
    public static final Color SYN_STRING  = new Color(0xF0C674);
    public static final Color SYN_COMMENT = new Color(0x7F93A3);
    public static final Color SYN_NUMBER  = new Color(0xB294FF);

    public static final Font FONT        = font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_BOLD   = font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_SMALL  = font("Segoe UI", Font.PLAIN, 11);
    public static final Font FONT_TITLE  = font("Segoe UI", Font.BOLD, 15);
    public static final Font FONT_HERO   = font("Segoe UI", Font.BOLD, 26);
    public static final Font FONT_MONO   = font("Consolas", Font.PLAIN, 13);

    private static Font font(String name, int style, int size) {
        Font f = new Font(name, style, size);
        if (!name.equalsIgnoreCase(f.getFamily()) && name.equals("Consolas")) {
            return new Font(Font.MONOSPACED, style, size);
        }
        if (!name.equalsIgnoreCase(f.getFamily())) {
            return new Font(Font.SANS_SERIF, style, size);
        }
        return f;
    }

    /** Antialiasing + Stroke-Pure + Text-AA. */
    public static void hints(Graphics2D g2) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    /** Türkis (oben) → Weinrot (unten). */
    public static GradientPaint liquid(float x, float y, float w, float h) {
        return new GradientPaint(x, y, TEAL, x, y + h, WINE);
    }

    /** Horizontaler Flüssigkeitsverlauf Weinrot (links) → Türkis (rechts). */
    public static GradientPaint liquidH(float x, float y, float w, float h) {
        return new GradientPaint(x, y, WINE, x + w, y, TEAL);
    }

    public static Color alpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a)));
    }

    public static Color blend(Color a, Color b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        return new Color(
                (int) (a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t),
                (int) (a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    /** Mehrschichtiger weicher Schatten unter einer Form. */
    public static void shadow(Graphics2D g2, Shape s, int layers) {
        AffineTransform old = g2.getTransform();
        for (int i = layers; i >= 1; i--) {
            g2.setColor(new Color(0, 0, 0, 14 + (layers - i) * 12));
            g2.translate(0, 1);
            g2.fill(s);
        }
        g2.setTransform(old);
    }

    /** Glas-Karte: Körper, Glanz (oberes Drittel), Rand. */
    public static void glass(Graphics2D g2, RoundRectangle2D r, float hover) {
        g2.setColor(blend(PANEL_2, PANEL_3, hover * 0.6f));
        g2.fill(r);
        g2.setColor(GLASS_BODY);
        g2.fill(r);
        Shape oldClip = g2.getClip();
        g2.clip(r);
        g2.setPaint(new GradientPaint(0, (float) r.getY(), new Color(255, 255, 255, 18 + (int) (hover * 14)),
                0, (float) (r.getY() + r.getHeight() * 0.45), new Color(255, 255, 255, 0)));
        g2.fill(r);
        g2.setClip(oldClip);
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(blend(LINE, LINE_STRONG, hover));
        g2.draw(r);
    }

    /** Halo-Ring (Glow) nur außerhalb der Form — per Area-Subtraktion. */
    public static void halo(Graphics2D g2, RoundRectangle2D r, Color c, float strength) {
        if (strength <= 0.01f) return;
        for (int i = 4; i >= 1; i--) {
            RoundRectangle2D outer = new RoundRectangle2D.Double(r.getX() - i, r.getY() - i,
                    r.getWidth() + 2 * i, r.getHeight() + 2 * i, r.getArcWidth() + 2 * i, r.getArcHeight() + 2 * i);
            Area ring = new Area(outer);
            ring.subtract(new Area(r));
            g2.setColor(alpha(c, (int) (strength * (70 - i * 14))));
            g2.fill(ring);
        }
    }

    public static Font mono(float size) {
        return FONT_MONO.deriveFont(size);
    }
}
