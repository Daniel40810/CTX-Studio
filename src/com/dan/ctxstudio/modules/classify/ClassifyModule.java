package com.dan.ctxstudio.modules.classify;

import com.dan.ctxstudio.app.DocumentOpener;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.app.StudioModule;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.icons.FIcon;
import com.dan.ctxstudio.model.RuleIndex;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.util.*;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.tree.*;

/**
 * Klassifikation und Clustering (Stufe F1): CTXRULE-Klassifikatoren mit ihren Regeltabellen, MATCHES-Werkbank,
 * Auswertung gegen bekannte Kategorien, Training mit CTX_CLS.TRAIN und Clustering mit CTX_CLS.CLUSTERING.
 */
public class ClassifyModule implements StudioModule, ClassifyTab.Host {

    private final JPanel view = new JPanel(new BorderLayout());

    private final DefaultMutableTreeNode root = new DefaultMutableTreeNode();
    private final DefaultTreeModel treeModel = new DefaultTreeModel(root);
    private final JTree tree = new JTree(treeModel);
    private final JLabel listInfo = FLabel.dim("Nicht verbunden.");

    private final JTabbedPane tabs = FTabbedPaneUI.create();
    private final FCodeEditor ddl = new FCodeEditor();
    private final JLabel ddlHint = FLabel.dim(" ");

    private final FButton syncBtn = new FButton("Sync", FGlyph.SYNC, FButtonVariant.GHOST);
    private final FButton dropBtn = new FButton("Löschen", FGlyph.TRASH, FButtonVariant.DANGER);
    private final FButton reloadBtn = new FButton("", FGlyph.REFRESH, FButtonVariant.GHOST);

    private final RulesTab rulesTab;
    private final MatchesTab matchesTab;
    private final EvalTab evalTab;
    private final TrainTab trainTab;
    private final ClusterTab clusterTab;

    private List<RuleIndex> classifiers = new ArrayList<>();
    private List<CtxClassifyDao.Source> sources = new ArrayList<>();
    private List<String[]> clusterResults = new ArrayList<>();
    private RuleIndex current;
    private String[] currentClusters;
    private Map<Long, String> names = new HashMap<>();
    private ClassifySettings settings = new ClassifySettings(null);
    private boolean adjusting;
    private boolean loading;
    private boolean loaded;
    private DocumentOpener documentOpener;
    private BiConsumer<String, String> queryOpener;

    public ClassifyModule() {
        rulesTab = new RulesTab(this);
        matchesTab = new MatchesTab(this);
        evalTab = new EvalTab(this);
        trainTab = new TrainTab(this);
        clusterTab = new ClusterTab(this);
        view.setOpaque(false);
        view.setBorder(new EmptyBorder(16, 18, 12, 18));
        view.add(header(), BorderLayout.NORTH);
        FSplitPane inner = new FSplitPane(JSplitPane.HORIZONTAL_SPLIT, centerCard(), ddlCard());
        inner.setResizeWeight(1.0);
        FSplitPane outer = new FSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCard(), inner);
        outer.setResizeWeight(0.0);
        placeDividers(outer, inner);
        JPanel c = new JPanel(new BorderLayout());
        c.setOpaque(false);
        c.setBorder(new EmptyBorder(12, 0, 0, 0));
        c.add(outer, BorderLayout.CENTER);
        view.add(c, BorderLayout.CENTER);
        updateButtons();
        updateDdl();
    }

    private void placeDividers(FSplitPane outer, FSplitPane inner) {
        final boolean[] done = {false};
        view.addHierarchyListener(e -> {
            if (done[0] || (e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) == 0 || !view.isShowing()) return;
            SwingUtilities.invokeLater(() -> {
                if (done[0] || outer.getWidth() <= 0) return;
                done[0] = true;
                outer.setDividerLocation(250);
                outer.validate();
                inner.setDividerLocation(Math.max(420, inner.getWidth() - 310 - inner.getDividerSize()));
            });
        });
    }

    public void setDocumentOpener(DocumentOpener o) { documentOpener = o; }

    public void setQueryOpener(BiConsumer<String, String> o) { queryOpener = o; }

    // ================================================================== StudioModule

    @Override public String getId() { return "classify"; }
    @Override public String getTitle() { return "Klassifikation"; }
    @Override public FIcon getGlyph() { return FGlyph.CLASSIFY; }
    @Override public JComponent getView() { return view; }

    @Override
    public void sessionChanged(CtxSession s) {
        loaded = false;
        classifiers = new ArrayList<>();
        sources = new ArrayList<>();
        clusterResults = new ArrayList<>();
        current = null;
        currentClusters = null;
        names = new HashMap<>();
        settings = new ClassifySettings(s == null ? null : s.getUser());
        rebuildTree();
        listInfo.setText(s == null ? "Nicht verbunden." : "Lade …");
        notifyClassifier();
        if (s != null && view.isShowing()) reload(null, null);
    }

    @Override
    public void shown() {
        if (!loaded && StudioContext.get().isConnected()) reload(null, null);
    }

    // ================================================================== Aufbau

    private JComponent header() {
        JPanel h = new JPanel(new BorderLayout());
        h.setOpaque(false);
        JPanel t = new JPanel(new BorderLayout(0, 2));
        t.setOpaque(false);
        t.add(FLabel.hero("Klassifikation"), BorderLayout.NORTH);
        t.add(FLabel.dim("CTXRULE und CTX_CLS — Regeln, MATCHES, Auswertung, Training und Clustering"), BorderLayout.CENTER);
        h.add(t, BorderLayout.WEST);
        FToolbar tb = new FToolbar();
        syncBtn.setToolTipText("CTXRULE-Index synchronisieren (CTX_DDL.SYNC_INDEX)");
        dropBtn.setToolTipText("Gewählten Klassifikator oder gespeichertes Cluster-Ergebnis löschen");
        reloadBtn.setToolTipText("Klassifikatoren, Quellen und Cluster-Ergebnisse neu laden");
        syncBtn.addActionListener(e -> sync());
        dropBtn.addActionListener(e -> drop());
        reloadBtn.addActionListener(e -> {
            if (confirmDiscard()) reload(current == null ? null : current.index, null);
        });
        tb.add(syncBtn);
        tb.add(dropBtn);
        tb.separator();
        tb.add(reloadBtn);
        h.add(tb, BorderLayout.EAST);
        return h;
    }

    private JComponent listCard() {
        FGlassPanel card = new FGlassPanel("Klassifikatoren", FGlyph.CLASSIFY);
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setBackground(FTheme.PANEL);
        tree.setRowHeight(0);
        tree.setCellRenderer(new NodeRenderer());
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        ToolTipManager.sharedInstance().registerComponent(tree);
        tree.addTreeSelectionListener(e -> {
            if (adjusting) return;
            TreePath p = tree.getSelectionPath();
            if (p == null) return;
            Object u = ((DefaultMutableTreeNode) p.getLastPathComponent()).getUserObject();
            if (u instanceof RuleIndex) pickClassifier((RuleIndex) u);
            else if (u instanceof String[]) pickClusters((String[]) u);
        });
        card.add(new FScrollPane(tree), BorderLayout.CENTER);
        JPanel foot = new JPanel(new BorderLayout());
        foot.setOpaque(false);
        foot.setBorder(new EmptyBorder(8, 2, 0, 0));
        foot.add(listInfo, BorderLayout.CENTER);
        card.add(foot, BorderLayout.SOUTH);
        card.setMinimumSize(new Dimension(200, 200));
        return card;
    }

    private JComponent centerCard() {
        FGlassPanel c = new FGlassPanel();
        tabs.addTab("Regeln", rulesTab);
        tabs.addTab("MATCHES", matchesTab);
        tabs.addTab("Auswertung", evalTab);
        tabs.addTab("Training", trainTab);
        tabs.addTab("Clustering", clusterTab);
        tabs.addChangeListener(e -> {
            Component sel = tabs.getSelectedComponent();
            if (sel instanceof ClassifyTab) ((ClassifyTab) sel).shown();
            updateDdl();
        });
        c.add(tabs, BorderLayout.CENTER);
        c.setMinimumSize(new Dimension(420, 200));
        return c;
    }

    private JComponent ddlCard() {
        FGlassPanel c = new FGlassPanel("Live-DDL", FGlyph.SCRIPT);
        ddl.setEditable(false);
        c.add(ddl.wrap(), BorderLayout.CENTER);
        FToolbar tb = new FToolbar();
        FButton copy = new FButton("Kopieren", FGlyph.EXPORT, FButtonVariant.GHOST);
        copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(ddl.getText()), null));
        tb.add(copy);
        tb.add(ddlHint);
        c.add(tb, BorderLayout.SOUTH);
        c.setMinimumSize(new Dimension(220, 200));
        return c;
    }

    // ================================================================== Laden

    private StudioContext ctx() { return StudioContext.get(); }

    @Override
    public CtxClassifyDao dao() { return new CtxClassifyDao(ctx().getSession()); }

    @Override
    public void reload(String selectIndex, Runnable after) {
        if (!ctx().isConnected() || loading) return;
        loading = true;
        listInfo.setText("Lade …");
        String[] keepClusters = currentClusters;
        ctx().run("Klassifikatoren laden", () -> {
            CtxClassifyDao d = dao();
            return new Object[]{d.ruleIndexes(), d.sources(), d.clusterResults()};
        }, r -> {
            loading = false;
            loaded = true;
            @SuppressWarnings("unchecked") List<RuleIndex> l = (List<RuleIndex>) r[0];
            @SuppressWarnings("unchecked") List<CtxClassifyDao.Source> s = (List<CtxClassifyDao.Source>) r[1];
            @SuppressWarnings("unchecked") List<String[]> cr = (List<String[]>) r[2];
            classifiers = l;
            sources = s;
            clusterResults = cr;
            String want = selectIndex != null ? selectIndex : current != null ? current.index : null;
            RuleIndex pick = null;
            for (RuleIndex x : l) if (x.index.equals(want)) pick = x;
            if (pick == null && want == null && !l.isEmpty()) pick = l.get(0);
            current = pick;
            if (keepClusters != null) {
                currentClusters = null;
                for (String[] p : cr) if (p[0].equals(keepClusters[0])) currentClusters = p;
            }
            rebuildTree();
            trainTab.setClassifiers(l);
            for (ClassifyTab t : allTabs()) t.sourcesChanged();
            updateListInfo();
            loadNames(() -> {
                notifyClassifier();
                if (after != null) after.run();
            });
        }, err -> {
            loading = false;
            listInfo.setText("Laden fehlgeschlagen – siehe Protokoll.");
            FDialogs.error(view, "Klassifikatoren laden", err);
        });
    }

    private List<ClassifyTab> allTabs() {
        return Arrays.asList(rulesTab, matchesTab, evalTab, trainTab, clusterTab);
    }

    private void updateListInfo() {
        if (!ctx().isConnected()) {
            listInfo.setText("Nicht verbunden.");
            return;
        }
        long svm = classifiers.stream().filter(RuleIndex::isSvm).count();
        listInfo.setText("<html>" + classifiers.size() + " Klassifikatoren (" + (classifiers.size() - svm) + " Regeln, " + svm + " SVM)<br>"
                + clusterResults.size() + " gespeicherte Clusterings · " + sources.size() + " Dokumentquellen</html>");
    }

    /** Namen der Kategorien des aktuellen Klassifikators laden – beim ersten Mal mit Vorschlag einer passenden Tabelle. */
    private void loadNames(Runnable then) {
        RuleIndex ri = current;
        if (ri == null) {
            names = new HashMap<>();
            then.run();
            return;
        }
        String[] known = settings.names(ri.index);
        ctx().run("Kategorienamen", () -> {
            CtxClassifyDao d = dao();
            String[] m = known;
            boolean suggested = false;
            if (m == null) {
                m = d.suggestCategoryTable(ri, d.categoryIds(ri));
                suggested = true;
            }
            Map<Long, String> n = m == null || m.length < 3 ? new HashMap<>() : d.categoryNames(m[0], m[1], m[2]);
            return new Object[]{m, n, suggested};
        }, r -> {
            if (ri != current) return;
            String[] m = (String[]) r[0];
            if (Boolean.TRUE.equals(r[2])) settings.setNames(ri.index, m);
            @SuppressWarnings("unchecked") Map<Long, String> n = (Map<Long, String>) r[1];
            names = n;
            then.run();
        }, err -> {
            names = new HashMap<>();
            then.run();
        });
    }

    private void notifyClassifier() {
        for (ClassifyTab t : allTabs()) t.classifierChanged();
        updateButtons();
        updateDdl();
    }

    // ================================================================== Liste

    private void rebuildTree() {
        adjusting = true;
        root.removeAllChildren();
        DefaultMutableTreeNode g1 = new DefaultMutableTreeNode(new Group("Klassifikatoren", classifiers.size()));
        DefaultMutableTreeNode g2 = new DefaultMutableTreeNode(new Group("Cluster-Ergebnisse", clusterResults.size()));
        DefaultMutableTreeNode sel = null;
        for (RuleIndex r : classifiers) {
            DefaultMutableTreeNode n = new DefaultMutableTreeNode(r);
            g1.add(n);
            if (current != null && r.index.equals(current.index) && currentClusters == null) sel = n;
        }
        for (String[] p : clusterResults) {
            DefaultMutableTreeNode n = new DefaultMutableTreeNode(p);
            g2.add(n);
            if (currentClusters != null && p[0].equals(currentClusters[0])) sel = n;
        }
        root.add(g1);
        root.add(g2);
        treeModel.reload();
        tree.expandRow(0);
        tree.expandRow(1 + classifiers.size());
        if (sel != null) {
            TreePath p = new TreePath(sel.getPath());
            tree.setSelectionPath(p);
            tree.scrollPathToVisible(p);
        }
        adjusting = false;
    }

    private void pickClassifier(RuleIndex r) {
        currentClusters = null;
        if (current != null && current.index.equals(r.index)) {
            if (tabs.getSelectedComponent() == clusterTab) tabs.setSelectedComponent(rulesTab);
            updateButtons();
            return;
        }
        if (!confirmDiscard()) {
            rebuildTree();
            return;
        }
        current = r;
        names = new HashMap<>();
        loadNames(this::notifyClassifier);
        if (tabs.getSelectedComponent() == clusterTab) tabs.setSelectedComponent(rulesTab);
    }

    private void pickClusters(String[] p) {
        currentClusters = p;
        tabs.setSelectedComponent(clusterTab);
        clusterTab.openTables(p[0], p[1]);
        updateButtons();
    }

    private boolean confirmDiscard() {
        if (!rulesTab.isDirty()) return true;
        return FDialogs.confirm(view, "Ausstehende Änderungen", "Die Regeln von " + current.index + " haben ausstehende Änderungen. Verwerfen?",
                "Verwerfen", true);
    }

    private void updateButtons() {
        boolean con = ctx().isConnected();
        syncBtn.setEnabled(con && current != null && currentClusters == null);
        dropBtn.setEnabled(con && (currentClusters != null || current != null));
        reloadBtn.setEnabled(con);
    }

    // ================================================================== Aktionen

    private void sync() {
        RuleIndex r = current;
        if (r == null) return;
        ctx().run("Sync " + r.index, () -> {
            dao().sync(r.index);
            return null;
        }, x -> reload(r.index, null));
    }

    private void drop() {
        if (currentClusters != null) {
            String[] p = currentClusters;
            if (!FDialogs.confirm(view, "Cluster-Ergebnis löschen", "Die Tabellen " + p[0] + " und " + p[1] + " werden gelöscht (DROP TABLE … PURGE).",
                    "Löschen", true)) return;
            ctx().run("Cluster-Ergebnis löschen", () -> {
                dao().dropTables(p[0], p[1]);
                return null;
            }, x -> {
                currentClusters = null;
                reload(current == null ? null : current.index, null);
            });
            return;
        }
        RuleIndex r = current;
        if (r == null) return;
        String model = settings.svmModel(r.table);
        String text = "Klassifikator " + r.index + " löschen?\n\nNur den Index: die Regeltabelle " + r.table + " bleibt erhalten.\n"
                + "Index und Tabelle: auch " + r.table + " wird gelöscht (PURGE).";
        if (r.isSvm()) text += "\n\nDas Mining-Modell des SVM-Klassifikators" + (model != null ? " (" + model + ")" : "")
                + " gehört zum Index – Oracle löscht es mit ihm. Ohne Index ist die Modelltabelle nur noch ein Archiv.";
        FDialog d = new FDialog(SwingUtilities.getWindowAncestor(view), "Klassifikator löschen");
        d.setLogo(FGlyph.WARNING);
        JTextArea a = new JTextArea(text);
        a.setEditable(false);
        a.setLineWrap(true);
        a.setWrapStyleWord(true);
        a.setOpaque(false);
        a.setForeground(FTheme.TEXT);
        a.setFont(FTheme.FONT);
        a.setColumns(44);
        a.setSize(new Dimension(480, 10));
        d.getBody().add(a);
        int[] choice = {0};
        d.addButton("Abbrechen", FButtonVariant.GHOST, e -> d.close(false));
        d.addButton("Nur Index", FButtonVariant.GHOST, e -> { choice[0] = 1; d.close(true); });
        d.addButton("Index und Tabelle", FButtonVariant.DANGER, e -> { choice[0] = 2; d.close(true); });
        if (!d.showDialog() || choice[0] == 0) return;
        boolean withTable = choice[0] == 2;
        ctx().run(r.index + " löschen", () -> {
            dao().dropClassifier(r, withTable, model);
            return null;
        }, x -> {
            if (withTable) settings.setSvmModel(r.table, null);
            settings.forget(r.index);
            current = null;
            reload(null, null);
        }, err -> {
            FDialogs.error(view, r.index + " löschen", err);
            current = null;
            reload(null, null);
        });
    }

    // ================================================================== Host

    @Override public RuleIndex current() { return current; }

    @Override public List<CtxClassifyDao.Source> sources() { return sources; }

    @Override public Map<Long, String> names() { return names; }

    @Override public ClassifySettings settings() { return settings; }

    @Override
    public CtxClassifyDao.Source defaultSource() {
        ClassifySettings.Eval e = current == null ? null : settings.eval(current.index);
        if (e != null) for (CtxClassifyDao.Source s : sources) if (s.index.equals(e.source)) return s;
        for (CtxClassifyDao.Source s : sources) if (s.labeled && s.directText() && s.key != null) return s;
        for (CtxClassifyDao.Source s : sources) if (s.directText() && s.key != null) return s;
        return sources.isEmpty() ? null : sources.get(0);
    }

    @Override
    public void scriptChanged(ClassifyTab tab) {
        if (tabs.getSelectedComponent() == tab) updateDdl();
    }

    private void updateDdl() {
        Component sel = tabs.getSelectedComponent();
        if (!(sel instanceof ClassifyTab)) {
            ddl.setText("");
            return;
        }
        ClassifyTab t = (ClassifyTab) sel;
        String s = t.script();
        if (!s.equals(ddl.getText())) {
            ddl.setText(s);
            ddl.setCaretPosition(0);
        }
        ddlHint.setText(t.hint());
    }

    @Override
    public void openDoc(CtxClassifyDao.Source s, String key, String query) {
        if (documentOpener == null || s == null || key == null) return;
        ctx().run("Dokument " + key + " suchen", () -> dao().rowidOf(s, key), rowid -> {
            if (rowid == null) FDialogs.info(view, "Dokument öffnen", "Kein Dokument mit " + s.key + " = " + key + " in " + s.table + ".");
            else documentOpener.open(s.index, rowid, query);
        });
    }

    @Override
    public void openQuery(String index, String query) {
        if (queryOpener != null) queryOpener.accept(index, query);
    }

    @Override
    public void showMatches(CtxClassifyDao.Source s, String key) {
        tabs.setSelectedComponent(matchesTab);
        matchesTab.showDocument(s, key);
    }

    @Override
    public void showEvaluation(boolean run) {
        tabs.setSelectedComponent(evalTab);
        if (run) evalTab.runWhenReady();
    }

    @Override
    public void namesChanged() {
        loadNames(() -> {
            rulesTab.namesChanged();
            updateDdl();
        });
    }

    @Override
    public void rulesChanged() {
        updateDdl();
    }

    // ================================================================== Darstellung der Liste

    private static final class Group {
        final String label;
        final int count;

        Group(String label, int count) {
            this.label = label;
            this.count = count;
        }
    }

    private final class NodeRenderer extends DefaultTreeCellRenderer {
        NodeRenderer() {
            setBackgroundNonSelectionColor(FTheme.PANEL);
            setBackgroundSelectionColor(FTheme.alpha(FTheme.TEAL, 120));
            setTextNonSelectionColor(FTheme.TEXT);
            setTextSelectionColor(Color.WHITE);
            setBorderSelectionColor(FTheme.TEAL);
            setFont(FTheme.FONT);
        }

        @Override
        public Component getTreeCellRendererComponent(JTree t, Object value, boolean sel, boolean exp, boolean leaf, int row, boolean focus) {
            super.getTreeCellRendererComponent(t, value, sel, exp, leaf, row, focus);
            Object u = ((DefaultMutableTreeNode) value).getUserObject();
            setToolTipText(null);
            setBorder(new EmptyBorder(3, 0, 3, 0));
            if (u instanceof Group) {
                Group g = (Group) u;
                setText("<html><b>" + g.label + "</b> <font color='#5C6B7A'>" + g.count + "</font></html>");
                setIcon(FGlyph.TREE.asSwingIcon(14));
            } else if (u instanceof RuleIndex) {
                RuleIndex r = (RuleIndex) u;
                String c = sel ? "#FFFFFF" : "#E6EEF5";
                StringBuilder sb = new StringBuilder("<html><font color='").append(c).append("'>").append(r.index).append("</font><br><font color='")
                        .append(r.isSvm() ? "#B294FF" : "#4FE0D8").append("'>").append(r.kind()).append("</font> <font color='#8A9AAA'>· ")
                        .append(r.docCount).append(" Zeilen · ").append(r.table).append("</font>");
                if (r.pending > 0) sb.append(" <font color='#F0A030'>· ").append(r.pending).append(" ausstehend</font>");
                if (r.errors > 0) sb.append(" <font color='#E04058'>· ").append(r.errors).append(" Fehler</font>");
                setText(sb.append("</html>").toString());
                setIcon(FGlyph.CLASSIFY.asSwingIcon(14));
                setToolTipText(r.index + " auf " + r.table + "." + r.ruleColumn + " (" + r.classifier + ", Status " + r.status + ")");
            } else if (u instanceof String[]) {
                String[] p = (String[]) u;
                setText("<html><font color='" + (sel ? "#FFFFFF" : "#E6EEF5") + "'>" + p[0] + "</font><br><font color='#8A9AAA'>" + p[1] + "</font></html>");
                setIcon(FGlyph.CHART.asSwingIcon(14));
                setToolTipText("Gespeichertes Clustering: Dokumente in " + p[0] + ", Cluster in " + p[1]);
            }
            return this;
        }
    }
}
