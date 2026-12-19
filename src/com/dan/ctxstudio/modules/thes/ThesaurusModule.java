package com.dan.ctxstudio.modules.thes;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.app.StudioModule;
import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.dal.CtxThesDao;
import com.dan.ctxstudio.dal.SqlLog;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.icons.FIcon;
import com.dan.ctxstudio.model.ThesDraft;
import com.dan.ctxstudio.model.ThesModel;
import com.dan.ctxstudio.model.ThesOp;
import com.dan.ctxstudio.model.ThesScript;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.*;

/**
 * Thesaurus-Editor (Stufe E1) über CTX_THES: Thesauri anlegen, umbenennen, leeren, löschen; Begriffe als
 * Hierarchie oder A–Z; Begriffskarte mit Beziehungen, Übersetzungen und Scope Note als Entwurf mit Live-DDL;
 * Expansion mit Oracles eigenen CTX_THES-Funktionen und Trefferzahl gegen einen Index.
 */
public class ThesaurusModule implements StudioModule {

    private static final String[] DEFAULT_LANGUAGES = {"ENGLISH", "GERMAN", "FRENCH", "SPANISH", "ITALIAN", "DUTCH", "DANISH",
            "SWEDISH", "NORWEGIAN", "FINNISH", "PORTUGUESE", "POLISH"};

    private final JPanel view = new JPanel(new BorderLayout());

    // links
    private final FComboBox<CtxThesDao.Info> thesCombo = new FComboBox<>();
    private final FTextField filter = new FTextField("", 14);
    private final FRadioButton treeMode = new FRadioButton("Hierarchie");
    private final FRadioButton alphaMode = new FRadioButton("A–Z");
    private final FButton newTermBtn = new FButton("", FGlyph.PLUS, FButtonVariant.GHOST);
    private final FButton copyBtn = new FButton("Kopie", FGlyph.SCRIPT, FButtonVariant.GHOST);
    private final FButton importBtn = new FButton("Import", FGlyph.DOCUMENT, FButtonVariant.GHOST);
    private final FButton exportBtn = new FButton("Export", FGlyph.EXPORT, FButtonVariant.GHOST);
    private final DefaultMutableTreeNode root = new DefaultMutableTreeNode();
    private final DefaultTreeModel treeModel = new DefaultTreeModel(root);
    private final JTree tree = new JTree(treeModel);
    private final JLabel listInfo = FLabel.dim("Nicht verbunden.");
    private final JLabel defaultNote = FLabel.dim(" ");

    // Mitte und rechts
    private final JTabbedPane tabs = FTabbedPaneUI.create();
    private final TermCard card;
    private final ExpansionTab expansion;
    private final NetworkTab network;
    private final FCodeEditor ddl = new FCodeEditor();
    private final JLabel ddlHint = FLabel.dim(" ");

    // Kopfzeile
    private final FButton newBtn = new FButton("Neu", FGlyph.PLUS, FButtonVariant.PRIMARY);
    private final FButton renameBtn = new FButton("Umbenennen", FGlyph.SCRIPT, FButtonVariant.GHOST);
    private final FButton truncateBtn = new FButton("Leeren", FGlyph.CLOSE, FButtonVariant.GHOST);
    private final FButton dropBtn = new FButton("Löschen", FGlyph.TRASH, FButtonVariant.DANGER);
    private final FButton saveBtn = new FButton("Speichern", FGlyph.SAVE, FButtonVariant.SUCCESS);
    private final FButton discardBtn = new FButton("Verwerfen", FGlyph.CLOSE, FButtonVariant.GHOST);
    private final FButton reloadBtn = new FButton("", FGlyph.REFRESH, FButtonVariant.GHOST);

    // Zustand
    private List<CtxThesDao.Info> thesauri = new ArrayList<>();
    private final Map<String, Boolean> createdCase = new HashMap<>();
    private ThesDraft draft;
    private String selected;
    private boolean adjusting;
    private boolean loading;
    private boolean listLoaded;
    private BiConsumer<String, String> queryOpener;

    public ThesaurusModule() {
        card = new TermCard(new TermCard.Host() {
            @Override public ThesDraft draft() { return draft; }
            @Override public void navigate(String key) { selectTerm(key, true); }
            @Override public void changed() { draftChanged(); }
            @Override public void renameTerm(String key) { renameTermNow(key); }
            @Override public List<String> languages() { return languageList(); }
        });
        expansion = new ExpansionTab(new ExpansionTab.Host() {
            @Override public String thesaurus() { return draft == null ? null : draft.original().name; }
            @Override public int pending() { return draft == null ? 0 : draft.size(); }
            @Override public void openQuery(String index, String q) {
                if (queryOpener != null) queryOpener.accept(index, q);
            }
        });
        network = new NetworkTab(new TermNetwork.Host() {
            @Override public void navigate(String key) { selectTerm(key, true); }
            @Override public void connect(String from, String to) {
                if (draft == null) return;
                selectTerm(from, true);
                card.addRelation(to);
            }
        });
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
        refreshAll();
    }

    /**
     * Beide Teiler beim ersten Anzeigen nacheinander setzen: links die Begriffe (300 px), rechts die Live-DDL
     * (340 px). Einzeln per invokeLater gesetzt, rechnet der innere sonst mit einer veralteten Breite.
     */
    private void placeDividers(FSplitPane outer, FSplitPane inner) {
        final boolean[] done = {false};
        view.addHierarchyListener(e -> {
            if (done[0] || (e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) == 0 || !view.isShowing()) return;
            SwingUtilities.invokeLater(() -> {
                if (done[0] || outer.getWidth() <= 0) return;
                done[0] = true;
                outer.setDividerLocation(300);
                outer.validate();
                inner.setDividerLocation(Math.max(380, inner.getWidth() - 340 - inner.getDividerSize()));
            });
        });
    }

    /** Übergabe eines Thesaurus-Operators ins Query-Labor: (Index, Abfrage). */
    public void setQueryOpener(BiConsumer<String, String> opener) {
        this.queryOpener = opener;
    }

    // ================================================================== Aufbau

    private JComponent header() {
        JPanel h = new JPanel(new BorderLayout());
        h.setOpaque(false);
        JPanel t = new JPanel(new BorderLayout(0, 2));
        t.setOpaque(false);
        t.add(FLabel.hero("Thesaurus"), BorderLayout.NORTH);
        t.add(FLabel.dim("CTX_THES — Begriffe, Hierarchien, Synonyme, RT, Übersetzungen, Expansion, Netz und Austausch"),
                BorderLayout.CENTER);
        h.add(t, BorderLayout.WEST);
        FToolbar tb = new FToolbar();
        newBtn.setToolTipText("Neuen Thesaurus anlegen (CREATE_THESAURUS)");
        renameBtn.setToolTipText("Thesaurus umbenennen (ALTER_THESAURUS … RENAME)");
        truncateBtn.setToolTipText("Alle Begriffe und Beziehungen entfernen, der Thesaurus bleibt (ALTER_THESAURUS … TRUNCATE)");
        dropBtn.setToolTipText("Thesaurus löschen (DROP_THESAURUS)");
        saveBtn.setToolTipText("Ausstehende Änderungen ausführen");
        discardBtn.setToolTipText("Ausstehende Änderungen verwerfen");
        reloadBtn.setToolTipText("Thesauri neu laden");
        newBtn.addActionListener(e -> createThesaurus());
        renameBtn.addActionListener(e -> renameThesaurus());
        truncateBtn.addActionListener(e -> truncateThesaurus());
        dropBtn.addActionListener(e -> dropThesaurus());
        saveBtn.addActionListener(e -> save());
        discardBtn.addActionListener(e -> discard());
        reloadBtn.addActionListener(e -> { if (confirmDiscard()) loadList(currentName(), selected); });
        tb.add(newBtn);
        tb.add(renameBtn);
        tb.add(truncateBtn);
        tb.add(dropBtn);
        tb.separator();
        tb.add(saveBtn);
        tb.add(discardBtn);
        tb.separator();
        tb.add(reloadBtn);
        h.add(tb, BorderLayout.EAST);
        return h;
    }

    private JComponent listCard() {
        FGlassPanel card = new FGlassPanel("Begriffe", FGlyph.THESAURUS);
        thesCombo.addActionListener(e -> thesaurusPicked());
        filter.setPlaceholder("Begriffe filtern");
        filter.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { rebuildTree(); }
            @Override public void removeUpdate(DocumentEvent e) { rebuildTree(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        ButtonGroup bg = new ButtonGroup();
        bg.add(treeMode);
        bg.add(alphaMode);
        treeMode.setSelected(true);
        treeMode.setOpaque(false);
        alphaMode.setOpaque(false);
        treeMode.setToolTipText("Oberbegriffe → Unterbegriffe (BT/NT); Begriffe ohne Hierarchie in eigener Gruppe");
        alphaMode.setToolTipText("Alle Begriffe alphabetisch");
        treeMode.addActionListener(e -> rebuildTree());
        alphaMode.addActionListener(e -> rebuildTree());
        newTermBtn.setToolTipText("Neuer Begriff (CREATE_PHRASE, mit „Speichern“)");
        newTermBtn.addActionListener(e -> newTerm());
        copyBtn.setToolTipText("Gespeicherten Stand als neuen Thesaurus kopieren");
        importBtn.setToolTipText("Datei im ctxload-Format als neuen Thesaurus anlegen oder einen vorhandenen ersetzen");
        exportBtn.setToolTipText("Gespeicherten Stand als Datei im ctxload-Format speichern (EXPORT_THESAURUS, UTF-8)");
        copyBtn.addActionListener(e -> copyThesaurus());
        importBtn.addActionListener(e -> importThesaurus());
        exportBtn.addActionListener(e -> exportThesaurus());
        JPanel exchange = new JPanel(new GridLayout(1, 3, 6, 0));
        exchange.setOpaque(false);
        exchange.add(copyBtn);
        exchange.add(importBtn);
        exchange.add(exportBtn);

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        JPanel modes = new JPanel();
        modes.setOpaque(false);
        modes.setLayout(new BoxLayout(modes, BoxLayout.X_AXIS));
        modes.add(treeMode);
        modes.add(Box.createHorizontalStrut(8));
        modes.add(alphaMode);
        JPanel filterRow = new JPanel(new BorderLayout(6, 0));
        filterRow.setOpaque(false);
        filterRow.add(filter, BorderLayout.CENTER);
        filterRow.add(newTermBtn, BorderLayout.EAST);
        for (JComponent c : new JComponent[]{thesCombo, exchange, filterRow, modes}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
            top.add(c);
            top.add(Box.createVerticalStrut(6));
        }
        card.add(top, BorderLayout.NORTH);

        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setBackground(FTheme.PANEL);
        tree.setRowHeight(24);
        tree.setCellRenderer(new TermRenderer());
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        tree.addTreeSelectionListener(e -> {
            if (adjusting) return;
            TreePath p = tree.getSelectionPath();
            if (p == null) return;
            Object u = ((DefaultMutableTreeNode) p.getLastPathComponent()).getUserObject();
            if (u instanceof TermNode) selectTerm(((TermNode) u).key, false);
        });
        card.add(new FScrollPane(tree), BorderLayout.CENTER);
        JPanel foot = new JPanel(new BorderLayout(0, 2));
        foot.setOpaque(false);
        foot.setBorder(new EmptyBorder(8, 2, 0, 0));
        foot.add(listInfo, BorderLayout.NORTH);
        foot.add(defaultNote, BorderLayout.SOUTH);
        card.add(foot, BorderLayout.SOUTH);
        return card;
    }

    private JComponent centerCard() {
        FGlassPanel c = new FGlassPanel();
        tabs.addTab("Begriffskarte", card);
        tabs.addTab("Expansion", expansion);
        tabs.addTab("Netz", network);
        tabs.addChangeListener(e -> expansion.refreshPending());
        c.add(tabs, BorderLayout.CENTER);
        c.setMinimumSize(new Dimension(360, 200));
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

    private CtxThesDao dao() { return new CtxThesDao(ctx().getSession()); }

    private String currentName() {
        return draft == null ? null : draft.original().name;
    }

    /** Lädt die Liste der Thesauri (und Indizes für die Expansion) und danach den gewünschten Thesaurus. */
    private void loadList(String selectName, String selectTerm) {
        if (!ctx().isConnected() || loading) return;
        loading = true;
        listInfo.setText("Lade …");
        ctx().run("Thesauri laden", () -> {
            CtxThesDao d = dao();
            return new Object[]{d.thesauri(), d.defaultExists(), d.contextIndexes()};
        }, r -> {
            loading = false;
            listLoaded = true;
            @SuppressWarnings("unchecked") List<CtxThesDao.Info> l = (List<CtxThesDao.Info>) r[0];
            @SuppressWarnings("unchecked") List<String> idx = (List<String>) r[2];
            thesauri = l;
            expansion.setIndexes(idx);
            defaultNote.setText(Boolean.TRUE.equals(r[1]) ? "Thesaurus DEFAULT vorhanden – Operatoren ohne Namen nutzen ihn."
                    : "<html>Kein Thesaurus DEFAULT: Operatoren ohne Namen, z. B. SYN(watt), finden dann nichts.</html>");
            adjusting = true;
            thesCombo.removeAllItems();
            CtxThesDao.Info pick = null;
            for (CtxThesDao.Info i : l) {
                thesCombo.addItem(i);
                if (i.name.equals(selectName)) pick = i;
            }
            if (pick == null && !l.isEmpty()) pick = l.get(0);
            thesCombo.setSelectedItem(pick);
            adjusting = false;
            if (pick == null) {
                draft = null;
                selected = null;
                refreshAll();
                listInfo.setText("Noch kein eigener Thesaurus – mit „Neu“ anlegen.");
            } else {
                loadThesaurus(pick.name, pick.name.equals(selectName) ? selectTerm : null);
            }
        }, err -> {
            loading = false;
            listInfo.setText("Laden fehlgeschlagen – siehe Protokoll.");
            FDialogs.error(view, "Thesauri laden", err);
        });
    }

    private void loadThesaurus(String name, String selectTerm) {
        listInfo.setText("Lade " + name + " …");
        ctx().run("Thesaurus " + name + " laden", () -> dao().load(name), m -> {
            if (m.caseSensitive == null && createdCase.containsKey(name)) m.caseSensitive = createdCase.get(name);
            // Filter gilt nur für den bisherigen Thesaurus
            if (!name.equals(currentName())) filter.setText("");
            draft = new ThesDraft(m);
            selected = selectTerm != null && m.has(selectTerm) ? selectTerm : null;
            if (selected == null) {
                List<String> roots = m.roots();
                selected = !roots.isEmpty() ? roots.get(0) : m.size() > 0 ? m.sortedKeys().get(0) : null;
            }
            expansion.reset();
            refreshAll();
        }, err -> {
            draft = null;
            selected = null;
            refreshAll();
            listInfo.setText("Laden fehlgeschlagen – siehe Protokoll.");
            FDialogs.error(view, "Thesaurus " + name + " laden", err);
        });
    }

    private void thesaurusPicked() {
        if (adjusting) return;
        CtxThesDao.Info i = (CtxThesDao.Info) thesCombo.getSelectedItem();
        if (i == null || i.name.equals(currentName())) return;
        if (!confirmDiscard()) {
            adjusting = true;
            for (CtxThesDao.Info x : thesauri) if (x.name.equals(currentName())) thesCombo.setSelectedItem(x);
            adjusting = false;
            return;
        }
        loadThesaurus(i.name, null);
    }

    private List<String> languageList() {
        Set<String> s = new LinkedHashSet<>(Arrays.asList(DEFAULT_LANGUAGES));
        if (draft != null) {
            for (String k : draft.current().sortedKeys()) s.addAll(draft.current().term(k).translations.keySet());
        }
        return new ArrayList<>(s);
    }

    // ================================================================== Anzeige

    private void refreshAll() {
        rebuildTree();
        card.show(selected);
        network.update(draft, selected);
        if (selected != null) expansion.setTerm(selected);
        expansion.setLanguages(languageList());
        expansion.refreshPending();
        updateDdl();
        updateInfo();
        updateButtons();
    }

    private void draftChanged() {
        if (selected != null && draft != null && !draft.current().has(selected)) selected = null;
        refreshAll();
    }

    private void updateInfo() {
        if (draft == null) {
            if (ctx().isConnected() && listLoaded && thesauri.isEmpty()) listInfo.setText("Noch kein eigener Thesaurus – mit „Neu“ anlegen.");
            else if (!ctx().isConnected()) listInfo.setText("Nicht verbunden.");
            return;
        }
        ThesModel m = draft.current();
        String cs = m.caseSensitive == null ? "unbekannt (leer)" : m.caseSensitive ? "wird unterschieden" : "egal (Großbuchstaben)";
        listInfo.setText("<html>" + m.size() + " Begriffe · " + m.hierCount() + " BT/NT · " + m.relatedCount() + " RT · " + m.ringCount()
                + " Synonymringe · " + m.translationCount() + " Übersetzungen<br>Groß-/Kleinschreibung: " + cs + "</html>");
    }

    private void updateDdl() {
        if (draft == null) {
            ddl.setText("-- Kein Thesaurus gewählt.\n");
            ddlHint.setText(" ");
            return;
        }
        if (draft.isDirty()) {
            ddl.setText(draft.script());
            ddlHint.setText(draft.size() + (draft.size() == 1 ? " ungespeicherte Änderung" : " ungespeicherte Änderungen") + " – „Speichern“ führt sie aus");
            return;
        }
        StringBuilder sb = new StringBuilder("-- Keine ausstehenden Änderungen.\n");
        ThesModel.Term t = selected == null ? null : draft.current().term(selected);
        if (t != null && !t.dumpLines.isEmpty()) {
            sb.append("-- ").append(t.key).append(" im ctxload-Format (aus EXPORT_THESAURUS):\n");
            for (String l : t.dumpLines) sb.append("--   ").append(l.replace("\t", "    ")).append('\n');
        }
        ddl.setText(sb.toString());
        ddlHint.setText("Änderungen erscheinen hier als CTX_THES-Aufrufe");
    }

    private void updateButtons() {
        boolean conn = ctx().isConnected();
        boolean has = draft != null;
        boolean dirty = has && draft.isDirty();
        newBtn.setEnabled(conn && !dirty);
        renameBtn.setEnabled(has && !dirty);
        truncateBtn.setEnabled(has && !dirty && draft.original().size() > 0);
        dropBtn.setEnabled(has && !dirty);
        saveBtn.setEnabled(dirty);
        discardBtn.setEnabled(dirty);
        reloadBtn.setEnabled(conn);
        newTermBtn.setEnabled(has);
        copyBtn.setEnabled(has && !dirty);
        exportBtn.setEnabled(has && !dirty);
        importBtn.setEnabled(conn && !dirty);
        thesCombo.setEnabled(conn && !thesauri.isEmpty());
    }

    // ================================================================== Baum

    /** Begriff im Baum. kind = Art der Hierarchie zum Elternknoten ("", G, P, I) oder null. */
    private static final class TermNode {
        final String key;
        final String kind;

        TermNode(String key, String kind) {
            this.key = key;
            this.kind = kind;
        }

        @Override public String toString() { return key; }
    }

    private static final class GroupNode {
        final String label;
        int count;

        GroupNode(String label) { this.label = label; }

        @Override public String toString() { return label; }
    }

    private void rebuildTree() {
        adjusting = true;
        try {
            root.removeAllChildren();
            int total = 0;
            if (draft != null) {
                ThesModel m = draft.current();
                String f = filter.getText().trim().toUpperCase(Locale.ROOT);
                if (alphaMode.isSelected()) {
                    for (String k : m.sortedKeys()) {
                        if (!f.isEmpty() && !k.toUpperCase(Locale.ROOT).contains(f)) continue;
                        root.add(new DefaultMutableTreeNode(new TermNode(k, null), false));
                        total++;
                    }
                } else {
                    Set<String> seen = new HashSet<>();
                    for (String r : m.roots()) {
                        DefaultMutableTreeNode n = build(m, r, null, f, new HashSet<>(), seen);
                        if (n != null) root.add(n);
                    }
                    GroupNode g = new GroupNode("Ohne Ober-/Unterbegriff");
                    DefaultMutableTreeNode gn = new DefaultMutableTreeNode(g);
                    List<String> rest = new ArrayList<>(m.outsideHierarchy());
                    for (String k : m.sortedKeys()) if (!seen.contains(k) && !rest.contains(k)) rest.add(k);
                    for (String k : rest) {
                        if (!f.isEmpty() && !k.toUpperCase(Locale.ROOT).contains(f)) continue;
                        gn.add(new DefaultMutableTreeNode(new TermNode(k, null), false));
                    }
                    g.count = gn.getChildCount();
                    if (g.count > 0) root.add(gn);
                    total = seen.size() + g.count;
                }
            }
            tree.setShowsRootHandles(!alphaMode.isSelected());
            treeModel.reload();
            if (total < 400 || !filter.getText().trim().isEmpty()) {
                for (int i = 0; i < tree.getRowCount(); i++) tree.expandRow(i);
            } else {
                for (int i = root.getChildCount() - 1; i >= 0; i--) tree.expandRow(i);
            }
            reselect();
        } finally {
            adjusting = false;
        }
    }

    private DefaultMutableTreeNode build(ThesModel m, String key, String kind, String f, Set<String> path, Set<String> seen) {
        seen.add(key);
        DefaultMutableTreeNode n = new DefaultMutableTreeNode(new TermNode(key, kind));
        if (path.add(key)) {
            for (ThesModel.Hier h : m.narrower(key)) {
                DefaultMutableTreeNode c = build(m, h.narrower, h.kind, f, path, seen);
                if (c != null) n.add(c);
            }
            path.remove(key);
        }
        if (f.isEmpty() || key.toUpperCase(Locale.ROOT).contains(f) || n.getChildCount() > 0) return n;
        return null;
    }

    private void reselect() {
        tree.clearSelection();
        if (selected == null) return;
        Enumeration<?> e = root.depthFirstEnumeration();
        DefaultMutableTreeNode hit = null;
        while (e.hasMoreElements()) {
            DefaultMutableTreeNode n = (DefaultMutableTreeNode) e.nextElement();
            if (n.getUserObject() instanceof TermNode && ((TermNode) n.getUserObject()).key.equals(selected)) {
                // flachster Treffer gewinnt (bei Mehrfach-Oberbegriffen steht der Begriff mehrfach im Baum)
                if (hit == null || n.getLevel() < hit.getLevel()) hit = n;
            }
        }
        if (hit == null) return;
        TreePath p = new TreePath(hit.getPath());
        tree.setSelectionPath(p);
        tree.scrollPathToVisible(p);
    }

    private void selectTerm(String key, boolean fromCard) {
        selected = key;
        card.show(key);
        network.update(draft, key);
        if (key != null) expansion.setTerm(key);
        updateDdl();
        if (fromCard) {
            boolean was = adjusting;
            adjusting = true;
            try { reselect(); } finally { adjusting = was; }
        }
    }

    private final class TermRenderer extends DefaultTreeCellRenderer {
        TermRenderer() {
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
            if (u instanceof GroupNode) {
                GroupNode g = (GroupNode) u;
                setText("<html><b>" + g.label + "</b> <font color='#5C6B7A'>" + g.count + "</font></html>");
                setIcon(FGlyph.TREE.asSwingIcon(14));
            } else if (u instanceof TermNode) {
                TermNode n = (TermNode) u;
                boolean isNew = draft != null && draft.isNew(n.key);
                String color = sel ? "#FFFFFF" : isNew ? "#4FE0D8" : "#E6EEF5";
                StringBuilder sb = new StringBuilder("<html><font color='").append(color).append("'>").append(TermCard.esc(n.key)).append("</font>");
                if (n.kind != null && !n.kind.isEmpty()) {
                    sb.append(" <font color='#5C6B7A'>").append("G".equals(n.kind) ? "generisch" : "P".equals(n.kind) ? "Teil" : "Instanz").append("</font>");
                }
                ThesModel.Ring r = draft == null ? null : draft.current().ring(n.key);
                if (r != null && n.key.equals(r.pt)) sb.append(" <font color='#5C6B7A'>PT</font>");
                if (isNew) sb.append(" <font color='#4FE0D8'>neu</font>");
                sb.append("</html>");
                setText(sb.toString());
                setIcon(r != null ? FGlyph.THESAURUS.asSwingIcon(13) : null);
            }
            return this;
        }
    }

    // ================================================================== Entwurf

    private boolean confirmDiscard() {
        if (draft == null || !draft.isDirty()) return true;
        return FDialogs.confirm(view, "Ungespeicherte Änderungen", draft.size() + (draft.size() == 1 ? " Änderung" : " Änderungen")
                + " am Thesaurus " + draft.original().name + " sind noch nicht gespeichert.\nVerwerfen?", "Verwerfen", true);
    }

    private void newTerm() {
        if (draft == null) return;
        ThesModel m = draft.current();
        String s = FDialogs.input(view, "Neuer Begriff – " + m.name, "Begriff (optional mit Qualifier, z. B. PRIEL (WATT)):", "");
        if (s == null || s.trim().isEmpty()) return;
        String existing = m.resolve(s);
        if (existing != null) {
            selectTerm(existing, true);
            return;
        }
        String key = m.normalize(s);
        draft.add(ThesOp.createPhrase(key));
        selected = key;
        refreshAll();
    }

    private void save() {
        if (draft == null || !draft.isDirty()) return;
        final String thes = draft.original().name;
        final List<ThesOp> ops = new ArrayList<>(draft.ops());
        final String keep = selected;
        final int[] done = new int[1];
        ctx().run("Thesaurus " + thes + " speichern", () -> {
            dao().apply(thes, ops, done);
            return null;
        }, x -> {
            SqlLog.ok("Thesaurus " + thes + ": " + ops.size() + (ops.size() == 1 ? " Änderung" : " Änderungen") + " gespeichert.");
            loadList(thes, keep);
        }, err -> {
            String what = done[0] < ops.size() ? ops.get(done[0]).describe() : "?";
            FDialogs.error(view, "Thesaurus speichern", "Änderung " + (done[0] + 1) + " von " + ops.size() + " ist fehlgeschlagen (" + what + "):\n"
                    + err.getMessage() + "\n\n" + (done[0] == 0 ? "Nichts wurde gespeichert." : "Die ersten " + done[0] + " sind gespeichert.")
                    + " Der Thesaurus wird neu geladen.");
            draft.clear();
            loadList(thes, keep);
        });
    }

    private void discard() {
        if (draft == null) return;
        draft.clear();
        draftChanged();
    }

    // ================================================================== Sofort wirksame Aktionen

    private static boolean validName(String n) {
        return n.matches("[A-Z][A-Z0-9_$#]{0,29}");
    }

    private void renameTermNow(String key) {
        if (draft == null || draft.isDirty() || draft.isNew(key)) return;
        final String thes = draft.original().name;
        String s = FDialogs.input(view, "Begriff umbenennen", "Neuer Name für " + key + " (wirkt sofort, Beziehungen bleiben):", key);
        if (s == null) return;
        final String to = draft.current().normalize(s);
        if (to.isEmpty() || to.equals(key)) return;
        String clash = draft.current().resolve(to);
        if (clash != null && !clash.equals(key)) {
            FDialogs.error(view, "Begriff umbenennen", "Den Begriff " + clash + " gibt es schon.");
            return;
        }
        final String block = CtxThesDao.renamePhraseScript(thes, key, to);
        ctx().run("Begriff " + key + " umbenennen", () -> { dao().execute(block); return null; }, x -> {
            SqlLog.ok("Begriff " + key + " heißt jetzt " + to + ".");
            loadList(thes, to);
        });
    }

    private void createThesaurus() {
        if (!ctx().isConnected() || !confirmDiscard()) return;
        FDialog d = new FDialog(SwingUtilities.getWindowAncestor(view), "Neuer Thesaurus");
        d.setLogo(FGlyph.THESAURUS);
        FTextField name = new FTextField("", 22);
        name.setPlaceholder("z. B. KUESTE_EN");
        FCheckBox cs = new FCheckBox("Groß-/Kleinschreibung unterscheiden");
        cs.setOpaque(false);
        JLabel hint = FLabel.dim("<html>Ohne Unterscheidung speichert Oracle alle Begriffe in Großbuchstaben, und Abfragen finden "
                + "„watt“ wie „WATT“. Die Einstellung lässt sich später nicht ändern.</html>");
        d.getBody().add(new Forms().add("Name", name).full(cs).full(hint).panel());
        d.getBody().setPreferredSize(new Dimension(460, 150));
        d.addOkCancel("Anlegen");
        if (!d.showDialog()) return;
        final String n = name.getText().trim().toUpperCase(Locale.ROOT);
        if (!validName(n)) {
            FDialogs.error(view, "Neuer Thesaurus", "Ungültiger Name: " + n + "\nBuchstabe am Anfang, dann Buchstaben, Ziffern, _ $ #, höchstens 30 Zeichen.");
            return;
        }
        for (CtxThesDao.Info i : thesauri) {
            if (i.name.equals(n)) {
                FDialogs.error(view, "Neuer Thesaurus", "Den Thesaurus " + n + " gibt es schon.");
                return;
            }
        }
        final boolean sens = cs.isSelected();
        final String block = CtxThesDao.createScript(n, sens);
        ctx().run("Thesaurus " + n + " anlegen", () -> { dao().execute(block); return null; }, x -> {
            createdCase.put(n, sens);
            SqlLog.ok("Thesaurus " + n + " angelegt" + (sens ? " (unterscheidet Groß-/Kleinschreibung)." : "."));
            if (draft != null) draft.clear();
            loadList(n, null);
        });
    }

    private void renameThesaurus() {
        if (draft == null || draft.isDirty()) return;
        final String old = draft.original().name;
        String s = FDialogs.input(view, "Thesaurus umbenennen", "Neuer Name für " + old
                + " (Abfragen mit dem alten Namen, z. B. SYN(x, " + old + "), finden ihn danach nicht mehr):", old);
        if (s == null) return;
        final String n = s.trim().toUpperCase(Locale.ROOT);
        if (n.equals(old)) return;
        if (!validName(n)) {
            FDialogs.error(view, "Thesaurus umbenennen", "Ungültiger Name: " + n);
            return;
        }
        final String block = CtxThesDao.renameScript(old, n);
        ctx().run("Thesaurus " + old + " umbenennen", () -> { dao().execute(block); return null; }, x -> {
            if (createdCase.containsKey(old)) createdCase.put(n, createdCase.get(old));
            SqlLog.ok("Thesaurus " + old + " heißt jetzt " + n + ".");
            loadList(n, selected);
        });
    }

    private void truncateThesaurus() {
        if (draft == null || draft.isDirty()) return;
        final String n = draft.original().name;
        int terms = draft.original().size();
        if (!FDialogs.confirm(view, "Thesaurus leeren", "Alle " + terms + " Begriffe von " + n + " samt Beziehungen, Übersetzungen und "
                + "Scope Notes löschen?\nDer Thesaurus selbst bleibt bestehen. Das lässt sich nicht rückgängig machen.", "Leeren", true)) return;
        final String block = CtxThesDao.truncateScript(n);
        ctx().run("Thesaurus " + n + " leeren", () -> { dao().execute(block); return null; }, x -> {
            SqlLog.ok("Thesaurus " + n + " geleert.");
            loadList(n, null);
        });
    }

    private void dropThesaurus() {
        if (draft == null || draft.isDirty()) return;
        final String n = draft.original().name;
        int terms = draft.original().size();
        if (!FDialogs.confirm(view, "Thesaurus löschen", "Thesaurus " + n + " mit " + terms + " Begriffen löschen?\n"
                + "Indizes bleiben unberührt, aber Abfragen mit " + n + " (z. B. SYN(x, " + n + ")) schlagen danach fehl.", "Löschen", true)) return;
        final String block = CtxThesDao.dropScript(n);
        ctx().run("Thesaurus " + n + " löschen", () -> { dao().execute(block); return null; }, x -> {
            SqlLog.ok("Thesaurus " + n + " gelöscht.");
            createdCase.remove(n);
            draft = null;
            selected = null;
            loadList(null, null);
        });
    }

    // ================================================================== Austausch (E2)

    private File lastDir;

    private void exportThesaurus() {
        if (draft == null || draft.isDirty()) return;
        final String n = draft.original().name;
        JFileChooser fc = new JFileChooser(lastDir);
        fc.setDialogTitle("Thesaurus " + n + " exportieren");
        fc.setSelectedFile(new File(lastDir, n.toLowerCase(Locale.ROOT) + ".txt"));
        if (fc.showSaveDialog(view) != JFileChooser.APPROVE_OPTION) return;
        final File f = fc.getSelectedFile();
        lastDir = f.getParentFile();
        if (f.exists() && !FDialogs.confirm(view, "Export", "Die Datei " + f.getName() + " gibt es schon. Überschreiben?", "Überschreiben", true)) return;
        ctx().run("Thesaurus " + n + " exportieren", () -> {
            String text = dao().export(n);
            if (text == null) text = "";
            Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
            return text.isEmpty() ? 0 : text.split("\n").length;
        }, lines -> SqlLog.ok("Thesaurus " + n + " exportiert: " + lines + " Zeilen nach " + f.getAbsolutePath() + " (UTF-8)."));
    }

    /** Dateiinhalt: UTF-8 (mit oder ohne BOM), sonst Windows-1252. Liefert {Text, Kodierung}. */
    static String[] decode(byte[] data) {
        if (data.length >= 3 && (data[0] & 0xff) == 0xEF && (data[1] & 0xff) == 0xBB && (data[2] & 0xff) == 0xBF) {
            return new String[]{new String(data, 3, data.length - 3, StandardCharsets.UTF_8), "UTF-8 mit BOM"};
        }
        try {
            String s = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(data)).toString();
            return new String[]{s, "UTF-8"};
        } catch (CharacterCodingException e) {
            return new String[]{new String(data, Charset.forName("windows-1252")), "Windows-1252"};
        }
    }

    private void importThesaurus() {
        if (!ctx().isConnected() || !confirmDiscard()) return;
        JFileChooser fc = new JFileChooser(lastDir);
        fc.setDialogTitle("Thesaurus importieren (ctxload-Format)");
        if (fc.showOpenDialog(view) != JFileChooser.APPROVE_OPTION) return;
        File f = fc.getSelectedFile();
        lastDir = f.getParentFile();
        String[] text;
        try {
            text = decode(Files.readAllBytes(f.toPath()));
        } catch (IOException e) {
            FDialogs.error(view, "Import", e);
            return;
        }
        List<String> warnings = new ArrayList<>();
        ThesModel m = ThesModel.parse(f.getName(), Collections.<String[]>emptyList(), text[0], warnings);
        if (m.size() == 0) {
            FDialogs.error(view, "Import", "In " + f.getName() + " steht kein Begriff (Begriffe stehen am Zeilenanfang, Beziehungen eingerückt).");
            return;
        }
        boolean lower = false;
        for (String k : m.sortedKeys()) if (!k.equals(ThesModel.upper(k))) { lower = true; break; }
        String base = f.getName().replaceAll("\\.[^.]*$", "").toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_$#]", "_");
        if (base.isEmpty() || !Character.isLetter(base.charAt(0))) base = "T_" + base;
        if (base.length() > 30) base = base.substring(0, 30);
        List<String> names = new ArrayList<>();
        for (CtxThesDao.Info i : thesauri) names.add(i.name);
        ImportDialog d = new ImportDialog(SwingUtilities.getWindowAncestor(view), "Thesaurus importieren", "Importieren",
                f.getAbsolutePath() + "  ·  " + text[1], m, warnings, names, base, lower);
        if (!d.showDialog()) return;
        runBuild(d, "Import " + f.getName());
    }

    private void copyThesaurus() {
        if (draft == null || draft.isDirty()) return;
        ThesModel m = draft.original();
        String base = m.name.length() > 24 ? m.name.substring(0, 24) : m.name;
        ImportDialog d = new ImportDialog(SwingUtilities.getWindowAncestor(view), "Thesaurus kopieren", "Kopieren",
                "Thesaurus " + m.name + " (gespeicherter Stand)", m, Collections.<String>emptyList(), Collections.<String>emptyList(),
                base + "_KOPIE", Boolean.TRUE.equals(m.caseSensitive));
        if (!d.showDialog()) return;
        runBuild(d, "Kopie von " + m.name);
    }

    /** Prüft das Ziel und baut den Thesaurus auf dem Worker-Thread auf, mit Fortschritt in der Statuszeile. */
    private void runBuild(ImportDialog d, String what) {
        final String target = d.targetName();
        final boolean replace = d.isReplace();
        final boolean cs = d.caseSensitive();
        if (!replace) {
            if (!validName(target)) {
                FDialogs.error(view, what, "Ungültiger Name: " + target + "\nBuchstabe am Anfang, dann Buchstaben, Ziffern, _ $ #, höchstens 30 Zeichen.");
                return;
            }
            for (CtxThesDao.Info i : thesauri) {
                if (i.name.equals(target)) {
                    FDialogs.error(view, what, "Den Thesaurus " + target + " gibt es schon – anderer Name oder „Vorhandenen ersetzen“.");
                    return;
                }
            }
        } else if (!FDialogs.confirm(view, what, "Thesaurus " + target + " durch den Inhalt ersetzen?\n"
                + "Erst nach erfolgreichem Aufbau unter " + CtxThesDao.TEMP_THESAURUS + " wird " + target + " gelöscht und ersetzt.", "Ersetzen", true)) {
            return;
        }
        final ThesModel m = d.effectiveModel();
        final List<ThesOp> ops = ThesScript.ops(m);
        final long t0 = System.currentTimeMillis();
        ctx().run(what + " → " + target, () -> {
            CtxThesDao dao = dao();
            java.util.function.IntConsumer progress = done -> SwingUtilities.invokeLater(
                    () -> ctx().status(what + " → " + target + ": " + done + " von " + ops.size() + " Aufrufen …"));
            if (replace) dao.replace(target, cs, ops, progress); else dao.build(target, cs, ops, progress);
            return null;
        }, x -> {
            createdCase.put(target, cs);
            SqlLog.ok(what + " → " + target + ": " + m.size() + " Begriffe, " + ops.size() + " Aufrufe in "
                    + (System.currentTimeMillis() - t0) + " ms.");
            if (draft != null) draft.clear();
            loadList(target, null);
        }, err -> {
            String msg = String.valueOf(err.getMessage());
            if (err instanceof CtxThesDao.BuildException && ((CtxThesDao.BuildException) err).call > 0) {
                int c = ((CtxThesDao.BuildException) err).call;
                msg = "Aufruf " + c + " von " + ops.size() + " ist fehlgeschlagen (" + ops.get(c - 1).describe() + "):\n" + msg;
            }
            FDialogs.error(view, what, msg + (replace ? "\n\n" + target + " ist unverändert, sofern nichts anderes dasteht."
                    : "\n\nDer angefangene Thesaurus " + target + " wurde wieder entfernt."));
            loadList(currentName(), selected);
        });
    }

    // ================================================================== StudioModule

    @Override public String getId() { return "thes"; }
    @Override public String getTitle() { return "Thesaurus"; }
    @Override public FIcon getGlyph() { return FGlyph.THESAURUS; }
    @Override public JComponent getView() { return view; }

    @Override
    public void sessionChanged(CtxSession s) {
        draft = null;
        selected = null;
        thesauri = new ArrayList<>();
        listLoaded = false;
        loading = false;
        createdCase.clear();
        adjusting = true;
        thesCombo.removeAllItems();
        adjusting = false;
        expansion.setIndexes(Collections.<String>emptyList());
        expansion.reset();
        defaultNote.setText(" ");
        refreshAll();
        listInfo.setText(s == null ? "Nicht verbunden." : "Wird beim Öffnen geladen.");
        if (s != null && view.isShowing()) loadList(null, null);
    }

    @Override
    public void shown() {
        if (ctx().isConnected() && !listLoaded && !loading) loadList(null, null);
    }
}
