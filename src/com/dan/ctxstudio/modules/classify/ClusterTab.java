package com.dan.ctxstudio.modules.classify;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.ClusterSet;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Clustering mit CTX_CLS.CLUSTERING im Speicher (KMEAN oder TEXTK, ganzer Index oder eine CONTAINS-Teilmenge):
 * Cluster-Karte, Begriffe und Dokumente je Cluster; „Als Tabellen speichern“ legt das Ergebnis in zwei Tabellen
 * mit Oracles Struktur ab. Gespeicherte Ergebnisse lassen sich wieder öffnen.
 */
final class ClusterTab extends ClassifyTab {

    private final FComboBox<CtxClassifyDao.Source> source = new FComboBox<>();
    private final FRadioButton kmean = new FRadioButton("KMEAN");
    private final FRadioButton textk = new FRadioButton("TEXTK");
    private final JSpinner clusterNum = new JSpinner(new SpinnerNumberModel(8, 2, 200, 1));
    private final JSpinner depth = new JSpinner(new SpinnerNumberModel(1, 1, 5, 1));
    private final FTextField similarity = new FTextField("0.2", 4);
    private final JLabel numLabel = FLabel.dim("Cluster");
    private final JLabel depthLabel = FLabel.dim("Tiefe");
    private final JLabel simLabel = FLabel.dim("Ähnlichkeit");
    private final FTextField query = new FTextField("", 18);
    private final FButton runBtn = new FButton("Clustern", FGlyph.PLAY, FButtonVariant.PRIMARY);
    private final FButton saveBtn = new FButton("Speichern", FGlyph.SAVE, FButtonVariant.GHOST);
    private final JLabel info = FLabel.dim(" ");

    private final ClusterMap map = new ClusterMap();
    private final JLabel title = FLabel.title("Kein Cluster gewählt");
    private final JLabel terms = FLabel.dim(" ");
    private final FRowTableModel docModel = new FRowTableModel("Dokument", "Score", "Text").types(Long.class, Double.class, String.class);
    private final FTable docTable = new FTable(docModel);
    private final FScoreBarRenderer bar = new FScoreBarRenderer(1);
    private final FButton openBtn = new FButton("Öffnen", FGlyph.DOCUMENT, FButtonVariant.GHOST);

    private ClusterSet set;
    private CtxClassifyDao.Source setSource;
    private Map<Long, String> previews = new HashMap<>();
    private final List<ClusterSet.Doc> shown = new ArrayList<>();
    /** Gespeichertes Ergebnis: {Dokumenttabelle, Clustertabelle} oder null (Speicher). */
    private String[] loadedTables;
    private CtxClassifyDao.ClusterSpec lastSpec;

    ClusterTab(Host host) {
        super(host);
        ButtonGroup bg = new ButtonGroup();
        bg.add(kmean);
        bg.add(textk);
        kmean.setSelected(true);
        kmean.setOpaque(false);
        textk.setOpaque(false);
        kmean.setToolTipText("K-Means, hierarchisch: CLUSTER_NUM legt die Zahl der Blätter fest");
        textk.setToolTipText("TEXTK: findet die Zahl der Cluster selbst (MIN_SIMILARITY, HIERARCHY_DEPTH)");
        clusterNum.setToolTipText("CLUSTER_NUM – gewünschte Zahl der Cluster (Oracles Standard 200 ist für kleine Mengen viel zu hoch)");
        depth.setToolTipText("HIERARCHY_DEPTH");
        similarity.setToolTipText("MIN_SIMILARITY (0 … 1)");
        query.setPlaceholder("optional: CONTAINS-Abfrage für eine Teilmenge");
        query.setToolTipText("Nur Dokumente clustern, die diese Abfrage treffen");
        kmean.addActionListener(e -> methodChanged());
        textk.addActionListener(e -> methodChanged());
        clusterNum.addChangeListener(e -> host.scriptChanged(this));
        depth.addChangeListener(e -> host.scriptChanged(this));
        source.addActionListener(e -> host.scriptChanged(this));
        query.addActionListener(e -> run());
        runBtn.addActionListener(e -> run());
        saveBtn.setToolTipText("Ergebnis aus dem Speicher in zwei Tabellen (Dokumente / Cluster) ablegen");
        saveBtn.addActionListener(e -> save());
        openBtn.addActionListener(e -> openSelected());

        JPanel r1 = new JPanel(new BorderLayout(8, 0));
        r1.setOpaque(false);
        r1.add(width(FLabel.dim("Quelle"), 66), BorderLayout.WEST);
        r1.add(source, BorderLayout.CENTER);
        JPanel r1b = new JPanel(new BorderLayout(8, 0));
        r1b.setOpaque(false);
        r1b.add(width(FLabel.dim("Verfahren"), 66), BorderLayout.WEST);
        r1b.add(row(kmean, textk, numLabel, width(clusterNum, 64), depthLabel, width(depth, 56), simLabel, width(similarity, 56)), BorderLayout.CENTER);
        JPanel r2 = new JPanel(new BorderLayout(8, 0));
        r2.setOpaque(false);
        r2.add(width(FLabel.dim("Teilmenge"), 66), BorderLayout.WEST);
        r2.add(query, BorderLayout.CENTER);
        JPanel btns = new JPanel(new GridLayout(1, 2, 6, 0));
        btns.setOpaque(false);
        btns.add(runBtn);
        btns.add(saveBtn);
        r2.add(btns, BorderLayout.EAST);
        JPanel north = new JPanel();
        north.setOpaque(false);
        north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
        for (JComponent c : new JComponent[]{r1, r1b, r2, info}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
            north.add(c);
            north.add(Box.createVerticalStrut(6));
        }
        add(north, BorderLayout.NORTH);

        map.setListener(this::clusterSelected);
        docTable.getColumnModel().getColumn(0).setPreferredWidth(80);
        docTable.getColumnModel().getColumn(1).setPreferredWidth(110);
        docTable.getColumnModel().getColumn(2).setPreferredWidth(320);
        docTable.getColumnModel().getColumn(1).setCellRenderer(bar);
        docTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) openSelected();
            }
        });
        docTable.getSelectionModel().addListSelectionListener(e -> openBtn.setEnabled(docTable.getSelectedModelRow() >= 0));
        JPanel right = new JPanel(new BorderLayout(0, 6));
        right.setOpaque(false);
        right.setBorder(new EmptyBorder(0, 6, 0, 0));
        JPanel head = new JPanel(new BorderLayout(0, 2));
        head.setOpaque(false);
        head.add(title, BorderLayout.NORTH);
        terms.setVerticalAlignment(SwingConstants.TOP);
        head.add(terms, BorderLayout.CENTER);
        right.add(head, BorderLayout.NORTH);
        right.add(docTable.wrap(), BorderLayout.CENTER);
        JPanel rb = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        rb.setOpaque(false);
        rb.add(openBtn);
        right.add(rb, BorderLayout.SOUTH);
        FSplitPane split = new FSplitPane(JSplitPane.HORIZONTAL_SPLIT, map, right);
        split.setResizeWeight(0.5);
        split.setInitialRatio(0.5);
        add(split, BorderLayout.CENTER);
        methodChanged();
        showSet(null, null);
    }

    @Override
    void sourcesChanged() {
        CtxClassifyDao.Source d = host.defaultSource();
        fillSources(source, host.sources(), d == null ? null : d.index);
    }

    private void methodChanged() {
        boolean k = kmean.isSelected();
        numLabel.setVisible(k);
        clusterNum.setVisible(k);
        depthLabel.setVisible(!k);
        depth.setVisible(!k);
        simLabel.setVisible(!k);
        similarity.setVisible(!k);
        revalidate();
        host.scriptChanged(this);
    }

    private CtxClassifyDao.ClusterSpec spec() {
        CtxClassifyDao.ClusterSpec s = new CtxClassifyDao.ClusterSpec();
        s.source = (CtxClassifyDao.Source) source.getSelectedItem();
        s.textk = textk.isSelected();
        s.query = query.getText().trim();
        if (s.textk) {
            s.attributes.put("HIERARCHY_DEPTH", String.valueOf(depth.getValue()));
            String sim = similarity.getText().trim().replace(',', '.');
            if (!sim.isEmpty()) s.attributes.put("MIN_SIMILARITY", sim);
        } else {
            s.attributes.put("CLUSTER_NUM", String.valueOf(clusterNum.getValue()));
        }
        return s;
    }

    private void run() {
        CtxClassifyDao.ClusterSpec s = spec();
        if (s.source == null) {
            FDialogs.info(this, "Clustern", "Keine Dokumentquelle (CONTEXT-Index) gewählt.");
            return;
        }
        if (s.textk) {
            try {
                double v = Double.parseDouble(s.attributes.getOrDefault("MIN_SIMILARITY", "0.2"));
                if (v < 0 || v > 1) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                FDialogs.info(this, "Clustern", "MIN_SIMILARITY muss eine Zahl zwischen 0 und 1 sein.");
                return;
            }
        }
        runBtn.setEnabled(false);
        info.setText("Clustering läuft …");
        long t0 = System.currentTimeMillis();
        StudioContext.get().run("Clustering " + s.source.index, () -> {
            ClusterSet cs = host.dao().cluster(s);
            Set<Long> keys = new HashSet<>();
            for (ClusterSet.Doc d : cs.docs) keys.add(d.docid);
            return new Object[]{cs, host.dao().previews(s.source, keys)};
        }, r -> {
            runBtn.setEnabled(true);
            lastSpec = s;
            loadedTables = null;
            @SuppressWarnings("unchecked") Map<Long, String> p = (Map<Long, String>) r[1];
            previews = p;
            showSet((ClusterSet) r[0], s.source);
            info.setText(info.getText() + " · " + (System.currentTimeMillis() - t0) + " ms");
        }, err -> {
            runBtn.setEnabled(true);
            info.setText("<html><font color='#E04058'>Clustering fehlgeschlagen</font> – siehe Meldung.</html>");
            FDialogs.error(this, "Clustering", err);
        });
    }

    /** Gespeichertes Ergebnis öffnen (aus der Liste links). */
    void openTables(String docTable, String groupTable) {
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        info.setText("Lade " + docTable + " / " + groupTable + " …");
        StudioContext.get().run("Cluster-Ergebnis " + docTable + " laden", () -> {
            ClusterSet cs = host.dao().loadClusters(docTable, groupTable);
            Set<Long> keys = new HashSet<>();
            for (ClusterSet.Doc d : cs.docs) keys.add(d.docid);
            return new Object[]{cs, s == null ? new HashMap<Long, String>() : host.dao().previews(s, keys)};
        }, r -> {
            loadedTables = new String[]{docTable, groupTable};
            lastSpec = null;
            @SuppressWarnings("unchecked") Map<Long, String> p = (Map<Long, String>) r[1];
            previews = p;
            showSet((ClusterSet) r[0], s);
        });
    }

    String[] loadedTables() { return loadedTables; }

    private void showSet(ClusterSet cs, CtxClassifyDao.Source s) {
        set = cs;
        setSource = s;
        map.setClusters(cs);
        saveBtn.setEnabled(cs != null && loadedTables == null && !cs.clusters.isEmpty());
        if (cs == null) {
            info.setText("KMEAN läuft mit Punkt als Dezimalzeichen (unter deutschem NLS scheitert es sonst in Oracle).");
        } else {
            info.setText((loadedTables == null ? "Im Speicher" : loadedTables[0]) + " · " + cs.distinctDocs() + " Dokumente · " + cs.docs.size()
                    + " Zuordnungen · " + cs.clusters.size() + " Cluster (" + cs.leafCount() + " Blätter)");
        }
        ClusterSet.Cluster first = null;
        if (cs != null) for (ClusterSet.Cluster c : cs.clusters.values()) if (c.isLeaf() && (first == null || c.size > first.size)) first = c;
        map.select(first);
        clusterSelected(first);
        host.scriptChanged(this);
    }

    private void clusterSelected(ClusterSet.Cluster c) {
        shown.clear();
        if (c == null || set == null) {
            title.setText(set == null ? "Kein Ergebnis" : "Cluster wählen");
            terms.setText(" ");
            docModel.clear();
            openBtn.setEnabled(false);
            return;
        }
        title.setText("Cluster " + c.id + (c.label.isEmpty() ? "" : " – " + c.label));
        List<String> t = c.terms(12);
        terms.setText("<html>" + (c.isLeaf() ? c.size + " Dokumente" : c.children.size() + " Unterknoten") + String.format(Locale.GERMANY, " · Qualität %.2f", c.quality)
                + (t.isEmpty() ? "" : "<br><font color='#4FE0D8'>" + esc(String.join(", ", t)) + "</font>") + "</html>");
        List<Object[]> rows = new ArrayList<>();
        double max = 0;
        for (ClusterSet.Doc d : set.docsOf(c)) {
            shown.add(d);
            max = Math.max(max, d.score);
            String p = previews.get(d.docid);
            rows.add(new Object[]{d.docid, d.score, p == null ? "" : p.replaceAll("\\s+", " ")});
        }
        bar.setMax(max <= 0 ? 1 : max);
        docModel.setRows(rows);
        openBtn.setEnabled(false);
    }

    private void openSelected() {
        int m = docTable.getSelectedModelRow();
        if (m < 0 || m >= shown.size() || setSource == null) return;
        host.openDoc(setSource, String.valueOf(shown.get(m).docid), null);
    }

    private void save() {
        if (set == null) return;
        CtxClassifyDao.Source s = setSource;
        String base = "CLUSTER_" + (s == null ? "ERGEBNIS" : s.table);
        if (base.length() > 22) base = base.substring(0, 22);
        FTextField docT = new FTextField(base + "_DOK", 22);
        FTextField grpT = new FTextField(base + "_GRUPPE", 22);
        FDialog d = new FDialog(SwingUtilities.getWindowAncestor(this), "Clustering als Tabellen speichern");
        d.setLogo(FGlyph.SAVE);
        Forms f = new Forms();
        f.caption("Zwei neue Tabellen mit der Struktur von CTX_CLS.CLUSTERING");
        f.add("Dokumente", docT);
        f.add("Cluster", grpT);
        d.getBody().add(f.panel());
        d.addOkCancel("Speichern");
        if (!d.showDialog()) return;
        String a = docT.getText().trim().toUpperCase(Locale.ROOT), b = grpT.getText().trim().toUpperCase(Locale.ROOT);
        if (!a.matches("[A-Z][A-Z0-9_$#]{0,29}") || !b.matches("[A-Z][A-Z0-9_$#]{0,29}") || a.equals(b)) {
            FDialogs.error(this, "Speichern", "Bitte zwei verschiedene, gültige Tabellennamen angeben.");
            return;
        }
        ClusterSet cs = set;
        StudioContext.get().run("Clustering als " + a + " / " + b + " speichern", () -> {
            host.dao().saveClusters(cs, a, b);
            return null;
        }, x -> {
            loadedTables = new String[]{a, b};
            saveBtn.setEnabled(false);
            info.setText("<html><font color='#2ECC8F'>Gespeichert</font> als " + a + " / " + b + " · " + cs.docs.size() + " Zuordnungen, "
                    + cs.clusters.size() + " Cluster</html>");
            host.reload(null, null);
        });
    }

    @Override
    String script() {
        if (loadedTables != null && lastSpec == null) {
            return "-- Gespeichertes Clustering\nSELECT clusterid, parent, sze, quality_score, label, descript\n  FROM " + loadedTables[1]
                    + "\n ORDER BY clusterid;\n\nSELECT docid, clusterid, score\n  FROM " + loadedTables[0] + "\n ORDER BY clusterid, score DESC;\n";
        }
        CtxClassifyDao.ClusterSpec s = lastSpec != null && set != null && loadedTables == null ? lastSpec : spec();
        if (s.source == null) return "-- Clustering: Dokumentquelle wählen.";
        String sc = CtxClassifyDao.clusterScript(s);
        if (set != null && loadedTables == null) sc += "\n-- „Als Tabellen speichern“ legt an:\n" + CtxClassifyDao.saveScript("CLUSTER_…_DOK", "CLUSTER_…_GRUPPE");
        return sc;
    }

    @Override
    String hint() {
        return set == null ? "CTX_CLS.CLUSTERING im Speicher" : set.clusters.size() + " Cluster";
    }
}
