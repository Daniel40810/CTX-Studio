package com.dan.ctxstudio.icons;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Programmsymbol von CTX Studio Deluxe: das Motiv aus {@link FGlyph#INDEX} (Seite mit Lupe) auf dunklem
 * Teal→Wein-Glas, gefasst mit einer Goldkante. Gemalt in jeder Größe – für Fenster und Taskleiste
 * ({@link #images()}) und für die Programmdatei ({@code dev.IconExport} schreibt daraus die ICO).
 * Unter 32 Pixeln wird vereinfacht (weniger Zeilen, kein Glanz in der Lupe), damit es scharf bleibt.
 */
public final class AppIcon implements FIcon {

    /** Größen für Fenster/Taskleiste und ICO (Windows wählt je nach Skalierung). */
    public static final int[] SIZES = {16, 20, 24, 32, 40, 48, 64, 96, 128, 256};

    public static final AppIcon INSTANCE = new AppIcon();

    private static List<Image> images;

    // Gold: hell oben links, dunkel unten rechts, mit Glanzband dazwischen
    private static final float[] GOLD_STOPS = {0f, 0.22f, 0.45f, 0.62f, 0.8f, 1f};
    private static final Color[] GOLD = {
        new Color(0xFFF6CC), new Color(0xF4CF5A), new Color(0xB98612),
        new Color(0xF9DC7E), new Color(0xC8961E), new Color(0x7A4E0C)};
    private static final Color GOLD_EDGE = new Color(0x4A2F06);
    private static final Color TEAL_DEEP = new Color(0x024B52);
    private static final Color WINE_DEEP = new Color(0x4A0522);
    private static final Color TEAL_LIGHT = new Color(0x4FE0D8);
    private static final Color TEAL = new Color(0x00B5AD);
    private static final Color WINE = new Color(0x8B0024);
    private static final Color PAPER_TOP = new Color(0xF6FAFF);
    private static final Color PAPER_BOTTOM = new Color(0xC4D5E4);
    private static final Color INK = new Color(0x0B5A62);

    private AppIcon() { }

    /** Alle {@link #SIZES} als Bilder, einmal gemalt – für {@code Window.setIconImages}. */
    public static synchronized List<Image> images() {
        if (images == null) {
            List<Image> l = new ArrayList<>();
            for (int s : SIZES) l.add(INSTANCE.toImage(s));
            images = Collections.unmodifiableList(l);
        }
        return images;
    }

    @Override
    public BufferedImage toImage(int dim) {
        BufferedImage img = new BufferedImage(dim, dim, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        paintGlyph(g2, dim);
        g2.dispose();
        return img;
    }

    @Override
    public void paintGlyph(Graphics2D g, int dim) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
        float d = dim;
        boolean small = dim < 32;

        // ---------------------------------------------------------------- Rahmen mit Goldkante
        float m = small ? 0.5f : d * 0.035f;                 // Außenrand
        float outer = d - 2 * m;
        float arc = outer * 0.38f;
        RoundRectangle2D frame = new RoundRectangle2D.Float(m, m, outer, outer, arc, arc);
        float rim = Math.max(small ? 1.6f : 2f, d * 0.065f);  // Breite der Goldkante
        g2.setPaint(new LinearGradientPaint(m, m, m + outer, m + outer, GOLD_STOPS, GOLD));
        g2.fill(frame);

        // Feine dunkle Außenlinie: hebt das Gold auch auf heller Taskleiste ab
        if (dim >= 24) {
            g2.setStroke(new BasicStroke(Math.max(0.8f, d * 0.006f)));
            g2.setColor(new Color(GOLD_EDGE.getRed(), GOLD_EDGE.getGreen(), GOLD_EDGE.getBlue(), 150));
            g2.draw(frame);
        }

        // Innenfläche: dunkles Glas Teal → Wein
        float ix = m + rim, iw = outer - 2 * rim;
        float iarc = Math.max(2f, arc - rim * 1.2f);
        RoundRectangle2D inner = new RoundRectangle2D.Float(ix, ix, iw, iw, iarc, iarc);
        g2.setPaint(new LinearGradientPaint(ix, ix, ix + iw, ix + iw,
                new float[]{0f, 0.55f, 1f}, new Color[]{TEAL_DEEP, new Color(0x101A24), WINE_DEEP}));
        g2.fill(inner);
        // Lichtschein oben links (Laborglas)
        if (!small) {
            g2.setPaint(new RadialGradientPaint(new Point2D.Float(ix + iw * 0.28f, ix + iw * 0.22f), iw * 0.7f,
                    new float[]{0f, 1f}, new Color[]{new Color(79, 224, 216, 70), new Color(79, 224, 216, 0)}));
            g2.fill(inner);
        }
        // Innere Kante des Goldes: dunkle Fuge, dann ein heller Goldfaden
        if (dim >= 24) {
            g2.setStroke(new BasicStroke(Math.max(1f, d * 0.012f)));
            g2.setColor(new Color(0, 0, 0, 120));
            g2.draw(inner);
            float t = Math.max(0.6f, d * 0.006f);
            RoundRectangle2D thread = new RoundRectangle2D.Float(ix - t * 1.5f, ix - t * 1.5f, iw + 3 * t, iw + 3 * t,
                    iarc + 3 * t, iarc + 3 * t);
            g2.setStroke(new BasicStroke(t));
            g2.setColor(new Color(255, 244, 200, 170));
            g2.draw(thread);
        }

        // ---------------------------------------------------------------- Seite
        float px = d * 0.23f, py = d * 0.19f, pw = d * 0.42f, ph = d * 0.56f;
        float ear = pw * 0.28f;                                // Eselsohr oben rechts
        Path2D page = new Path2D.Float();
        float pr = Math.max(1f, d * 0.03f);
        page.moveTo(px + pr, py);
        page.lineTo(px + pw - ear, py);
        page.lineTo(px + pw, py + ear);
        page.lineTo(px + pw, py + ph - pr);
        page.quadTo(px + pw, py + ph, px + pw - pr, py + ph);
        page.lineTo(px + pr, py + ph);
        page.quadTo(px, py + ph, px, py + ph - pr);
        page.lineTo(px, py + pr);
        page.quadTo(px, py, px + pr, py);
        page.closePath();
        if (!small) {   // weicher Schatten
            Graphics2D gs = (Graphics2D) g2.create();
            gs.translate(d * 0.015f, d * 0.02f);
            gs.setColor(new Color(0, 0, 0, 90));
            gs.fill(page);
            gs.dispose();
        }
        g2.setPaint(new GradientPaint(0, py, PAPER_TOP, 0, py + ph, PAPER_BOTTOM));
        g2.fill(page);
        // Eselsohr
        Path2D fold = new Path2D.Float();
        fold.moveTo(px + pw - ear, py);
        fold.lineTo(px + pw - ear, py + ear);
        fold.lineTo(px + pw, py + ear);
        fold.closePath();
        g2.setColor(new Color(0x9FB6C9));
        g2.fill(fold);

        // Textzeilen
        g2.setColor(INK);
        int lines = small ? 3 : 5;
        float lineW = Math.max(1f, small ? d * 0.06f : d * 0.028f);
        g2.setStroke(new BasicStroke(lineW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        float ly0 = py + ph * (small ? 0.3f : 0.26f), step = ph * (small ? 0.22f : 0.13f);
        for (int i = 0; i < lines; i++) {
            float y = ly0 + i * step;
            float x1 = px + pw * 0.16f;
            float x2 = px + pw * (i == 0 ? 0.56f : (i % 2 == 0 ? 0.7f : 0.82f));
            if (small) x2 = px + pw * (i % 2 == 0 ? 0.62f : 0.8f);
            g2.draw(new Line2D.Float(x1, y, x2, y));
        }

        // ---------------------------------------------------------------- Lupe
        float cx = d * 0.585f, cy = d * 0.575f, r = d * 0.165f;
        float ringW = Math.max(small ? 1.4f : 1.5f, d * 0.05f);
        // Griff (Gold), zuerst – der Ring liegt darüber
        float hx1 = cx + r * 0.72f, hy1 = cy + r * 0.72f, hx2 = d * 0.81f, hy2 = d * 0.80f;
        float hw = Math.max(small ? 2f : 2.5f, d * 0.085f);
        g2.setStroke(new BasicStroke(hw + Math.max(1f, d * 0.012f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(GOLD_EDGE);
        g2.draw(new Line2D.Float(hx1, hy1, hx2, hy2));
        g2.setStroke(new BasicStroke(hw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setPaint(new LinearGradientPaint(hx1 - hw, hy1 + hw, hx1 + hw, hy1 - hw, new float[]{0f, 0.5f, 1f},
                new Color[]{new Color(0x8C5E12), new Color(0xFBE08A), new Color(0xB98612)}, MultipleGradientPaint.CycleMethod.REFLECT));
        g2.draw(new Line2D.Float(hx1, hy1, hx2, hy2));

        Ellipse2D lens = new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r);
        g2.setColor(new Color(0x0B141C));
        g2.fill(lens);
        // Flüssigkeit in der Lupe (Reagenzglas-Sprache): Teal → Wein, untere Hälfte
        Shape oldClip = g2.getClip();
        g2.clip(lens);
        float level = cy - r * (small ? 0.05f : 0.12f);
        g2.setPaint(new GradientPaint(0, level, TEAL, 0, cy + r, WINE));
        g2.fill(new Rectangle2D.Float(cx - r, level, 2 * r, r * 2));
        if (!small) {
            // Welle an der Oberfläche
            g2.setColor(new Color(79, 224, 216, 200));
            g2.setStroke(new BasicStroke(Math.max(1f, d * 0.012f)));
            Path2D wave = new Path2D.Float();
            wave.moveTo(cx - r, level);
            wave.curveTo(cx - r * 0.4f, level - r * 0.14f, cx + r * 0.1f, level + r * 0.14f, cx + r, level - r * 0.02f);
            g2.draw(wave);
            // Glanz oben links im Glas: schmaler Lichtbogen statt Fleck
            Area crescent = new Area(new Ellipse2D.Float(cx - r * 0.78f, cy - r * 0.8f, r * 1.2f, r * 0.9f));
            crescent.subtract(new Area(new Ellipse2D.Float(cx - r * 0.62f, cy - r * 0.6f, r * 1.3f, r * 1.0f)));
            g2.setPaint(new GradientPaint(cx - r * 0.8f, cy - r * 0.8f, new Color(255, 255, 255, 170),
                    cx + r * 0.2f, cy - r * 0.2f, new Color(255, 255, 255, 0)));
            g2.fill(crescent);
        }
        g2.setClip(oldClip);
        // Ring
        g2.setStroke(new BasicStroke(ringW));
        g2.setColor(TEAL_LIGHT);
        g2.draw(lens);
        if (!small) {
            g2.setStroke(new BasicStroke(Math.max(0.8f, d * 0.01f)));
            g2.setColor(new Color(255, 255, 255, 110));
            g2.draw(new Arc2D.Float(cx - r + ringW * 0.15f, cy - r + ringW * 0.15f, 2 * r - ringW * 0.3f, 2 * r - ringW * 0.3f,
                    100, 80, Arc2D.OPEN));
        }

        // ---------------------------------------------------------------- Glanz über dem Ganzen
        if (!small) {
            Shape clip = g2.getClip();
            g2.clip(inner);
            g2.setPaint(new GradientPaint(0, ix, new Color(255, 255, 255, 46), 0, ix + iw * 0.45f, new Color(255, 255, 255, 0)));
            g2.fill(new Rectangle2D.Float(ix, ix, iw, iw * 0.45f));
            g2.setClip(clip);
        }
        g2.dispose();
    }
}
