package com.dan.ctxstudio.modules.thes;

import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.ThesDraft;
import com.dan.ctxstudio.model.ThesModel;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Reiter „Netz“: Umgebung des gewählten Begriffs (2 Ebenen) oder der ganze Thesaurus (bis {@value #MAX_NODES}
 * Begriffe) als Federnetz, im Entwurfsstand – neue Begriffe und Beziehungen türkis, entfernte gestrichelt.
 */
class NetworkTab extends JPanel {

    static final int MAX_NODES = 200;
    private static final int DEPTH = 2;

    private final FRadioButton around = new FRadioButton("Umgebung (2 Ebenen)");
    private final FRadioButton all = new FRadioButton("Ganzer Thesaurus");
    private final FButton rearrange = new FButton("", FGlyph.REFRESH, FButtonVariant.GHOST);
    private final FButton fit = new FButton("", FGlyph.SEARCH, FButtonVariant.GHOST);
    private final JLabel info = FLabel.dim(" ");
    private final TermNetwork network;
    private ThesDraft draft;
    private String center;
    private String shownThesaurus;
    private boolean shownAll;

    NetworkTab(TermNetwork.Host host) {
        super(new BorderLayout(0, 6));
        setOpaque(false);
        setBorder(new EmptyBorder(10, 4, 4, 4));
        network = new TermNetwork(host);

        ButtonGroup bg = new ButtonGroup();
        bg.add(around);
        bg.add(all);
        around.setSelected(true);
        around.setOpaque(false);
        all.setOpaque(false);
        all.setToolTipText("Alle Begriffe – bis " + MAX_NODES + " Begriffe");
        around.addActionListener(e -> rebuild(true));
        all.addActionListener(e -> rebuild(true));
        rearrange.setToolTipText("Neu anordnen: Pins lösen und das Netz neu auslegen");
        fit.setToolTipText("Einpassen: Zoom und Ausschnitt so wählen, dass alles sichtbar ist");
        rearrange.addActionListener(e -> network.rearrange());
        fit.addActionListener(e -> network.fit(true));

        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.setOpaque(false);
        JPanel modes = new JPanel();
        modes.setOpaque(false);
        modes.setLayout(new BoxLayout(modes, BoxLayout.X_AXIS));
        modes.add(around);
        modes.add(Box.createHorizontalStrut(10));
        modes.add(all);
        top.add(modes, BorderLayout.WEST);
        FToolbar tb = new FToolbar();
        tb.add(rearrange);
        tb.add(fit);
        top.add(tb, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        JPanel canvas = new JPanel(new BorderLayout());
        canvas.setBackground(FTheme.PANEL);
        canvas.setBorder(BorderFactory.createLineBorder(FTheme.LINE));
        canvas.add(network, BorderLayout.CENTER);
        add(canvas, BorderLayout.CENTER);

        JLabel hint = FLabel.dim("Doppelklick: zum Begriff · Ziehen: verschieben und pinnen · Shift+Ziehen auf einen Begriff: Beziehung · Mausrad: Zoom");
        JPanel south = new JPanel(new BorderLayout(0, 2));
        south.setOpaque(false);
        south.add(info, BorderLayout.NORTH);
        south.add(hint, BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);
    }

    /** Neuer Entwurfsstand oder neue Mitte. */
    void update(ThesDraft d, String centerKey) {
        draft = d;
        center = centerKey;
        rebuild(false);
    }

    private void rebuild(boolean modeChanged) {
        if (draft == null) {
            shownThesaurus = null;
            info.setText(" ");
            network.showMessage("Kein Thesaurus gewählt.");
            return;
        }
        ThesModel m = draft.current();
        boolean whole = all.isSelected();
        // neu einpassen bei anderem Thesaurus oder Moduswechsel, sonst Positionen behalten
        boolean fitNow = modeChanged || !m.name.equals(shownThesaurus) || whole != shownAll;
        shownThesaurus = m.name;
        shownAll = whole;
        Map<String, Integer> depth = new LinkedHashMap<>();
        if (whole) {
            if (m.size() == 0) {
                info.setText(" ");
                network.showMessage("Der Thesaurus ist leer.");
                return;
            }
            if (m.size() > MAX_NODES) {
                info.setText(m.size() + " Begriffe");
                network.showMessage("Der Thesaurus hat " + m.size() + " Begriffe – das ganze Netz zeigt höchstens " + MAX_NODES + ".\n"
                        + "Bitte „Umgebung“ wählen.");
                return;
            }
            for (String k : m.sortedKeys()) depth.put(k, center != null && center.equals(k) ? 0 : 1);
        } else {
            if (center == null || !m.has(center)) {
                info.setText(" ");
                network.showMessage("Begriff links wählen – das Netz zeigt seine Umgebung.");
                return;
            }
            depth.put(center, 0);
            Deque<String> queue = new ArrayDeque<>();
            queue.add(center);
            boolean capped = false;
            while (!queue.isEmpty()) {
                String k = queue.poll();
                int d = depth.get(k);
                if (d >= DEPTH) continue;
                Set<String> next = new TreeSet<>(ThesModel.order());
                next.addAll(neighbours(m, k));
                // entfernte Beziehungen des Mittelbegriffs auch zeigen, solange der Begriff noch existiert
                if (d == 0) for (String x : neighbours(draft.original(), k)) if (m.has(x)) next.add(x);
                for (String x : next) {
                    if (depth.containsKey(x)) continue;
                    if (depth.size() >= MAX_NODES) { capped = true; break; }
                    depth.put(x, d + 1);
                    queue.add(x);
                }
            }
            if (capped) info.setForeground(FTheme.WARN); else info.setForeground(FTheme.TEXT_DIM);
        }

        Map<String, ForceLayout.Node> nodes = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : depth.entrySet()) {
            ForceLayout.Node n = new ForceLayout.Node(e.getKey());
            n.depth = e.getValue();
            n.center = !whole && e.getValue() == 0;
            n.current = whole && e.getKey().equals(center);
            n.isNew = draft.isNew(e.getKey());
            ThesModel.Ring r = m.ring(e.getKey());
            n.inRing = r != null;
            n.isPreferred = r != null && e.getKey().equals(r.pt);
            ThesModel.Term t = m.term(e.getKey());
            if (t != null && !t.translations.isEmpty()) {
                List<String> langs = new ArrayList<>();
                for (String l : t.translations.keySet()) langs.add(l.length() > 2 ? l.substring(0, 2) : l);
                n.languages = String.join(" ", langs);
            }
            nodes.put(e.getKey(), n);
        }
        List<ForceLayout.Edge> edges = new ArrayList<>();
        ThesModel o = draft.original();
        for (ThesModel.Hier h : m.allHier()) {
            ForceLayout.Node a = nodes.get(h.broader), b = nodes.get(h.narrower);
            if (a != null && b != null) edges.add(new ForceLayout.Edge(a, b, ForceLayout.Type.HIER, h.kind, o.hasHier(h.broader, h.narrower, h.kind) ? 0 : 1));
        }
        for (ThesModel.Hier h : o.allHier()) {
            if (m.hasHier(h.broader, h.narrower, h.kind)) continue;
            ForceLayout.Node a = nodes.get(h.broader), b = nodes.get(h.narrower);
            if (a != null && b != null) edges.add(new ForceLayout.Edge(a, b, ForceLayout.Type.HIER, h.kind, 2));
        }
        for (List<String> p : m.allRelated()) {
            ForceLayout.Node a = nodes.get(p.get(0)), b = nodes.get(p.get(1));
            if (a != null && b != null) edges.add(new ForceLayout.Edge(a, b, ForceLayout.Type.RT, null, o.hasRelated(p.get(0), p.get(1)) ? 0 : 1));
        }
        for (List<String> p : o.allRelated()) {
            if (m.hasRelated(p.get(0), p.get(1))) continue;
            ForceLayout.Node a = nodes.get(p.get(0)), b = nodes.get(p.get(1));
            if (a != null && b != null) edges.add(new ForceLayout.Edge(a, b, ForceLayout.Type.RT, null, 2));
        }
        addRings(m, o, nodes, edges, false);
        addRings(o, m, nodes, edges, true);

        network.setGraph(new ArrayList<>(nodes.values()), edges, fitNow);
        int rel = network.edgeCount();
        info.setText(nodes.size() + " Begriffe · " + rel + (rel == 1 ? " Beziehung" : " Beziehungen")
                + (whole ? "" : depth.size() >= MAX_NODES ? " · auf " + MAX_NODES + " Begriffe begrenzt" : ""));
    }

    /** Synonymringe als Stern um den Vorzugsbegriff (ohne PT: um den ersten Begriff). */
    private static void addRings(ThesModel m, ThesModel other, Map<String, ForceLayout.Node> nodes, List<ForceLayout.Edge> edges, boolean removed) {
        for (ThesModel.Ring r : m.allRings()) {
            List<String> mem = new ArrayList<>(r.members);
            mem.sort(ThesModel.order());
            String hub = r.pt != null ? r.pt : mem.get(0);
            for (String x : mem) {
                if (x.equals(hub)) continue;
                ForceLayout.Node a = nodes.get(hub), b = nodes.get(x);
                if (a == null || b == null) continue;
                boolean inOther = other.has(hub) && other.has(x) && other.sameRing(hub, x);
                if (removed) {
                    if (!inOther) edges.add(new ForceLayout.Edge(a, b, ForceLayout.Type.SYN, null, 2));
                } else {
                    edges.add(new ForceLayout.Edge(a, b, ForceLayout.Type.SYN, null, inOther ? 0 : 1));
                }
            }
        }
    }

    /** Alle direkten Nachbarn: Ober-, Unter-, verwandte Begriffe und Synonyme. */
    private static Set<String> neighbours(ThesModel m, String k) {
        Set<String> s = new LinkedHashSet<>();
        if (!m.has(k)) return s;
        for (ThesModel.Hier h : m.broader(k)) s.add(h.broader);
        for (ThesModel.Hier h : m.narrower(k)) s.add(h.narrower);
        s.addAll(m.related(k));
        ThesModel.Ring r = m.ring(k);
        if (r != null) s.addAll(r.members);
        s.remove(k);
        return s;
    }
}
