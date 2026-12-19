package com.dan.ctxstudio.modules.thes;

import java.util.ArrayList;
import java.util.List;

/**
 * Feder-Masse-Layout für das Begriffsnetz: Federn je Beziehungsart (SYN kurz, BT/NT mittel, RT lang),
 * Abstoßung zwischen allen Begriffen, leichte Schwerkraft zur Mitte, ein sanfter Zug „Oberbegriff oben“
 * und Dämpfung. {@link #step()} liefert die kinetische Energie; das Netz gilt als ruhig, wenn sie
 * eine Weile klein bleibt.
 */
final class ForceLayout {

    /** Ein Begriff im Netz. Breite/Höhe in Weltkoordinaten (= Pixel bei Zoom 1). */
    static final class Node {
        final String key;
        double x, y, vx, vy;
        double w = 80, h = 26;
        boolean pinned;
        boolean center;
        boolean current;
        int depth;
        boolean isNew;
        boolean isPreferred;
        boolean inRing;
        String languages = "";
        int idx;

        Node(String key) { this.key = key; }

        double radius() { return 0.35 * w + 0.3 * h; }
    }

    enum Type { HIER, RT, SYN }

    /** Beziehung. Bei HIER ist a der Oberbegriff, b der Unterbegriff. status: 0 normal, 1 neu, 2 entfernt. */
    static final class Edge {
        final Node a, b;
        final Type type;
        final String kind;
        final int status;

        Edge(Node a, Node b, Type type, String kind, int status) {
            this.a = a;
            this.b = b;
            this.type = type;
            this.kind = kind == null ? "" : kind;
            this.status = status;
        }
    }

    private static final double REPULSION = 9000;
    private static final double SPRING = 0.035;
    private static final double GRAVITY = 0.010;
    private static final double DAMPING = 0.80;
    private static final double MAX_SPEED = 38;

    final List<Node> nodes = new ArrayList<>();
    final List<Edge> edges = new ArrayList<>();
    private int calm;
    private int ticks;

    void reset() {
        calm = 0;
        ticks = 0;
    }

    boolean isSettled() {
        return calm > 25 || ticks > 1200 || nodes.size() < 2;
    }

    /** Ein Physikschritt; liefert die kinetische Energie. */
    double step() {
        int n = nodes.size();
        double[] fx = new double[n], fy = new double[n];
        for (int i = 0; i < n; i++) nodes.get(i).idx = i;
        for (int i = 0; i < n; i++) {
            Node a = nodes.get(i);
            for (int j = i + 1; j < n; j++) {
                Node b = nodes.get(j);
                double dx = a.x - b.x, dy = a.y - b.y;
                double d2 = dx * dx + dy * dy;
                if (d2 < 0.01) { dx = (i - j) * 0.5; dy = 0.3; d2 = dx * dx + dy * dy; }
                double d = Math.sqrt(d2);
                double eff = Math.max(12, d - 0.6 * (a.radius() + b.radius()));
                double f = REPULSION / (eff * eff);
                fx[i] += f * dx / d;
                fy[i] += f * dy / d;
                fx[j] -= f * dx / d;
                fy[j] -= f * dy / d;
            }
        }
        for (Edge e : edges) {
            if (e.status == 2) continue;
            int i = e.a.idx, j = e.b.idx;
            double dx = e.b.x - e.a.x, dy = e.b.y - e.a.y;
            double d = Math.max(1, Math.sqrt(dx * dx + dy * dy));
            double rest = (e.type == Type.SYN ? 60 : e.type == Type.HIER ? 105 : 150) + 0.5 * (e.a.radius() + e.b.radius());
            double f = SPRING * (d - rest);
            fx[i] += f * dx / d;
            fy[i] += f * dy / d;
            fx[j] -= f * dx / d;
            fy[j] -= f * dy / d;
            if (e.type == Type.HIER && e.b.y - e.a.y < 70) {
                // Oberbegriff nach oben, Unterbegriff nach unten
                fy[i] -= 0.9;
                fy[j] += 0.9;
            }
        }
        double energy = 0;
        for (int i = 0; i < n; i++) {
            Node a = nodes.get(i);
            if (a.pinned) { a.vx = 0; a.vy = 0; continue; }
            fx[i] -= GRAVITY * a.x;
            fy[i] -= GRAVITY * a.y;
            a.vx = (a.vx + fx[i]) * DAMPING;
            a.vy = (a.vy + fy[i]) * DAMPING;
            double sp = Math.sqrt(a.vx * a.vx + a.vy * a.vy);
            if (sp > MAX_SPEED) { a.vx *= MAX_SPEED / sp; a.vy *= MAX_SPEED / sp; }
            a.x += a.vx;
            a.y += a.vy;
            energy += a.vx * a.vx + a.vy * a.vy;
        }
        ticks++;
        if (energy < 0.08 * Math.max(1, n)) calm++; else calm = 0;
        return energy;
    }
}
