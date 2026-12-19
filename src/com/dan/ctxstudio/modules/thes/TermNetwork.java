package com.dan.ctxstudio.modules.thes;

import com.dan.ctxstudio.ui.FTheme;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Begriffsnetz in Java2D: Begriffe als Glas-Pillen, BT/NT als Pfeil vom Ober- zum Unterbegriff, RT gestrichelt,
 * Synonyme kurz und kräftig; neue Beziehungen türkis, entfernte schwach gestrichelt. Animiert mit
 * {@link ForceLayout}, bis das Netz ruht. Ziehen verschiebt (und pinnt) einen Begriff, Ziehen des Hintergrunds
 * verschiebt die Ansicht, Mausrad zoomt, Doppelklick navigiert, Shift+Ziehen auf einen anderen Begriff verbindet.
 */
class TermNetwork extends JComponent {

    interface Host {
        void navigate(String key);
        void connect(String from, String to);
    }

    private static final Color SYN_COLOR = new Color(0xF0C674);
    private static final Color HIER_COLOR = FTheme.TEAL;
    private static final Color RT_COLOR = FTheme.MAGENTA;
    private static final Stroke DASHED = new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{6f, 5f}, 0f);
    private static final Stroke DOTTED = new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{2f, 5f}, 0f);

    private final Host host;
    private final ForceLayout layout = new ForceLayout();
    private final Map<String, Point2D.Double> remembered = new HashMap<>();
    private final Set<String> pinned = new HashSet<>();
    private final javax.swing.Timer timer;
    private String message = "Kein Thesaurus gewählt.";
    private double zoom = 1.0, panX, panY;
    private ForceLayout.Node hover, dragNode, connectFrom, selected;
    private Point2D connectTo;
    private Point pressPoint, panStart;
    private double panStartX, panStartY, dragDx, dragDy;
    private boolean fitPending;

    TermNetwork(Host host) {
        this.host = host;
        setOpaque(false);
        setFont(FTheme.FONT);
        setToolTipText("");
        timer = new javax.swing.Timer(16, e -> tick());
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (isShowing() && !layout.isSettled()) timer.start();
                if (!isShowing()) timer.stop();
            }
        });
        MouseAdapter m = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { pressed(e); }
            @Override public void mouseDragged(MouseEvent e) { dragged(e); }
            @Override public void mouseReleased(MouseEvent e) { released(e); }
            @Override public void mouseMoved(MouseEvent e) { moved(e); }
            @Override public void mouseClicked(MouseEvent e) { clicked(e); }
            @Override public void mouseExited(MouseEvent e) { if (hover != null) { hover = null; repaint(); } }
            @Override public void mouseWheelMoved(MouseWheelEvent e) { wheel(e); }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
        addMouseWheelListener(m);
    }

    // ================================================================== Daten

    /** Ein Hinweis statt eines Netzes (leer, zu groß …). */
    void showMessage(String text) {
        rememberPositions();
        layout.nodes.clear();
        layout.edges.clear();
        message = text;
        timer.stop();
        repaint();
    }

    /**
     * Neues Netz. Begriffe, die schon da waren, behalten ihre Position (und ihren Pin); neue erscheinen neben
     * einem schon platzierten Nachbarn – reproduzierbar über den Hash des Begriffs.
     */
    void setGraph(List<ForceLayout.Node> nodes, List<ForceLayout.Edge> edges, boolean fit) {
        rememberPositions();
        message = null;
        FontMetrics fm = getFontMetrics(FTheme.FONT);
        Map<String, ForceLayout.Node> byKey = new HashMap<>();
        for (ForceLayout.Node n : nodes) {
            n.w = fm.stringWidth(n.key) + 26;
            n.h = 26;
            byKey.put(n.key, n);
        }
        // Neue Mitte: das ganze Bild so verschieben, dass sie im Ursprung liegt (kein Springen einzelner Begriffe)
        for (ForceLayout.Node n : nodes) {
            Point2D.Double c = n.center && !pinned.contains(n.key) ? remembered.get(n.key) : null;
            if (c == null) continue;
            double ox = c.x, oy = c.y;
            for (Point2D.Double p : remembered.values()) { p.x -= ox; p.y -= oy; }
        }
        // Platzieren: Mitte, bekannte Positionen, dann Nachbarn (Breitensuche über die Kanten)
        Set<ForceLayout.Node> placed = new HashSet<>();
        for (ForceLayout.Node n : nodes) {
            Point2D.Double p = remembered.get(n.key);
            if (n.center && !pinned.contains(n.key)) { n.x = 0; n.y = 0; placed.add(n); }
            else if (p != null) { n.x = p.x; n.y = p.y; placed.add(n); }
            n.pinned = pinned.contains(n.key) || n.center;
        }
        boolean progress = true;
        while (progress) {
            progress = false;
            for (ForceLayout.Edge e : edges) {
                ForceLayout.Node from = placed.contains(e.a) ? e.a : placed.contains(e.b) ? e.b : null;
                ForceLayout.Node to = from == e.a ? e.b : e.a;
                if (from == null || placed.contains(to)) continue;
                double ang = (to.key.hashCode() & 0xffff) / 65535.0 * Math.PI * 2;
                double r = 120 + (to.key.hashCode() >>> 16 & 0x3f);
                to.x = from.x + Math.cos(ang) * r;
                to.y = from.y + Math.sin(ang) * r + (e.type == ForceLayout.Type.HIER ? (to == e.b ? 60 : -60) : 0);
                placed.add(to);
                progress = true;
            }
        }
        for (ForceLayout.Node n : nodes) {
            if (placed.contains(n)) continue;
            double ang = (n.key.hashCode() & 0xffff) / 65535.0 * Math.PI * 2;
            double r = 160 + (n.key.hashCode() >>> 16 & 0xff);
            n.x = Math.cos(ang) * r;
            n.y = Math.sin(ang) * r;
        }
        layout.nodes.clear();
        layout.nodes.addAll(nodes);
        layout.edges.clear();
        layout.edges.addAll(edges);
        selected = selected == null ? null : byKey.get(selected.key);
        hover = null;
        if (fit) { panX = 0; panY = 0; fitPending = true; }
        restart();
    }

    private void rememberPositions() {
        for (ForceLayout.Node n : layout.nodes) remembered.put(n.key, new Point2D.Double(n.x, n.y));
    }

    int nodeCount() { return layout.nodes.size(); }

    int edgeCount() {
        int c = 0;
        for (ForceLayout.Edge e : layout.edges) if (e.status != 2) c++;
        return c;
    }

    /** Alle Pins lösen und neu würfeln. */
    void rearrange() {
        pinned.clear();
        remembered.clear();
        for (ForceLayout.Node n : layout.nodes) {
            n.pinned = n.center;
            if (n.center) { n.x = 0; n.y = 0; continue; }
            double ang = (n.key.hashCode() & 0xffff) / 65535.0 * Math.PI * 2;
            double r = 120 + (n.key.hashCode() >>> 16 & 0xff);
            n.x = Math.cos(ang) * r;
            n.y = Math.sin(ang) * r;
            n.vx = 0;
            n.vy = 0;
        }
        fitPending = true;
        restart();
    }

    private void restart() {
        layout.reset();
        if (isShowing()) timer.start();
        repaint();
    }

    private void tick() {
        if (!isShowing()) { timer.stop(); return; }
        for (int i = 0; i < 2 && !layout.isSettled(); i++) layout.step();
        if (layout.isSettled()) {
            timer.stop();
            if (fitPending) { fitPending = false; fit(false); }
        }
        repaint();
    }

    /** Ansicht so zoomen und verschieben, dass alles sichtbar ist (höchstens Zoom 1, außer enlarge). */
    void fit(boolean enlarge) {
        if (layout.nodes.isEmpty() || getWidth() < 50) return;
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (ForceLayout.Node n : layout.nodes) {
            minX = Math.min(minX, n.x - n.w / 2);
            maxX = Math.max(maxX, n.x + n.w / 2);
            minY = Math.min(minY, n.y - n.h / 2);
            maxY = Math.max(maxY, n.y + n.h / 2);
        }
        double w = maxX - minX + 60, h = maxY - minY + 80;
        double z = Math.min(getWidth() / w, getHeight() / h);
        zoom = Math.max(0.25, enlarge ? Math.min(2.0, z) : Math.min(1.0, z));
        double cx = (minX + maxX) / 2, cy = (minY + maxY) / 2;
        panX = -cx * zoom;
        panY = -cy * zoom;
        repaint();
    }

    // ================================================================== Koordinaten

    private Point2D toWorld(Point p) {
        return new Point2D.Double((p.x - getWidth() / 2.0 - panX) / zoom, (p.y - getHeight() / 2.0 - panY) / zoom);
    }

    private ForceLayout.Node nodeAt(Point p) {
        Point2D w = toWorld(p);
        for (int i = layout.nodes.size() - 1; i >= 0; i--) {
            ForceLayout.Node n = layout.nodes.get(i);
            if (Math.abs(w.getX() - n.x) <= n.w / 2 && Math.abs(w.getY() - n.y) <= n.h / 2) return n;
        }
        return null;
    }

    // ================================================================== Maus

    private void pressed(MouseEvent e) {
        requestFocusInWindow();
        pressPoint = e.getPoint();
        ForceLayout.Node n = nodeAt(e.getPoint());
        if (n != null && SwingUtilities.isLeftMouseButton(e)) {
            if (e.isShiftDown()) {
                connectFrom = n;
                connectTo = toWorld(e.getPoint());
            } else {
                dragNode = n;
                Point2D w = toWorld(e.getPoint());
                dragDx = n.x - w.getX();
                dragDy = n.y - w.getY();
            }
            selected = n;
        } else {
            panStart = e.getPoint();
            panStartX = panX;
            panStartY = panY;
        }
        repaint();
    }

    private void dragged(MouseEvent e) {
        if (connectFrom != null) {
            connectTo = toWorld(e.getPoint());
            hover = nodeAt(e.getPoint());
        } else if (dragNode != null) {
            Point2D w = toWorld(e.getPoint());
            dragNode.x = w.getX() + dragDx;
            dragNode.y = w.getY() + dragDy;
            dragNode.pinned = true;
            pinned.add(dragNode.key);
            restart();
        } else if (panStart != null) {
            panX = panStartX + e.getX() - panStart.x;
            panY = panStartY + e.getY() - panStart.y;
        }
        repaint();
    }

    private void released(MouseEvent e) {
        if (connectFrom != null) {
            ForceLayout.Node to = nodeAt(e.getPoint());
            ForceLayout.Node from = connectFrom;
            connectFrom = null;
            connectTo = null;
            repaint();
            if (to != null && to != from) host.connect(from.key, to.key);
        }
        dragNode = null;
        panStart = null;
    }

    private void moved(MouseEvent e) {
        ForceLayout.Node n = nodeAt(e.getPoint());
        if (n != hover) {
            hover = n;
            setCursor(Cursor.getPredefinedCursor(n == null ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
            repaint();
        }
    }

    private void clicked(MouseEvent e) {
        if (e.getClickCount() != 2 || !SwingUtilities.isLeftMouseButton(e)) return;
        ForceLayout.Node n = nodeAt(e.getPoint());
        if (n != null) host.navigate(n.key);
    }

    private void wheel(MouseWheelEvent e) {
        double old = zoom;
        zoom = Math.max(0.25, Math.min(3.0, zoom * Math.pow(1.12, -e.getPreciseWheelRotation())));
        // um den Mauspunkt zoomen
        double mx = e.getX() - getWidth() / 2.0, my = e.getY() - getHeight() / 2.0;
        panX = mx - (mx - panX) * zoom / old;
        panY = my - (my - panY) * zoom / old;
        repaint();
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        ForceLayout.Node n = nodeAt(e.getPoint());
        if (n == null) return null;
        int out = 0;
        for (ForceLayout.Edge ed : layout.edges) if (ed.status != 2 && (ed.a == n || ed.b == n)) out++;
        StringBuilder sb = new StringBuilder("<html><b>").append(TermCard.esc(n.key)).append("</b>");
        if (n.isPreferred) sb.append(" · Vorzugsbegriff");
        if (n.isNew) sb.append(" · neu");
        sb.append("<br>").append(out).append(out == 1 ? " Beziehung im Bild" : " Beziehungen im Bild");
        if (!n.languages.isEmpty()) sb.append("<br>Übersetzungen: ").append(n.languages);
        sb.append("<br><i>Doppelklick: zum Begriff</i></html>");
        return sb.toString();
    }

    // ================================================================== Zeichnen

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        if (message != null) {
            g2.setFont(FTheme.FONT);
            g2.setColor(FTheme.TEXT_DIM);
            FontMetrics fm = g2.getFontMetrics();
            int y = getHeight() / 2 - fm.getHeight();
            for (String line : message.split("\n")) {
                g2.drawString(line, (getWidth() - fm.stringWidth(line)) / 2, y);
                y += fm.getHeight() + 2;
            }
            g2.dispose();
            return;
        }
        AffineTransform base = g2.getTransform();
        g2.translate(getWidth() / 2.0 + panX, getHeight() / 2.0 + panY);
        g2.scale(zoom, zoom);
        ForceLayout.Node focus = hover != null ? hover : selected;
        for (ForceLayout.Edge e : layout.edges) if (e.status == 2) paintEdge(g2, e, focus);
        for (ForceLayout.Edge e : layout.edges) if (e.status != 2) paintEdge(g2, e, focus);
        if (connectFrom != null && connectTo != null) {
            g2.setColor(FTheme.TEAL_LIGHT);
            g2.setStroke(DASHED);
            g2.draw(new Line2D.Double(connectFrom.x, connectFrom.y, connectTo.getX(), connectTo.getY()));
        }
        for (ForceLayout.Node n : layout.nodes) paintNode(g2, n, focus);
        g2.setTransform(base);
        paintLegend(g2);
        g2.dispose();
    }

    private void paintEdge(Graphics2D g2, ForceLayout.Edge e, ForceLayout.Node focus) {
        boolean lit = focus != null && (e.a == focus || e.b == focus);
        int alpha = focus == null || lit ? 230 : 120;
        Color c = e.type == ForceLayout.Type.SYN ? SYN_COLOR : e.type == ForceLayout.Type.RT ? RT_COLOR : HIER_COLOR;
        if (e.status == 1) c = FTheme.TEAL_LIGHT;
        if (e.status == 2) {
            g2.setColor(FTheme.alpha(FTheme.TEXT_MUTED, 170));
            g2.setStroke(DOTTED);
        } else if (e.type == ForceLayout.Type.RT) {
            g2.setColor(FTheme.alpha(c, alpha));
            g2.setStroke(DASHED);
        } else {
            g2.setColor(FTheme.alpha(c, alpha));
            g2.setStroke(new BasicStroke(e.type == ForceLayout.Type.SYN ? 3.2f : lit ? 2.0f : 1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        }
        Point2D p1 = border(e.a, e.b.x, e.b.y), p2 = border(e.b, e.a.x, e.a.y);
        g2.draw(new Line2D.Double(p1, p2));
        if (e.type == ForceLayout.Type.HIER && e.status != 2) {
            // Pfeil am Unterbegriff
            double ang = Math.atan2(p2.getY() - p1.getY(), p2.getX() - p1.getX());
            Path2D a = new Path2D.Double();
            a.moveTo(p2.getX(), p2.getY());
            a.lineTo(p2.getX() - 9 * Math.cos(ang - 0.4), p2.getY() - 9 * Math.sin(ang - 0.4));
            a.lineTo(p2.getX() - 9 * Math.cos(ang + 0.4), p2.getY() - 9 * Math.sin(ang + 0.4));
            a.closePath();
            g2.fill(a);
        }
        if (e.type == ForceLayout.Type.HIER && !e.kind.isEmpty() && e.status != 2) {
            String k = "G".equals(e.kind) ? "generisch" : "P".equals(e.kind) ? "Teil" : "Instanz";
            g2.setFont(FTheme.FONT_SMALL);
            FontMetrics fm = g2.getFontMetrics();
            double mx = (p1.getX() + p2.getX()) / 2, my = (p1.getY() + p2.getY()) / 2;
            g2.setColor(FTheme.alpha(FTheme.BG, 200));
            g2.fill(new RoundRectangle2D.Double(mx - fm.stringWidth(k) / 2.0 - 4, my - 8, fm.stringWidth(k) + 8, 15, 8, 8));
            g2.setColor(FTheme.TEXT_DIM);
            g2.drawString(k, (float) (mx - fm.stringWidth(k) / 2.0), (float) (my + 4));
        }
    }

    /** Schnittpunkt der Verbindung zur Pille (Rechteck-Näherung). */
    private static Point2D border(ForceLayout.Node n, double tx, double ty) {
        double dx = tx - n.x, dy = ty - n.y;
        if (Math.abs(dx) < 1e-6 && Math.abs(dy) < 1e-6) return new Point2D.Double(n.x, n.y);
        double hw = n.w / 2 + 2, hh = n.h / 2 + 2;
        double t = Math.min(Math.abs(dx) < 1e-6 ? Double.MAX_VALUE : hw / Math.abs(dx), Math.abs(dy) < 1e-6 ? Double.MAX_VALUE : hh / Math.abs(dy));
        return new Point2D.Double(n.x + dx * t, n.y + dy * t);
    }

    private void paintNode(Graphics2D g2, ForceLayout.Node n, ForceLayout.Node focus) {
        RoundRectangle2D r = new RoundRectangle2D.Double(n.x - n.w / 2, n.y - n.h / 2, n.w, n.h, n.h, n.h);
        Composite old = g2.getComposite();
        if (n.depth >= 2 && n != focus) g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.78f));
        FTheme.shadow(g2, r, 3);
        FTheme.glass(g2, r, n == hover ? 1f : 0f);
        if (n.center || n.current) FTheme.halo(g2, r, FTheme.TEAL_LIGHT, 1f);
        else if (n == selected) FTheme.halo(g2, r, FTheme.MAGENTA, 0.8f);
        if (n.isNew) {
            g2.setStroke(new BasicStroke(1.4f));
            g2.setColor(FTheme.TEAL_LIGHT);
            g2.draw(r);
        } else if (n.inRing) {
            g2.setStroke(new BasicStroke(1.2f));
            g2.setColor(FTheme.alpha(SYN_COLOR, 150));
            g2.draw(r);
        }
        g2.setFont(n.center ? FTheme.FONT_BOLD : FTheme.FONT);
        FontMetrics fm = g2.getFontMetrics();
        g2.setColor(n.isNew ? FTheme.TEAL_LIGHT : FTheme.TEXT);
        g2.drawString(n.key, (float) (n.x - fm.stringWidth(n.key) / 2.0), (float) (n.y + fm.getAscent() / 2.0 - 1));
        g2.setFont(FTheme.FONT_SMALL);
        FontMetrics sm = g2.getFontMetrics();
        if (n.isPreferred) {
            String t = "PT";
            double bx = n.x - n.w / 2 - 4, by = n.y - n.h / 2 - 7;
            g2.setColor(SYN_COLOR);
            g2.fill(new RoundRectangle2D.Double(bx, by, sm.stringWidth(t) + 8, 14, 7, 7));
            g2.setColor(FTheme.BG);
            g2.drawString(t, (float) bx + 4, (float) by + 11);
        }
        if (!n.languages.isEmpty()) {
            double bx = n.x + n.w / 2 - sm.stringWidth(n.languages) - 4, by = n.y - n.h / 2 - 7;
            g2.setColor(FTheme.alpha(FTheme.INFO, 210));
            g2.fill(new RoundRectangle2D.Double(bx - 4, by, sm.stringWidth(n.languages) + 8, 14, 7, 7));
            g2.setColor(FTheme.BG);
            g2.drawString(n.languages, (float) bx, (float) by + 11);
        }
        g2.setComposite(old);
    }

    private void paintLegend(Graphics2D g2) {
        g2.setFont(FTheme.FONT_SMALL);
        FontMetrics fm = g2.getFontMetrics();
        String[] labels = {"BT → NT", "RT", "SYN", "neu", "entfernt"};
        int x = 10, y = getHeight() - 12;
        for (int i = 0; i < labels.length; i++) {
            switch (i) {
                case 0: g2.setColor(HIER_COLOR); g2.setStroke(new BasicStroke(1.8f)); break;
                case 1: g2.setColor(RT_COLOR); g2.setStroke(DASHED); break;
                case 2: g2.setColor(SYN_COLOR); g2.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); break;
                case 3: g2.setColor(FTheme.TEAL_LIGHT); g2.setStroke(new BasicStroke(1.8f)); break;
                default: g2.setColor(FTheme.TEXT_MUTED); g2.setStroke(DOTTED);
            }
            g2.drawLine(x, y - 4, x + 22, y - 4);
            g2.setColor(FTheme.TEXT_DIM);
            g2.drawString(labels[i], x + 28, y);
            x += 28 + fm.stringWidth(labels[i]) + 16;
        }
        String z = Math.round(zoom * 100) + " %";
        g2.drawString(z, getWidth() - fm.stringWidth(z) - 10, y);
    }
}
