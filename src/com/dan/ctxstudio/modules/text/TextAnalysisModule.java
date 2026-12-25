package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.app.DocumentOpener;
import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.app.StudioModule;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.dal.CtxEntityDao;
import com.dan.ctxstudio.dal.CtxSentimentDao;
import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.icons.FIcon;
import com.dan.ctxstudio.model.*;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.tree.*;

/**
 * Textanalyse (Stufen F2a, F2b): Extraktions-Policies von CTX_ENTITY mit Regeln, Stopp-Entitäten, Wörterbuch und
 * Test-Werkbank. Regeln und Stopp-Entitäten bilden einen gemeinsamen Entwurf; „Speichern“ prüft ihn erst in einer
 * temporären Policy und führt ihn dann aus (Entfernen, ggf. COMPILE, Anlegen, COMPILE, Probelauf).
 * <p>
 * Sentiment (F2b): Oracles Standard-Klassifizierer und trainierte Klassifizierer (CTX_CLS.SA_TRAIN_MODEL) in einer
 * eigenen Gruppe des Baums; Reiter Test bewertet Dokumente mit festgelegter Sprache. Labels, Training und Auswertung
 * folgen mit F2b2.
 */
public class TextAnalysisModule implements StudioModule, EntityTab.Host {

    private final JPanel view = new JPanel(new BorderLayout());
    private final DefaultMutableTreeNode root = new DefaultMutableTreeNode();
    private final DefaultTreeModel treeModel = new DefaultTreeModel(root);
    private final JTree tree = new JTree(treeModel);
    private final JLabel listInfo = FLabel.dim("Nicht verbunden.");
    private final JLabel policyInfo = FLabel.dim(" ");
    private final JTabbedPane tabs = FTabbedPaneUI.create();
    private final FCodeEditor ddl = new FCodeEditor();
    private final JLabel ddlHint = FLabel.dim(" ");

    private final FButton saveBtn = new FButton("Speichern", FGlyph.SAVE, FButtonVariant.SUCCESS);
    private final FButton discardBtn = new FButton("Verwerfen", FGlyph.CLOSE, FButtonVariant.GHOST);
    private final FButton newBtn = new FButton("Neu", FGlyph.PLUS, FButtonVariant.GHOST);
    private final FButton copyBtn = new FButton("Kopieren", FGlyph.EXPORT, FButtonVariant.GHOST);
    private final FButton dropBtn = new FButton("Löschen", FGlyph.TRASH, FButtonVariant.DANGER);
    private final FButton compileBtn = new FButton("Kompilieren", FGlyph.REBUILD, FButtonVariant.GHOST);
    private final FButton reloadBtn = new FButton("", FGlyph.REFRESH, FButtonVariant.GHOST);

    private final EntityRulesTab rulesTab;
    private final StopEntitiesTab stopsTab;
    private final DictionaryTab dictTab;
    private final EntityTestTab testTab;

    // Sentiment (F2b)
    private final CardLayout centerLayout = new CardLayout();
    private final JPanel centerCards = new JPanel(centerLayout);
    private final JLabel saInfo = FLabel.dim(" ");
    private final JTabbedPane saTabs = FTabbedPaneUI.create();
    private final SentimentLabelsTab saLabels;
    private final SentimentTrainTab saTrain;
    private final SentimentEvalTab saEval;
    private final SentimentTestTab saTest;
    private SentimentSettings saSettings = new SentimentSettings(null);
    private final FButton saDropBtn = new FButton("Löschen", FGlyph.TRASH, FButtonVariant.DANGER);
    private List<SentimentClassifier> classifiers = new ArrayList<>();
    private Map<String, String> lexers = new HashMap<>();
    private SentimentClassifier currentSa;
    private boolean saMode;
    private DocumentOpener opener;

    private List<EntityPolicy> policies = new ArrayList<>();
    private List<CtxClassifyDao.Source> sources = new ArrayList<>();
    private EntityPolicy current;
    private final EntityDraft draft = new EntityDraft();
    private EntityDictionary dictionary = new EntityDictionary();
    private EntityDictionary loadedDictionary;
    private String schema;
    private boolean adjusting, loading, loaded;

    public TextAnalysisModule() {
        rulesTab = new EntityRulesTab(this);
        stopsTab = new StopEntitiesTab(this);
        dictTab = new DictionaryTab(this);
        testTab = new EntityTestTab(this);
        SentimentTab.Host saHost = new SentimentTab.Host() {
            @Override public SentimentClassifier classifier() { return currentSa; }
            @Override public List<SentimentClassifier> classifiers() { return classifiers; }
            @Override public List<CtxClassifyDao.Source> sources() { return sources; }
            @Override public Map<String, String> lexers() { return lexers; }
            @Override public DocumentOpener opener() { return opener; }
            @Override public SentimentSettings settings() { return saSettings; }
            @Override public void scriptChanged() { if (saMode) updateDdl(); }
            @Override public void reloadClassifiers(String select, Runnable after) {
                if (select != null) currentSa = new SentimentClassifier(select);
                reload(null, after);
            }
            @Override public void showTab(SentimentTab tab) { if (tab != null) saTabs.setSelectedComponent(tab); }
            @Override public SentimentTab tab(String title) {
                for (SentimentTab t : saTabs()) if (t.title().equals(title)) return t;
                return null;
            }
        };
        saLabels = new SentimentLabelsTab(saHost);
        saTrain = new SentimentTrainTab(saHost);
        saEval = new SentimentEvalTab(saHost);
        saTest = new SentimentTestTab(saHost);
        view.setOpaque(false);
        view.setBorder(new EmptyBorder(16, 18, 12, 18));
        view.add(header(), BorderLayout.NORTH);
        FSplitPane inner = new FSplitPane(JSplitPane.HORIZONTAL_SPLIT, centerCard(), ddlCard());
        inner.setResizeWeight(1.0);
        FSplitPane outer = new FSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCard(), inner);
        outer.setResizeWeight(0.0);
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
        JPanel c = new JPanel(new BorderLayout());
        c.setOpaque(false);
        c.setBorder(new EmptyBorder(12, 0, 0, 0));
        c.add(outer, BorderLayout.CENTER);
        view.add(c, BorderLayout.CENTER);
        updateButtons();
        updateDdl();
    }

    // ================================================================== StudioModule

    @Override public String getId() { return "textanalyse"; }
    @Override public String getTitle() { return "Textanalyse"; }
    @Override public FIcon getGlyph() { return FGlyph.TAG; }
    @Override public JComponent getView() { return view; }

    /** Doppelklick im Sentiment-Test öffnet das Dokument im Modul Dokumente. */
    public void setDocumentOpener(DocumentOpener o) { this.opener = o; }

    @Override
    public void sessionChanged(CtxSession s) {
        loaded = false;
        policies = new ArrayList<>();
        sources = new ArrayList<>();
        classifiers = new ArrayList<>();
        lexers = new HashMap<>();
        currentSa = null;
        saMode = false;
        centerLayout.show(centerCards, "entity");
        current = null;
        schema = s == null ? null : s.getUser();
        saSettings = new SentimentSettings(schema);
        draft.load(Collections.emptyList(), Collections.emptyList());
        dictionary = new EntityDictionary();
        loadedDictionary = null;
        rebuildTree();
        listInfo.setText(s == null ? "Nicht verbunden." : "Lade …");
        notifyPolicy();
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
        t.add(FLabel.hero("Textanalyse"), BorderLayout.NORTH);
        t.add(FLabel.dim("CTX_ENTITY und Sentiment — Extraktions-Policies mit Regeln, Stopp-Entitäten, Wörterbuch und Test; "
                + "Sentiment-Klassifizierer"), BorderLayout.CENTER);
        h.add(t, BorderLayout.WEST);
        FToolbar tb = new FToolbar();
        saveBtn.setToolTipText("Entwurf (Regeln und Stopp-Entitäten) prüfen und ausführen – mit COMPILE und Probelauf");
        discardBtn.setToolTipText("Ausstehende Änderungen an Regeln und Stopp-Entitäten verwerfen");
        newBtn.setToolTipText("Neue Extraktions-Policy");
        copyBtn.setToolTipText("Gewählte Policy mit Einstellungen, Regeln und Stopp-Entitäten unter neuem Namen anlegen");
        dropBtn.setToolTipText("Gewählte Policy löschen");
        compileBtn.setToolTipText("CTX_ENTITY.COMPILE und Probelauf");
        reloadBtn.setToolTipText("Neu laden");
        saDropBtn.setToolTipText("Gewählten trainierten Sentiment-Klassifizierer löschen (SA_DROP_MODEL, Reste im Papierkorb mit)");
        saDropBtn.addActionListener(e -> dropClassifier());
        saDropBtn.setVisible(false);
        saveBtn.addActionListener(e -> save());
        discardBtn.addActionListener(e -> discard());
        newBtn.addActionListener(e -> newPolicy(null));
        copyBtn.addActionListener(e -> newPolicy(current));
        dropBtn.addActionListener(e -> dropPolicy());
        compileBtn.addActionListener(e -> compile());
        reloadBtn.addActionListener(e -> { if (confirmDiscard()) reload(current == null ? null : current.name, null); });
        tb.add(saveBtn);
        tb.add(discardBtn);
        tb.separator();
        tb.add(newBtn);
        tb.add(copyBtn);
        tb.add(dropBtn);
        tb.add(compileBtn);
        tb.add(saDropBtn);
        tb.separator();
        tb.add(reloadBtn);
        h.add(tb, BorderLayout.EAST);
        return h;
    }

    private JComponent listCard() {
        FGlassPanel card = new FGlassPanel("Policies & Sentiment", FGlyph.TAG);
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
            if (u instanceof EntityPolicy) {
                setSaMode(false);
                pick((EntityPolicy) u);
            } else if (u instanceof SentimentClassifier) {
                pickSa((SentimentClassifier) u);
            }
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
        tabs.addTab("Stopp-Entitäten", stopsTab);
        tabs.addTab("Wörterbuch", dictTab);
        tabs.addTab("Test", testTab);
        tabs.addChangeListener(e -> {
            Component sel = tabs.getSelectedComponent();
            if (sel instanceof EntityTab) ((EntityTab) sel).shown();
            updateDdl();
        });
        policyInfo.setBorder(new EmptyBorder(0, 4, 6, 0));
        JPanel entity = new JPanel(new BorderLayout());
        entity.setOpaque(false);
        entity.add(policyInfo, BorderLayout.NORTH);
        entity.add(tabs, BorderLayout.CENTER);

        for (SentimentTab t : saTabs()) saTabs.addTab(t.title(), t);
        saTabs.setSelectedComponent(saTest);
        saTabs.addChangeListener(e -> {
            Component sel = saTabs.getSelectedComponent();
            if (saMode && sel instanceof SentimentTab) ((SentimentTab) sel).shown();
            updateDdl();
        });
        saInfo.setBorder(new EmptyBorder(0, 4, 6, 0));
        JPanel senti = new JPanel(new BorderLayout());
        senti.setOpaque(false);
        senti.add(saInfo, BorderLayout.NORTH);
        senti.add(saTabs, BorderLayout.CENTER);

        centerCards.setOpaque(false);
        centerCards.add(entity, "entity");
        centerCards.add(senti, "sentiment");
        c.add(centerCards, BorderLayout.CENTER);
        c.setMinimumSize(new Dimension(420, 200));
        return c;
    }

    private List<SentimentTab> saTabs() {
        return Arrays.asList(saLabels, saTrain, saEval, saTest);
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
    public CtxEntityDao dao() { return new CtxEntityDao(ctx().getSession()); }

    @Override
    public void reload(String select, Runnable after) {
        if (!ctx().isConnected() || loading) return;
        loading = true;
        listInfo.setText("Lade …");
        String want = select != null ? select : current != null ? current.name : null;
        ctx().run("Extraktions-Policies und Sentiment-Klassifizierer laden", () -> {
            CtxEntityDao d = dao();
            List<EntityPolicy> ps = d.policies();
            EntityPolicy pick = null;
            for (EntityPolicy p : ps) if (p.name.equals(want)) pick = p;
            if (pick == null && want == null && !ps.isEmpty()) pick = ps.get(0);
            Object[] content = pick == null ? null : new Object[]{d.rules(pick.name), d.stops(pick.name)};
            List<SentimentClassifier> ks = new ArrayList<>();
            Map<String, String> lx = new HashMap<>();
            try {
                CtxSentimentDao sd = new CtxSentimentDao(ctx().getSession());
                ks = sd.classifiers();
                lx = sd.lexers();
            } catch (java.sql.SQLException e) {
                com.dan.ctxstudio.dal.SqlLog.warn("Sentiment-Klassifizierer nicht lesbar: " + e.getMessage());
            }
            return new Object[]{ps, new CtxClassifyDao(ctx().getSession()).sources(), pick, content, ks, lx};
        }, r -> {
            loading = false;
            loaded = true;
            @SuppressWarnings("unchecked") List<EntityPolicy> ps = (List<EntityPolicy>) r[0];
            @SuppressWarnings("unchecked") List<CtxClassifyDao.Source> src = (List<CtxClassifyDao.Source>) r[1];
            policies = ps;
            sources = src;
            current = (EntityPolicy) r[2];
            @SuppressWarnings("unchecked") List<SentimentClassifier> ks = (List<SentimentClassifier>) r[4];
            @SuppressWarnings("unchecked") Map<String, String> lx = (Map<String, String>) r[5];
            classifiers = ks;
            lexers = lx;
            currentSa = findClassifier(currentSa);
            applyContent((Object[]) r[3]);
            rebuildTree();
            updateListInfo();
            for (EntityTab t : allTabs()) t.sourcesChanged();
            for (SentimentTab t : saTabs()) t.sourcesChanged();
            notifyPolicy();
            if (saMode) saChanged();
            if (after != null) after.run();
        }, err -> {
            loading = false;
            listInfo.setText("Laden fehlgeschlagen – siehe Protokoll.");
            FDialogs.error(view, "Extraktions-Policies laden", err);
        });
    }

    @SuppressWarnings("unchecked")
    private void applyContent(Object[] content) {
        if (content == null) {
            draft.load(Collections.emptyList(), Collections.emptyList());
        } else {
            draft.load((List<EntityRule>) content[0], (List<StopEntity>) content[1]);
        }
        loadedDictionary = null;
        dictionary = new EntityDictionary();
        if (current != null) {
            try {
                loadedDictionary = EntityDictionary.load(EntityDictionary.file(schema, current.name));
            } catch (Exception e) {
                com.dan.ctxstudio.dal.SqlLog.warn("Studio-Kopie des Wörterbuchs nicht lesbar: " + e.getMessage());
            }
            if (loadedDictionary != null) dictionary = loadedDictionary.copy();
        }
    }

    private List<EntityTab> allTabs() {
        return Arrays.asList(rulesTab, stopsTab, dictTab, testTab);
    }

    private void notifyPolicy() {
        for (EntityTab t : allTabs()) t.policyChanged();
        updatePolicyInfo();
        updateButtons();
        updateDdl();
    }

    private void updateListInfo() {
        int rules = 0;
        for (EntityPolicy p : policies) rules += p.rules;
        listInfo.setText(ctx().isConnected() ? "<html>" + policies.size() + " Extraktions-Policies · " + rules + " eigene Regeln<br>"
                + classifiers.size() + (classifiers.size() == 1 ? " trainierter" : " trainierte") + " Sentiment-Klassifizierer</html>"
                : "Nicht verbunden.");
    }

    private void updatePolicyInfo() {
        if (current == null) {
            policyInfo.setText(ctx().isConnected() ? "Keine Policy gewählt – „Neu“ legt eine an." : " ");
            return;
        }
        EntityPolicy p = current;
        StringBuilder b = new StringBuilder("<html><b>").append(p.name).append("</b> <font color='#8A9AAA'>· Lexer ").append(p.lexerObject);
        String lang = p.lexer.get("LANGUAGE");
        if (lang != null) b.append(" (").append(lang).append(')');
        if (!p.defaultLexer()) b.append(", eigene Einstellungen");
        b.append(" · Oracle-Regeln ").append(p.includeRules ? "an" : "aus").append(" · Oracle-Wörterbuch ").append(p.includeDictionary ? "an" : "aus");
        b.append("</font>");
        if (p.pending > 0) b.append(" <font color='#F0A030'>· ").append(p.pending).append(" nicht kompiliert</font>");
        policyInfo.setText(b.append("</html>").toString());
    }

    // ================================================================== Liste

    private void rebuildTree() {
        adjusting = true;
        root.removeAllChildren();
        DefaultMutableTreeNode g = new DefaultMutableTreeNode("Extraktions-Policies");
        DefaultMutableTreeNode sel = null;
        for (EntityPolicy p : policies) {
            DefaultMutableTreeNode n = new DefaultMutableTreeNode(p);
            g.add(n);
            if (current != null && p.name.equals(current.name)) sel = n;
        }
        root.add(g);
        DefaultMutableTreeNode sg = new DefaultMutableTreeNode("Sentiment");
        if (ctx().isConnected()) {
            List<SentimentClassifier> all = new ArrayList<>();
            all.add(SentimentClassifier.STANDARD);
            all.addAll(classifiers);
            for (SentimentClassifier k : all) {
                DefaultMutableTreeNode n = new DefaultMutableTreeNode(k);
                sg.add(n);
                if (saMode && currentSa != null && same(k, currentSa)) sel = n;
            }
            root.add(sg);
        }
        if (saMode) {
            boolean found = false;
            for (int i = 0; i < sg.getChildCount(); i++) if (sg.getChildAt(i) == sel) found = true;
            if (!found) sel = null;
        }
        treeModel.reload();
        for (int i = tree.getRowCount() - 1; i >= 0; i--) tree.expandRow(i);
        if (sel != null) {
            TreePath tp = new TreePath(sel.getPath());
            tree.setSelectionPath(tp);
            // nur senkrecht scrollen – lange Zeilen (Klassifizierer) würden den Baum sonst nach rechts schieben
            Rectangle r = tree.getPathBounds(tp);
            if (r != null) tree.scrollRectToVisible(new Rectangle(0, r.y, 1, r.height));
        }
        adjusting = false;
    }

    private static boolean same(SentimentClassifier a, SentimentClassifier b) {
        return a == b || (a != null && b != null && a.name != null && a.name.equals(b.name));
    }

    /** Klassifizierer nach dem Neuladen wiederfinden (trainierte sind dann neue Objekte); verschwundene → Standard. */
    private SentimentClassifier findClassifier(SentimentClassifier k) {
        if (k == null) return null;
        if (k.standard()) return SentimentClassifier.STANDARD;
        for (SentimentClassifier x : classifiers) if (same(x, k)) return x;
        return SentimentClassifier.STANDARD;
    }

    private void pickSa(SentimentClassifier k) {
        currentSa = k;
        setSaMode(true);
        saChanged();
    }

    private void setSaMode(boolean on) {
        if (saMode == on) return;
        saMode = on;
        centerLayout.show(centerCards, on ? "sentiment" : "entity");
        updateButtons();
        updateDdl();
    }

    private void saChanged() {
        updateSaInfo();
        for (SentimentTab t : saTabs()) t.classifierChanged();
        Component sel = saTabs.getSelectedComponent();
        if (saMode && sel instanceof SentimentTab) ((SentimentTab) sel).shown();
        updateButtons();
        updateDdl();
    }

    private void updateSaInfo() {
        SentimentClassifier k = currentSa;
        if (k == null) {
            saInfo.setText(" ");
            return;
        }
        if (k.standard()) {
            saInfo.setText("<html><b>Standard-Klassifizierer</b> <font color='#8A9AAA'>· CTXSYS.DEFAULT_SENT_CLASSIFIER · braucht einen Index "
                    + "mit AUTO_LEXER · Sprache je Dokument erkannt und festgelegt</font></html>");
            return;
        }
        StringBuilder b = new StringBuilder("<html><b>").append(EntityTab.esc(k.name)).append("</b> <font color='#8A9AAA'>· trainiert");
        if (k.created != null) b.append(' ').append(k.created);
        b.append(" · Index ").append(EntityTab.esc(k.rsIndex));
        if (k.lexer != null) b.append(" (").append(EntityTab.esc(k.lexer)).append(')');
        b.append(" · Modell ").append(k.model == null ? "<font color='#F0A030'>nicht gefunden</font>" : EntityTab.esc(k.model));
        saInfo.setText(b.append("</font></html>").toString());
    }

    private void dropClassifier() {
        SentimentClassifier k = currentSa;
        if (k == null || k.standard()) return;
        if (!FDialogs.confirm(view, "Sentiment-Klassifizierer löschen", "Der Sentiment-Klassifizierer " + k.name + " wird gelöscht "
                + "(CTX_CLS.SA_DROP_MODEL): Tabelle " + k.name + ", interner Index " + k.rsIndex + " und Modell "
                + (k.model == null ? "DRM$…" : k.model) + ". SA_DROP_MODEL löscht ohne PURGE – die Reste im Papierkorb entfernt das "
                + "Studio gleich mit.", "Löschen", true)) return;
        ctx().run("Sentiment-Klassifizierer " + k.name + " löschen", () -> new CtxSentimentDao(ctx().getSession()).drop(k), n -> {
            saSettings.removeTrained(k.name);
            currentSa = SentimentClassifier.STANDARD;
            reload(null, () -> ctx().status("Gelöscht: " + k.name + (n > 0 ? " – " + n + " Reste aus dem Papierkorb entfernt" : "")));
        });
    }

    private void pick(EntityPolicy p) {
        if (current != null && current.name.equals(p.name)) return;
        if (!confirmDiscard()) {
            rebuildTree();
            return;
        }
        current = p;
        ctx().run("Policy " + p.name + " laden", () -> new Object[]{dao().rules(p.name), dao().stops(p.name)}, r -> {
            if (current != p) return;
            applyContent(r);
            notifyPolicy();
        });
    }

    private boolean confirmDiscard() {
        if (!draft.dirty() && !dictionaryDirty()) return true;
        return FDialogs.confirm(view, "Ausstehende Änderungen", "Die Policy " + current.name + " hat ausstehende Änderungen"
                + (dictionaryDirty() ? " (auch ein noch nicht geladenes Wörterbuch)" : "") + ". Verwerfen?", "Verwerfen", true);
    }

    private boolean dictionaryDirty() {
        return current != null && (loadedDictionary == null ? !dictionary.entries.isEmpty() : !loadedDictionary.sameEntries(dictionary));
    }

    private void updateButtons() {
        boolean con = ctx().isConnected(), pol = con && current != null;
        boolean dirty = draft.dirty();
        saveBtn.setEnabled(pol && dirty);
        discardBtn.setEnabled(pol && dirty);
        newBtn.setEnabled(con);
        copyBtn.setEnabled(pol);
        dropBtn.setEnabled(pol);
        compileBtn.setEnabled(pol && !dirty);
        reloadBtn.setEnabled(con);
        saveBtn.setText(dirty ? "Speichern (" + draft.pending() + ")" : "Speichern");
        for (JComponent b : new JComponent[]{saveBtn, discardBtn, newBtn, copyBtn, dropBtn, compileBtn}) b.setVisible(!saMode);
        saDropBtn.setVisible(saMode);
        saDropBtn.setEnabled(con && saMode && currentSa != null && !currentSa.standard());
    }

    // ================================================================== Aktionen

    private void save() {
        if (current == null || !draft.dirty()) return;
        List<String> p = draft.problems();
        if (!p.isEmpty()) {
            FDialogs.error(view, "Speichern", String.join("\n", p.subList(0, Math.min(12, p.size()))));
            return;
        }
        String pol = current.name;
        saveBtn.setEnabled(false);
        ctx().run("Entwurf von " + pol + " speichern", () -> {
            dao().apply(pol, draft, s -> SwingUtilities.invokeLater(() -> ctx().status(s)));
            return null;
        }, x -> reload(pol, () -> ctx().status("Gespeichert und kompiliert: " + pol)), err -> {
            Integer bad = err instanceof CtxEntityDao.RuleCheck ? ((CtxEntityDao.RuleCheck) err).ruleId : CtxEntityDao.brokenRule(err.getMessage());
            boolean applied = err.getMessage() != null && err.getMessage().startsWith("Gespeichert");
            if (applied) {
                reload(pol, () -> {
                    rulesTab.markBroken(bad, err.getMessage());
                    tabs.setSelectedComponent(rulesTab);
                });
            } else {
                updateButtons();
                if (bad != null) {
                    rulesTab.markBroken(bad, err.getMessage());
                    tabs.setSelectedComponent(rulesTab);
                }
            }
            FDialogs.error(view, "Speichern", (bad != null ? "Regel " + bad + " lässt sich nicht laden. " : "")
                    + (applied ? "" : "Die Policy wurde nicht verändert.\n\n") + err.getMessage());
        });
    }

    private void discard() {
        draft.discard();
        for (EntityTab t : allTabs()) t.draftReset();
        draftChanged();
    }

    private void compile() {
        if (current == null) return;
        String pol = current.name;
        Set<String> langs = new HashSet<>();
        for (EntityRule r : draft.finalRules()) langs.add(r.lang());
        ctx().run("COMPILE " + pol, () -> {
            CtxEntityDao d = dao();
            d.compile(pol);
            return d.probe(pol, langs);
        }, err -> reload(pol, () -> {
            if (err != null) {
                Integer bad = CtxEntityDao.brokenRule(err);
                rulesTab.markBroken(bad, err);
                tabs.setSelectedComponent(rulesTab);
                FDialogs.error(view, "Kompilieren", "Kompiliert, aber die Policy lädt nicht" + (bad != null ? " – Regel " + bad + " ist fehlerhaft" : "")
                        + ".\n\n" + err);
            } else {
                ctx().status("Kompiliert: " + pol + " – Probelauf in Ordnung");
            }
        }));
    }

    private void newPolicy(EntityPolicy template) {
        if (!confirmDiscard()) return;
        ctx().run("AUTO_LEXER-Preferences laden", () -> dao().autoLexers(), lexers -> showNewDialog(template, lexers));
    }

    private void showNewDialog(EntityPolicy template, List<String> lexers) {
        FDialog d = new FDialog(SwingUtilities.getWindowAncestor(view), template == null ? "Neue Extraktions-Policy" : "Policy " + template.name + " kopieren");
        d.setLogo(FGlyph.TAG);
        FTextField name = new FTextField(template == null ? "" : template.name + "_KOPIE", 24);
        FComboBox<String> lexer = new FComboBox<>();
        lexer.addItem("(Standard: AUTO_LEXER, english)");
        for (String l : lexers) lexer.addItem(l);
        FCheckBox rules = new FCheckBox("Oracles eingebaute Regeln (nur englisch)");
        FCheckBox dict = new FCheckBox("Oracles eingebautes Wörterbuch (nur englisch)");
        JTextArea script = new JTextArea(6, 40);
        script.setEditable(false);
        script.setFont(FTheme.mono(11f));
        script.setForeground(FTheme.TEXT_DIM);
        script.setBackground(FTheme.PANEL);
        Forms f = new Forms();
        if (template == null) {
            f.caption("CTX_ENTITY.CREATE_EXTRACT_POLICY");
            f.add("Name", name);
            f.add("Lexer", lexer);
            f.full(rules);
            f.full(dict);
            Runnable upd = () -> script.setText(CtxEntityDao.createScript(name.getText().trim().toUpperCase(Locale.ROOT),
                    lexer.getSelectedIndex() <= 0 ? null : (String) lexer.getSelectedItem(), rules.isSelected(), dict.isSelected()));
            name.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { upd.run(); }
                @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { upd.run(); }
                @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { }
            });
            lexer.addActionListener(e -> upd.run());
            rules.addActionListener(e -> upd.run());
            dict.addActionListener(e -> upd.run());
            upd.run();
            f.full(new FScrollPane(script));
        } else {
            f.caption("Policy kopieren");
            f.add("Name", name);
            f.full(FLabel.dim("<html><div style='width:360px'>Übernimmt Lexer-Einstellungen, eingebaute Regeln/Wörterbuch, " + template.rules
                    + " Regeln und " + template.stops + " Stopp-Entitäten von " + template.name + ". Das Wörterbuch lässt Oracle nicht auslesen – "
                    + "die Studio-Kopie wird mitgenommen und lässt sich danach im Reiter Wörterbuch laden.</div></html>"));
        }
        d.getBody().add(f.panel());
        d.addOkCancel(template == null ? "Anlegen" : "Kopieren");
        if (!d.showDialog()) return;
        String n = name.getText().trim().toUpperCase(Locale.ROOT);
        if (!CtxEntityDao.validName(n)) {
            FDialogs.error(view, d.getTitle(), "Ungültiger Name: " + n);
            return;
        }
        for (EntityPolicy p : policies) {
            if (p.name.equals(n)) {
                FDialogs.error(view, d.getTitle(), "Die Policy " + n + " gibt es schon.");
                return;
            }
        }
        String lx = lexer.getSelectedIndex() <= 0 ? null : (String) lexer.getSelectedItem();
        boolean r = rules.isSelected(), di = dict.isSelected();
        EntityDictionary copyDict = template != null && loadedDictionary != null && template == current ? loadedDictionary.copy() : null;
        ctx().run(template == null ? "Policy " + n + " anlegen" : "Policy " + template.name + " kopieren", () -> {
            if (template == null) dao().createPolicy(n, lx, r, di);
            else dao().copyPolicy(template, n, s -> SwingUtilities.invokeLater(() -> ctx().status(s)));
            return null;
        }, x -> {
            current = null;
            reload(n, () -> {
                if (copyDict != null && !copyDict.entries.isEmpty()) {
                    dictionary = copyDict.copy();
                    dictTab.policyChanged();
                    tabs.setSelectedComponent(dictTab);
                }
            });
        });
    }

    private void dropPolicy() {
        if (current == null) return;
        String pol = current.name;
        if (!FDialogs.confirm(view, "Policy löschen", "Die Extraktions-Policy " + pol + " mit " + current.rules + " Regeln und " + current.stops
                + " Stopp-Entitäten wird gelöscht (DROP_EXTRACT_POLICY). Die Studio-Kopie des Wörterbuchs bleibt unter "
                + EntityDictionary.file(schema, pol).getPath() + " liegen.", "Löschen", true)) return;
        ctx().run("Policy " + pol + " löschen", () -> {
            dao().dropPolicy(pol);
            return null;
        }, x -> {
            current = null;
            draft.load(Collections.emptyList(), Collections.emptyList());
            reload(null, null);
        });
    }

    // ================================================================== Host

    @Override public EntityPolicy current() { return current; }
    @Override public EntityDraft draft() { return draft; }
    @Override public EntityDictionary dictionary() { return dictionary; }
    @Override public EntityDictionary loadedDictionary() { return loadedDictionary; }
    @Override public List<CtxClassifyDao.Source> sources() { return sources; }
    @Override public String schema() { return schema; }

    @Override
    public void dictionaryLoaded(EntityDictionary d) {
        loadedDictionary = d.copy();
        dictionary = d.copy();
        updateDdl();
    }

    @Override
    public void draftChanged() {
        updateButtons();
        updateDdl();
    }

    @Override
    public void scriptChanged(EntityTab tab) {
        if (tabs.getSelectedComponent() == tab) updateDdl();
    }

    @Override
    public Set<String> knownTypes() {
        Set<String> s = new TreeSet<>();
        for (EntityDraft.Item<EntityRule> i : draft.rules) if (i.cur.type != null && !i.cur.type.trim().isEmpty()) s.add(i.cur.type.trim().toLowerCase(Locale.ROOT));
        for (EntityDraft.Item<StopEntity> i : draft.stops) if (i.cur.type != null) s.add(i.cur.type.toLowerCase(Locale.ROOT));
        s.addAll(dictionary.types());
        s.addAll(Arrays.asList(EntityTab.SUPPLIED_TYPES));
        return s;
    }

    private void updateDdl() {
        String s, h;
        if (saMode) {
            Component sel = saTabs.getSelectedComponent();
            SentimentTab t = sel instanceof SentimentTab ? (SentimentTab) sel : saTest;
            s = t.script();
            h = t.scriptHint();
        } else {
            Component sel = tabs.getSelectedComponent();
            if (!(sel instanceof EntityTab)) return;
            EntityTab t = (EntityTab) sel;
            s = current == null && ctx().isConnected()
                    ? "-- Neue Extraktions-Policy („Neu“):\n" + CtxEntityDao.createScript("MEINE_POLICY", null, false, false) : t.script();
            h = t.hint();
        }
        if (!s.equals(ddl.getText())) {
            ddl.setText(s);
            ddl.setCaretPosition(0);
        }
        ddlHint.setText(h);
    }

    /** Skript eines Entwurfs mit den Prüfschritten als Kommentar. */
    static String draftScript(String policy, EntityDraft d) {
        List<EntityDraft.Call> calls = d.calls(policy);
        if (calls.isEmpty()) {
            return "-- " + policy + ": keine ausstehenden Änderungen.\n\n-- Regeln und Stopp-Entitäten stehen in\n"
                    + "SELECT erl_rule_id, erl_type, erl_language, erl_status, erl_rule\n  FROM ctx_user_extract_rules\n WHERE erl_policy_name = "
                    + com.dan.ctxstudio.dal.Jdbc.lit(policy) + ";\n\nSELECT ese_name, ese_type, ese_status\n  FROM ctx_user_extract_stop_entities\n"
                    + " WHERE ese_policy_name = " + com.dan.ctxstudio.dal.Jdbc.lit(policy) + ";\n";
        }
        return "-- Vorher: alle Regeln des Entwurfs in " + CtxEntityDao.TEMP_POLICY + " anlegen, kompilieren und einmal laden –\n"
                + "-- ein falscher Ausdruck würde sonst die Policy lahmlegen (DRG-13735). Danach:\n\n" + EntityDraft.script(calls)
                + "\n-- Zum Schluss ein Probelauf mit CTX_ENTITY.EXTRACT.\n";
    }

    // ================================================================== Darstellung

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
            if (u instanceof EntityPolicy) {
                EntityPolicy p = (EntityPolicy) u;
                StringBuilder b = new StringBuilder("<html><font color='").append(sel ? "#FFFFFF" : "#E6EEF5").append("'>").append(p.name)
                        .append("</font><br><font color='#8A9AAA'>").append(p.summary()).append("</font>");
                if (p.pending > 0) b.append(" <font color='#F0A030'>· ").append(p.pending).append(" nicht kompiliert</font>");
                if (current != null && p.name.equals(current.name) && draft.dirty()) b.append(" <font color='#F0A030'>· Entwurf</font>");
                setText(b.append("</html>").toString());
                setIcon(FGlyph.TAG.asSwingIcon(14));
            } else if (u instanceof SentimentClassifier) {
                SentimentClassifier k = (SentimentClassifier) u;
                setText("<html><font color='" + (sel ? "#FFFFFF" : "#E6EEF5") + "'>" + EntityTab.esc(k.label())
                        + "</font><br><font color='#8A9AAA'>" + EntityTab.esc(k.summary()) + "</font></html>");
                setIcon((k.standard() ? FGlyph.GEAR : FGlyph.CHART).asSwingIcon(14));
                setToolTipText(k.standard() ? "CTXSYS.DEFAULT_SENT_CLASSIFIER – braucht einen Index mit AUTO_LEXER"
                        : "Trainiert mit CTX_CLS.SA_TRAIN_MODEL – Tabelle, Index " + k.rsIndex + ", Modell " + (k.model == null ? "?" : k.model));
            } else if (u instanceof String) {
                int n = ((DefaultMutableTreeNode) value).getChildCount();
                setText("<html><b>" + u + "</b> <font color='#8595A4'>" + n + "</font></html>");
                setIcon(FGlyph.TREE.asSwingIcon(14));
            }
            return this;
        }
    }
}
