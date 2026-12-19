package com.dan.ctxstudio.modules.classify;

import com.dan.ctxstudio.model.ClusterSet;
import com.dan.ctxstudio.ui.FTheme;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;

/**
 * Cluster-Karte: Blasen je Cluster, Fläche nach Zahl der Dokumente, Farbe nach Qualität (magenta = locker,
 * türkis = dicht). Hierarchische Ergebnisse (KMEAN) erscheinen verschachtelt: innere Knoten als gläserne Hüllen.
 * Klick wählt einen Cluster.
 */
final class ClusterMap extends JComponent {

    private static final double GAP = 3;

    private ClusterSet set;
    private final List<ClusterSet.Cluster> roots = new ArrayList<>();
    private double rootR;
    private double qMin, qMax;
    private ClusterSet.Cluster selected, hover;
    private Consumer<ClusterSet.Cluster> listener;
    /** Zeichenmaßstab und Mitte. */
    private double scale = 1, cx, cy;

    ClusterMap() {
        setOpaque(false);
        setPreferredSize(new Dimension(420, 360));
        ToolTipManager.sharedInstance().registerComponent(this);
        MouseAdapter m = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) {
                ClusterSet.Cluster c = at(e.getPoint());
                if (c != hover) {
                    hover = c;
                    repaint();
                }
            }

            @Override public void mouseExited(MouseEvent e) {
                hover = null;
                repaint();
            }

            @Override public void mouseClicked(MouseEvent e) {
                ClusterSet.Cluster c = at(e.getPoint());
                select(c);
                if (listener != null) listener.accept(c);
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
    }

    void setListener(Consumer<ClusterSet.Cluster> l) { listener = l; }

    void select(ClusterSet.Cluster c) {
        selected = c;
        repaint();
    }

    void setClusters(ClusterSet s) {
        set = s;
        selected = hover = null;
        roots.clear();
        if (s != null) {
            roots.addAll(s.roots);
            qMin = Double.MAX_VALUE;
            qMax = -Double.MAX_VALUE;
            for (ClusterSet.Cluster c : s.clusters.values()) {
                if (!c.isLeaf()) continue;
                qMin = Math.min(qMin, c.quality);
                qMax = Math.max(qMax, c.quality);
            }
            layout(s);
        }
        repaint();
    }

    // -------------------------------------------------------------- Layout

    private void layout(ClusterSet s) {
        for (ClusterSet.Cluster c : roots) size(c);
        List<ClusterSet.Cluster> top = new ArrayList<>(roots);
        rootR = pack(top);
        for (ClusterSet.Cluster c : top) place(c, c.x, c.y);
    }

    /** Radius eines Knotens (Blätter nach Größe, innere Knoten aus dem Packen der Kinder); Kinder relativ zur Mitte. */
    private double size(ClusterSet.Cluster c) {
        if (c.isLeaf()) {
            c.r = 6 + 4.2 * Math.sqrt(Math.max(1, c.size));
            return c.r;
        }
        for (ClusterSet.Cluster k : c.children) size(k);
        c.r = pack(c.children) + 3;
        return c.r;
    }

    /**
     * Kreise gierig packen: größte zuerst, jeder weitere an den Rand eines vorhandenen, so nah an der Mitte wie
     * möglich ohne Überlappung. Danach auf den Schwerpunkt zentrieren. Liefert den Hüllradius.
     */
    private static double pack(List<ClusterSet.Cluster> cs) {
        if (cs.isEmpty()) return 0;
        List<ClusterSet.Cluster> order = new ArrayList<>(cs);
        order.sort((a, b) -> Double.compare(b.r, a.r));
        List<ClusterSet.Cluster> placed = new ArrayList<>();
        for (ClusterSet.Cluster c : order) {
            if (placed.isEmpty()) {
                c.x = 0;
                c.y = 0;
                placed.add(c);
                continue;
            }
            double bestD = Double.MAX_VALUE, bx = 0, by = 0;
            for (ClusterSet.Cluster p : placed) {
                for (int a = 0; a < 36; a++) {
                    double ang = a * Math.PI / 18;
                    double d = p.r + c.r + GAP;
                    double x = p.x + Math.cos(ang) * d, y = p.y + Math.sin(ang) * d;
                    boolean free = true;
                    for (ClusterSet.Cluster q : placed) {
                        double dx = q.x - x, dy = q.y - y;
                        if (Math.sqrt(dx * dx + dy * dy) < q.r + c.r + GAP - 0.01) { free = false; break; }
                    }
                    if (!free) continue;
                    double dist = Math.sqrt(x * x + y * y);
                    if (dist < bestD) { bestD = dist; bx = x; by = y; }
                }
            }
            c.x = bx;
            c.y = by;
            placed.add(c);
        }
        // Hülle um die Mitte der Begrenzungsbox (für zwei Kreise exakt, sonst eine gute Näherung)
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
        for (ClusterSet.Cluster c : placed) {
            x0 = Math.min(x0, c.x - c.r);
            y0 = Math.min(y0, c.y - c.r);
            x1 = Math.max(x1, c.x + c.r);
            y1 = Math.max(y1, c.y + c.r);
        }
        double mx = (x0 + x1) / 2, my = (y0 + y1) / 2;
        double r = 0;
        for (ClusterSet.Cluster c : placed) {
            c.x -= mx;
            c.y -= my;
            r = Math.max(r, Math.sqrt(c.x * c.x + c.y * c.y) + c.r);
        }
        return r;
    }

    /** Relative in absolute Koordinaten (Layout-Raum, Mitte 0/0). */
    private static void place(ClusterSet.Cluster c, double x, double y) {
        c.x = x;
        c.y = y;
        for (ClusterSet.Cluster k : c.children) place(k, x + k.x, y + k.y);
    }

    // -------------------------------------------------------------- Zeichnen

    private Color color(ClusterSet.Cluster c) {
        double t = qMax - qMin < 1e-9 ? Math.max(0, Math.min(1, c.quality)) : (c.quality - qMin) / (qMax - qMin);
        return FTheme.blend(FTheme.MAGENTA, FTheme.TEAL, (float) t);
    }

    private Ellipse2D shape(ClusterSet.Cluster c) {
        double x = cx + c.x * scale, y = cy + c.y * scale, r = c.r * scale;
        return new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        if (set == null || roots.isEmpty()) {
            g2.setColor(FTheme.TEXT_MUTED);
            g2.setFont(FTheme.FONT);
            String s = set == null ? "Noch kein Clustering – „Clustern“ oder links ein gespeichertes Ergebnis wählen." : "Das Ergebnis enthält keine Cluster.";
            g2.drawString(s, 16, 28);
            g2.dispose();
            return;
        }
        int legendH = 30;
        double avail = Math.min(getWidth(), getHeight() - legendH) - 16;
        scale = rootR <= 0 ? 1 : avail / (2 * rootR);
        cx = getWidth() / 2.0;
        cy = (getHeight() - legendH) / 2.0;
        for (ClusterSet.Cluster c : roots) paintNode(g2, c, 0);
        paintLegend(g2, getHeight() - legendH + 6);
        g2.dispose();
    }

    private void paintNode(Graphics2D g2, ClusterSet.Cluster c, int depth) {
        Ellipse2D e = shape(c);
        if (!c.isLeaf()) {
            g2.setColor(FTheme.alpha(Color.WHITE, 8 + Math.min(depth, 3) * 4));
            g2.fill(e);
            g2.setColor(c == selected ? Color.WHITE : c == hover ? FTheme.LINE_STRONG : FTheme.LINE);
            g2.setStroke(new BasicStroke(c == selected ? 2f : 1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{4f, 4f}, 0f));
            g2.draw(e);
            g2.setStroke(new BasicStroke(1f));
            for (ClusterSet.Cluster k : c.children) paintNode(g2, k, depth + 1);
            return;
        }
        Color base = color(c);
        double r = e.getWidth() / 2;
        Point2D center = new Point2D.Double(e.getCenterX() - r * 0.3, e.getCenterY() - r * 0.35);
        g2.setPaint(new RadialGradientPaint(center, (float) Math.max(1, r * 1.3), new float[]{0f, 0.7f, 1f},
                new Color[]{FTheme.blend(base, Color.WHITE, 0.35f), base, FTheme.blend(base, FTheme.BG, 0.45f)}));
        g2.fill(e);
        g2.setColor(new Color(255, 255, 255, 55));
        g2.fill(new Ellipse2D.Double(e.getCenterX() - r * 0.55, e.getCenterY() - r * 0.8, r * 0.9, r * 0.45));
        if (c == hover || c == selected) {
            g2.setColor(c == selected ? Color.WHITE : FTheme.TEAL_LIGHT);
            g2.setStroke(new BasicStroke(c == selected ? 2.5f : 1.5f));
            g2.draw(e);
            g2.setStroke(new BasicStroke(1f));
        } else {
            g2.setColor(FTheme.alpha(Color.WHITE, 70));
            g2.draw(e);
        }
        if (r >= 18) {
            List<String> terms = c.terms(r >= 40 ? 2 : 1);
            g2.setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD));
            FontMetrics fm = g2.getFontMetrics();
            int lines = terms.size() + 1;
            int y0 = (int) (e.getCenterY() - lines * fm.getHeight() / 2.0 + fm.getAscent());
            g2.setColor(Color.WHITE);
            String sz = String.valueOf(c.size);
            g2.drawString(sz, (int) (e.getCenterX() - fm.stringWidth(sz) / 2.0), y0);
            g2.setFont(FTheme.FONT_SMALL);
            fm = g2.getFontMetrics();
            for (int i = 0; i < terms.size(); i++) {
                String t = terms.get(i);
                while (fm.stringWidth(t) > 2 * r - 8 && t.length() > 3) t = t.substring(0, t.length() - 2) + "…";
                g2.setColor(new Color(255, 255, 255, 220));
                g2.drawString(t, (int) (e.getCenterX() - fm.stringWidth(t) / 2.0), y0 + (i + 1) * fm.getHeight());
            }
        }
    }

    private void paintLegend(Graphics2D g2, int y) {
        g2.setFont(FTheme.FONT_SMALL);
        g2.setColor(FTheme.TEXT_DIM);
        g2.drawString("Qualität", 10, y + 12);
        int x = 64, w = 120;
        g2.setPaint(new GradientPaint(x, 0, FTheme.MAGENTA, x + w, 0, FTheme.TEAL));
        g2.fill(new RoundRectangle2D.Float(x, y + 3, w, 10, 10, 10));
        g2.setColor(FTheme.TEXT_MUTED);
        String range = String.format(Locale.GERMANY, "%.2f – %.2f", qMin == Double.MAX_VALUE ? 0 : qMin, qMax == -Double.MAX_VALUE ? 0 : qMax);
        g2.drawString(range, x + w + 8, y + 12);
        String hint = "Fläche = Dokumente";
        int hx = x + w + 20 + g2.getFontMetrics().stringWidth(range);
        if (hx + g2.getFontMetrics().stringWidth(hint) < getWidth() - 6) g2.drawString(hint, hx, y + 12);
    }

    private ClusterSet.Cluster at(Point p) {
        if (set == null) return null;
        ClusterSet.Cluster best = null;
        for (ClusterSet.Cluster c : set.clusters.values()) {
            if (!shape(c).contains(p)) continue;
            // innerster (kleinster) Kreis gewinnt
            if (best == null || c.r < best.r) best = c;
        }
        return best;
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        ClusterSet.Cluster c = at(e.getPoint());
        if (c == null) return null;
        StringBuilder sb = new StringBuilder("<html><b>Cluster ").append(c.id).append("</b>");
        if (!c.label.isEmpty()) sb.append(" – ").append(ClassifyTab.esc(c.label));
        sb.append("<br>").append(c.isLeaf() ? c.size + " Dokumente" : c.children.size() + " Unterknoten, " + c.totalSize() + " Dokumente");
        sb.append(String.format(Locale.GERMANY, " · Qualität %.2f", c.quality));
        List<String> t = c.terms(8);
        if (!t.isEmpty()) sb.append("<br><font color='#8A9AAA'>").append(ClassifyTab.esc(String.join(", ", t))).append("</font>");
        return sb.append("</html>").toString();
    }
}
