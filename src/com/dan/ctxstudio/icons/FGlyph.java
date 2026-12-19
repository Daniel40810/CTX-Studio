package com.dan.ctxstudio.icons;

import java.awt.*;
import java.awt.geom.*;

/**
 * Gemaltes Glyph-Set für CTX Studio (Weg A analog FIconType, app-lokal).
 */
public enum FGlyph implements FIcon {

    DATABASE("Datenbank") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim, x = d * 0.18f, w = d * 0.64f, eh = d * 0.2f;
            Area body = new Area(new Rectangle2D.Float(x, d * 0.22f, w, d * 0.56f));
            body.add(new Area(new Ellipse2D.Float(x, d * 0.12f, w, eh)));
            body.add(new Area(new Ellipse2D.Float(x, d * 0.68f, w, eh)));
            FIconPaint.filled(g2, body, dim);
            g2.setStroke(FIconPaint.stroke(dim, 0.05f));
            g2.setColor(FIconPaint.INK);
            g2.draw(new Ellipse2D.Float(x, d * 0.12f, w, eh));
            g2.draw(new Arc2D.Float(x, d * 0.32f, w, eh, 180, 180, Arc2D.OPEN));
            g2.draw(new Arc2D.Float(x, d * 0.50f, w, eh, 180, 180, Arc2D.OPEN));
        }
    },
    HOME("Start") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            Path2D p = new Path2D.Float();
            p.moveTo(d * 0.5, d * 0.12); p.lineTo(d * 0.88, d * 0.46); p.lineTo(d * 0.76, d * 0.46);
            p.lineTo(d * 0.76, d * 0.86); p.lineTo(d * 0.24, d * 0.86); p.lineTo(d * 0.24, d * 0.46);
            p.lineTo(d * 0.12, d * 0.46); p.closePath();
            FIconPaint.filled(g2, p, dim);
            g2.setColor(FIconPaint.DARK_HOLE);
            g2.fill(new RoundRectangle2D.Float(d * 0.42f, d * 0.6f, d * 0.16f, d * 0.26f, d * 0.06f, d * 0.06f));
        }
    },
    INDEX("Index") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            RoundRectangle2D page = new RoundRectangle2D.Float(d * 0.16f, d * 0.1f, d * 0.56f, d * 0.78f, d * 0.1f, d * 0.1f);
            FIconPaint.filled(g2, page, dim);
            g2.setColor(FIconPaint.INK);
            g2.setStroke(FIconPaint.stroke(dim, 0.06f));
            for (int i = 0; i < 4; i++) {
                float y = d * (0.26f + i * 0.14f);
                g2.draw(new Line2D.Float(d * 0.26f, y, d * (i % 2 == 0 ? 0.6f : 0.48f), y));
            }
            Ellipse2D lens = new Ellipse2D.Float(d * 0.5f, d * 0.5f, d * 0.3f, d * 0.3f);
            g2.setColor(FIconPaint.DARK_HOLE);
            g2.fill(lens);
            g2.setColor(new Color(0x4FE0D8));
            g2.setStroke(FIconPaint.stroke(dim, 0.08f));
            g2.draw(lens);
            g2.draw(new Line2D.Float(d * 0.76f, d * 0.76f, d * 0.9f, d * 0.9f));
        }
    },
    PREFERENCES("Preferences") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            g2.setStroke(FIconPaint.stroke(dim, 0.08f));
            for (int i = 0; i < 3; i++) {
                float y = d * (0.24f + i * 0.26f);
                g2.setColor(new Color(140, 200, 255, 140));
                g2.draw(new Line2D.Float(d * 0.12f, y, d * 0.88f, y));
                float kx = d * (i == 1 ? 0.62f : (i == 0 ? 0.32f : 0.46f));
                Ellipse2D knob = new Ellipse2D.Float(kx - d * 0.11f, y - d * 0.11f, d * 0.22f, d * 0.22f);
                FIconPaint.filled(g2, knob, dim);
                g2.setStroke(FIconPaint.stroke(dim, 0.08f));
            }
        }
    },
    QUERY("Query") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            // Erlenmeyerkolben
            Path2D p = new Path2D.Float();
            p.moveTo(d * 0.4, d * 0.1); p.lineTo(d * 0.6, d * 0.1); p.lineTo(d * 0.6, d * 0.38);
            p.lineTo(d * 0.86, d * 0.84); p.quadTo(d * 0.88, d * 0.9, d * 0.8, d * 0.9);
            p.lineTo(d * 0.2, d * 0.9); p.quadTo(d * 0.12, d * 0.9, d * 0.14, d * 0.84);
            p.lineTo(d * 0.4, d * 0.38); p.closePath();
            g2.setColor(new Color(180, 220, 255, 40));
            g2.fill(p);
            Shape old = g2.getClip();
            g2.clip(p);
            g2.setPaint(FIconPaint.liquid(0, d * 0.55f, d, d * 0.35f));
            g2.fill(new Rectangle2D.Float(0, d * 0.56f, d, d));
            g2.setClip(old);
            FIconPaint.shine(g2, p);
            FIconPaint.rim(g2, p, d * 0.05f);
            g2.setColor(FIconPaint.INK);
            g2.fill(new Ellipse2D.Float(d * 0.42f, d * 0.66f, d * 0.08f, d * 0.08f));
            g2.fill(new Ellipse2D.Float(d * 0.56f, d * 0.74f, d * 0.06f, d * 0.06f));
        }
    },
    DOCUMENT("Dokumente") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            Path2D p = new Path2D.Float();
            p.moveTo(d * 0.2, d * 0.08); p.lineTo(d * 0.62, d * 0.08); p.lineTo(d * 0.82, d * 0.28);
            p.lineTo(d * 0.82, d * 0.92); p.lineTo(d * 0.2, d * 0.92); p.closePath();
            FIconPaint.filled(g2, p, dim);
            g2.setColor(new Color(255, 255, 255, 140));
            Path2D fold = new Path2D.Float();
            fold.moveTo(d * 0.62, d * 0.08); fold.lineTo(d * 0.62, d * 0.28); fold.lineTo(d * 0.82, d * 0.28); fold.closePath();
            g2.fill(fold);
            g2.setColor(FIconPaint.INK);
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(6, (int) (d * 0.26f))));
            FontMetrics fm = g2.getFontMetrics();
            String t = "Aa";
            g2.drawString(t, d * 0.51f - fm.stringWidth(t) / 2f, d * 0.76f);
        }
    },
    THESAURUS("Thesaurus") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            float[][] n = {{0.5f, 0.22f}, {0.2f, 0.74f}, {0.8f, 0.74f}, {0.5f, 0.56f}};
            g2.setStroke(FIconPaint.stroke(dim, 0.06f));
            g2.setColor(new Color(140, 200, 255, 160));
            g2.draw(new Line2D.Float(d * n[0][0], d * n[0][1], d * n[3][0], d * n[3][1]));
            g2.draw(new Line2D.Float(d * n[3][0], d * n[3][1], d * n[1][0], d * n[1][1]));
            g2.draw(new Line2D.Float(d * n[3][0], d * n[3][1], d * n[2][0], d * n[2][1]));
            g2.draw(new Line2D.Float(d * n[1][0], d * n[1][1], d * n[2][0], d * n[2][1]));
            for (int i = 0; i < n.length; i++) {
                float r = d * (i == 3 ? 0.13f : 0.11f);
                FIconPaint.filled(g2, new Ellipse2D.Float(d * n[i][0] - r, d * n[i][1] - r, 2 * r, 2 * r), dim);
            }
        }
    },
    CLASSIFY("Klassifikation") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            float[][] c = {{0.3f, 0.32f, 0.2f}, {0.7f, 0.3f, 0.16f}, {0.48f, 0.72f, 0.2f}};
            for (float[] k : c) {
                Ellipse2D e = new Ellipse2D.Float(d * (k[0] - k[2]), d * (k[1] - k[2]), d * k[2] * 2, d * k[2] * 2);
                g2.setColor(new Color(0, 181, 173, 50));
                g2.fill(e);
                FIconPaint.rim(g2, e, d * 0.04f);
                g2.setColor(FIconPaint.INK);
                float r = d * 0.04f;
                g2.fill(new Ellipse2D.Float(d * k[0] - r, d * k[1] - r, 2 * r, 2 * r));
                g2.fill(new Ellipse2D.Float(d * (k[0] + 0.07f) - r, d * (k[1] + 0.05f) - r, 2 * r, 2 * r));
                g2.fill(new Ellipse2D.Float(d * (k[0] - 0.06f) - r, d * (k[1] + 0.07f) - r, 2 * r, 2 * r));
            }
        }
    },
    TAG("Textanalyse") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            // Etikett: Spitze links, Loch, darin zwei Textzeilen
            Path2D t = new Path2D.Float();
            t.moveTo(d * 0.08, d * 0.5);
            t.lineTo(d * 0.3, d * 0.22);
            t.lineTo(d * 0.84, d * 0.22);
            t.quadTo(d * 0.92, d * 0.22, d * 0.92, d * 0.3);
            t.lineTo(d * 0.92, d * 0.7);
            t.quadTo(d * 0.92, d * 0.78, d * 0.84, d * 0.78);
            t.lineTo(d * 0.3, d * 0.78);
            t.closePath();
            FIconPaint.filled(g2, t, dim);
            float r = d * 0.06f;
            g2.setColor(FIconPaint.DARK_HOLE);
            g2.fill(new Ellipse2D.Float(d * 0.28f - r, d * 0.5f - r, 2 * r, 2 * r));
            g2.setColor(new Color(14, 18, 24, 170));
            g2.setStroke(FIconPaint.stroke(dim, 0.06f));
            g2.draw(new Line2D.Float(d * 0.44f, d * 0.42f, d * 0.8f, d * 0.42f));
            g2.draw(new Line2D.Float(d * 0.44f, d * 0.58f, d * 0.7f, d * 0.58f));
        }
    },
    CHART("Analyse") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            float[] h = {0.35f, 0.6f, 0.45f, 0.75f};
            float bw = d * 0.15f;
            for (int i = 0; i < h.length; i++) {
                float x = d * 0.12f + i * (bw + d * 0.05f);
                RoundRectangle2D b = new RoundRectangle2D.Float(x, d * (0.88f - h[i]), bw, d * h[i], bw * 0.6f, bw * 0.6f);
                FIconPaint.filled(g2, b, dim);
            }
        }
    },
    CONSOLE("SQL-Konsole") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            RoundRectangle2D r = new RoundRectangle2D.Float(d * 0.08f, d * 0.16f, d * 0.84f, d * 0.68f, d * 0.14f, d * 0.14f);
            FIconPaint.filled(g2, r, dim);
            g2.setColor(FIconPaint.DARK_HOLE);
            g2.fill(new RoundRectangle2D.Float(d * 0.14f, d * 0.28f, d * 0.72f, d * 0.5f, d * 0.08f, d * 0.08f));
            g2.setColor(new Color(0x4FE0D8));
            g2.setStroke(FIconPaint.stroke(dim, 0.07f));
            Path2D p = new Path2D.Float();
            p.moveTo(d * 0.24, d * 0.4); p.lineTo(d * 0.36, d * 0.52); p.lineTo(d * 0.24, d * 0.64);
            g2.draw(p);
            g2.draw(new Line2D.Float(d * 0.44f, d * 0.66f, d * 0.66f, d * 0.66f));
        }
    },
    PLUG("Verbinden") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            RoundRectangle2D body = new RoundRectangle2D.Float(d * 0.24f, d * 0.3f, d * 0.52f, d * 0.36f, d * 0.14f, d * 0.14f);
            g2.setStroke(FIconPaint.stroke(dim, 0.08f));
            g2.setColor(FIconPaint.INK);
            g2.draw(new Line2D.Float(d * 0.38f, d * 0.1f, d * 0.38f, d * 0.3f));
            g2.draw(new Line2D.Float(d * 0.62f, d * 0.1f, d * 0.62f, d * 0.3f));
            g2.setColor(new Color(140, 200, 255, 180));
            g2.draw(new Line2D.Float(d * 0.5f, d * 0.66f, d * 0.5f, d * 0.92f));
            FIconPaint.filled(g2, body, dim);
        }
    },
    SYNC("Sync") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            g2.setStroke(FIconPaint.stroke(dim, 0.11f));
            g2.setPaint(FIconPaint.liquidDiagonal(0, 0, d, d));
            g2.draw(new Arc2D.Float(d * 0.2f, d * 0.2f, d * 0.6f, d * 0.6f, 20, 150, Arc2D.OPEN));
            g2.draw(new Arc2D.Float(d * 0.2f, d * 0.2f, d * 0.6f, d * 0.6f, 200, 150, Arc2D.OPEN));
            g2.setColor(FIconPaint.INK);
            arrow(g2, d * 0.22f, d * 0.36f, d * 0.16f, true);
            arrow(g2, d * 0.78f, d * 0.64f, d * 0.16f, false);
        }
    },
    OPTIMIZE("Optimieren") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            Path2D p = new Path2D.Float();
            p.moveTo(d * 0.58, d * 0.06); p.lineTo(d * 0.2, d * 0.56); p.lineTo(d * 0.48, d * 0.56);
            p.lineTo(d * 0.4, d * 0.94); p.lineTo(d * 0.8, d * 0.42); p.lineTo(d * 0.52, d * 0.42); p.closePath();
            FIconPaint.filled(g2, p, dim);
        }
    },
    REBUILD("Rebuild") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c <= 2 - r; c++) {
                    float bw = d * 0.24f;
                    float x = d * 0.14f + c * (bw + d * 0.03f) + r * (bw / 2f);
                    float y = d * 0.68f - r * (d * 0.24f);
                    FIconPaint.filled(g2, new RoundRectangle2D.Float(x, y, bw, d * 0.2f, d * 0.05f, d * 0.05f), dim);
                }
            }
        }
    },
    PLUS("Neu") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            Area a = new Area(new RoundRectangle2D.Float(d * 0.4f, d * 0.12f, d * 0.2f, d * 0.76f, d * 0.08f, d * 0.08f));
            a.add(new Area(new RoundRectangle2D.Float(d * 0.12f, d * 0.4f, d * 0.76f, d * 0.2f, d * 0.08f, d * 0.08f)));
            FIconPaint.filled(g2, a, dim);
        }
    },
    TRASH("Löschen") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            Path2D p = new Path2D.Float();
            p.moveTo(d * 0.22, d * 0.3); p.lineTo(d * 0.78, d * 0.3); p.lineTo(d * 0.7, d * 0.9);
            p.lineTo(d * 0.3, d * 0.9); p.closePath();
            g2.setPaint(new GradientPaint(0, d * 0.3f, new Color(0xE04058), 0, d * 0.9f, new Color(0x4D0010)));
            g2.fill(p);
            FIconPaint.shine(g2, p);
            FIconPaint.rim(g2, p, d * 0.04f);
            g2.setColor(FIconPaint.INK);
            g2.setStroke(FIconPaint.stroke(dim, 0.07f));
            g2.draw(new Line2D.Float(d * 0.14f, d * 0.2f, d * 0.86f, d * 0.2f));
            g2.draw(new Line2D.Float(d * 0.42f, d * 0.1f, d * 0.58f, d * 0.1f));
        }
    },
    REFRESH("Aktualisieren") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            g2.setStroke(FIconPaint.stroke(dim, 0.11f));
            g2.setPaint(FIconPaint.liquidDiagonal(0, 0, d, d));
            g2.draw(new Arc2D.Float(d * 0.18f, d * 0.18f, d * 0.64f, d * 0.64f, 60, 290, Arc2D.OPEN));
            g2.setColor(FIconPaint.INK);
            Path2D t = new Path2D.Float();
            t.moveTo(d * 0.62, d * 0.06); t.lineTo(d * 0.84, d * 0.22); t.lineTo(d * 0.58, d * 0.32); t.closePath();
            g2.fill(t);
        }
    },
    PLAY("Ausführen") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            Path2D p = new Path2D.Float();
            p.moveTo(d * 0.26, d * 0.14); p.lineTo(d * 0.84, d * 0.5); p.lineTo(d * 0.26, d * 0.86); p.closePath();
            FIconPaint.filled(g2, p, dim);
        }
    },
    SCRIPT("Script") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            g2.setStroke(FIconPaint.stroke(dim, 0.1f));
            g2.setPaint(FIconPaint.liquidDiagonal(0, 0, d, d));
            Path2D l = new Path2D.Float();
            l.moveTo(d * 0.36, d * 0.24); l.lineTo(d * 0.12, d * 0.5); l.lineTo(d * 0.36, d * 0.76);
            g2.draw(l);
            Path2D r = new Path2D.Float();
            r.moveTo(d * 0.64, d * 0.24); r.lineTo(d * 0.88, d * 0.5); r.lineTo(d * 0.64, d * 0.76);
            g2.draw(r);
            g2.setColor(FIconPaint.INK);
            g2.draw(new Line2D.Float(d * 0.56f, d * 0.18f, d * 0.44f, d * 0.82f));
        }
    },
    CLOCK("Planen") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            Ellipse2D c = new Ellipse2D.Float(d * 0.1f, d * 0.1f, d * 0.8f, d * 0.8f);
            FIconPaint.filled(g2, c, dim);
            g2.setColor(FIconPaint.DARK_HOLE);
            g2.fill(new Ellipse2D.Float(d * 0.2f, d * 0.2f, d * 0.6f, d * 0.6f));
            g2.setColor(new Color(0x4FE0D8));
            g2.setStroke(FIconPaint.stroke(dim, 0.08f));
            g2.draw(new Line2D.Float(d * 0.5f, d * 0.5f, d * 0.5f, d * 0.28f));
            g2.draw(new Line2D.Float(d * 0.5f, d * 0.5f, d * 0.66f, d * 0.58f));
        }
    },
    WARNING("Warnung") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            Path2D p = new Path2D.Float();
            p.moveTo(d * 0.5, d * 0.1); p.lineTo(d * 0.92, d * 0.86); p.lineTo(d * 0.08, d * 0.86); p.closePath();
            g2.setPaint(new GradientPaint(0, d * 0.1f, new Color(0xF0C040), 0, d * 0.86f, new Color(0xB04000)));
            g2.fill(p);
            FIconPaint.shine(g2, p);
            FIconPaint.rim(g2, p, d * 0.04f);
            g2.setColor(FIconPaint.DARK_HOLE);
            g2.setStroke(FIconPaint.stroke(dim, 0.09f));
            g2.draw(new Line2D.Float(d * 0.5f, d * 0.38f, d * 0.5f, d * 0.6f));
            g2.fill(new Ellipse2D.Float(d * 0.45f, d * 0.68f, d * 0.1f, d * 0.1f));
        }
    },
    SAVE("Speichern") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            RoundRectangle2D r = new RoundRectangle2D.Float(d * 0.14f, d * 0.14f, d * 0.72f, d * 0.72f, d * 0.12f, d * 0.12f);
            FIconPaint.filled(g2, r, dim);
            g2.setColor(FIconPaint.DARK_HOLE);
            g2.fill(new Rectangle2D.Float(d * 0.3f, d * 0.14f, d * 0.4f, d * 0.24f));
            g2.setColor(FIconPaint.INK);
            g2.fill(new RoundRectangle2D.Float(d * 0.26f, d * 0.54f, d * 0.48f, d * 0.24f, d * 0.05f, d * 0.05f));
        }
    },
    EXPORT("Export") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            RoundRectangle2D tray = new RoundRectangle2D.Float(d * 0.12f, d * 0.56f, d * 0.76f, d * 0.32f, d * 0.1f, d * 0.1f);
            FIconPaint.filled(g2, tray, dim);
            g2.setColor(FIconPaint.INK);
            g2.setStroke(FIconPaint.stroke(dim, 0.1f));
            g2.draw(new Line2D.Float(d * 0.5f, d * 0.12f, d * 0.5f, d * 0.6f));
            Path2D a = new Path2D.Float();
            a.moveTo(d * 0.32, d * 0.3); a.lineTo(d * 0.5, d * 0.12); a.lineTo(d * 0.68, d * 0.3);
            g2.draw(a);
        }
    },
    SEARCH("Suche") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            Ellipse2D lens = new Ellipse2D.Float(d * 0.12f, d * 0.12f, d * 0.52f, d * 0.52f);
            g2.setColor(new Color(0, 181, 173, 60));
            g2.fill(lens);
            FIconPaint.shine(g2, lens);
            g2.setStroke(FIconPaint.stroke(dim, 0.1f));
            g2.setPaint(FIconPaint.liquidDiagonal(0, 0, d, d));
            g2.draw(lens);
            g2.draw(new Line2D.Float(d * 0.58f, d * 0.58f, d * 0.88f, d * 0.88f));
        }
    },
    TREE("Baum") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            g2.setColor(new Color(140, 200, 255, 160));
            g2.setStroke(FIconPaint.stroke(dim, 0.06f));
            g2.draw(new Line2D.Float(d * 0.24f, d * 0.3f, d * 0.24f, d * 0.76f));
            g2.draw(new Line2D.Float(d * 0.24f, d * 0.5f, d * 0.5f, d * 0.5f));
            g2.draw(new Line2D.Float(d * 0.24f, d * 0.76f, d * 0.5f, d * 0.76f));
            FIconPaint.filled(g2, new RoundRectangle2D.Float(d * 0.1f, d * 0.1f, d * 0.3f, d * 0.22f, d * 0.06f, d * 0.06f), dim);
            FIconPaint.filled(g2, new RoundRectangle2D.Float(d * 0.5f, d * 0.4f, d * 0.4f, d * 0.2f, d * 0.06f, d * 0.06f), dim);
            FIconPaint.filled(g2, new RoundRectangle2D.Float(d * 0.5f, d * 0.66f, d * 0.4f, d * 0.2f, d * 0.06f, d * 0.06f), dim);
        }
    },
    GEAR("Einstellungen") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim, cx = d / 2f, cy = d / 2f;
            Area gear = new Area(new Ellipse2D.Float(d * 0.2f, d * 0.2f, d * 0.6f, d * 0.6f));
            for (int i = 0; i < 8; i++) {
                AffineTransform at = AffineTransform.getRotateInstance(Math.PI / 4 * i, cx, cy);
                gear.add(new Area(at.createTransformedShape(new RoundRectangle2D.Float(cx - d * 0.07f, d * 0.08f, d * 0.14f, d * 0.2f, d * 0.04f, d * 0.04f))));
            }
            gear.subtract(new Area(new Ellipse2D.Float(d * 0.38f, d * 0.38f, d * 0.24f, d * 0.24f)));
            FIconPaint.filled(g2, gear, dim);
        }
    },
    CHECK("OK") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            g2.setStroke(FIconPaint.stroke(dim, 0.14f));
            g2.setPaint(FIconPaint.liquidDiagonal(0, 0, d, d));
            Path2D p = new Path2D.Float();
            p.moveTo(d * 0.16, d * 0.52); p.lineTo(d * 0.4, d * 0.76); p.lineTo(d * 0.86, d * 0.24);
            g2.draw(p);
        }
    },
    CLOSE("Schließen") {
        public void paintGlyph(Graphics2D g2, int dim) {
            FIconPaint.hints(g2);
            float d = dim;
            g2.setStroke(FIconPaint.stroke(dim, 0.12f));
            g2.setColor(FIconPaint.INK);
            g2.draw(new Line2D.Float(d * 0.24f, d * 0.24f, d * 0.76f, d * 0.76f));
            g2.draw(new Line2D.Float(d * 0.76f, d * 0.24f, d * 0.24f, d * 0.76f));
        }
    };

    private final String displayName;

    FGlyph(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    static void arrow(Graphics2D g2, float x, float y, float s, boolean up) {
        Path2D t = new Path2D.Float();
        if (up) {
            t.moveTo(x - s * 0.6, y + s * 0.2); t.lineTo(x, y - s * 0.6); t.lineTo(x + s * 0.6, y + s * 0.2);
        } else {
            t.moveTo(x - s * 0.6, y - s * 0.2); t.lineTo(x, y + s * 0.6); t.lineTo(x + s * 0.6, y - s * 0.2);
        }
        t.closePath();
        g2.fill(t);
    }
}
