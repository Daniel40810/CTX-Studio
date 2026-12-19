package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.app.StudioModule;
import com.dan.ctxstudio.dal.*;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.icons.FIcon;
import com.dan.ctxstudio.model.*;
import com.dan.ctxstudio.modules.index.IndexManagerModule;
import com.dan.ctxstudio.templates.Template;
import com.dan.ctxstudio.templates.TemplateEntry;
import com.dan.ctxstudio.templates.TemplateStore;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.*;

/**
 * Preferences-Baukasten: Katalog aus eigenen Einträgen und CTXSYS-Vorgaben, je Klasse ein eigener Editor
 * (Stufe A: Attribut-Preferences, Stufe B1: Stoplists), Live-DDL, Anlegen/Kopieren/Ändern/Löschen,
 * Übergabe an den Index-Wizard und Test-Werkbank (CTX_DOC.POLICY_TOKENS über eine temporäre Policy).
 */
public class PreferencesModule implements StudioModule {

    private enum Mode { NONE, SYSTEM, OWN, NEW, TEMPLATE }

    /** Klassen, die der Index-Wizard annimmt. */
    private static final Set<String> WIZARD_CLASSES = new HashSet<>(Arrays.asList("DATASTORE", "FILTER", "LEXER", "WORDLIST", "STOPLIST", "SECTION_GROUP", "STORAGE"));
    private static final Map<String, String> CLASS_LABELS = new LinkedHashMap<>();
    static {
        CLASS_LABELS.put("DATASTORE", "Datastore");
        CLASS_LABELS.put("FILTER", "Filter");
        CLASS_LABELS.put("LEXER", "Lexer");
        CLASS_LABELS.put("WORDLIST", "Wordlist");
        CLASS_LABELS.put("STOPLIST", "Stoplist");
        CLASS_LABELS.put("SECTION_GROUP", "Section Group");
        CLASS_LABELS.put("STORAGE", "Storage");
        CLASS_LABELS.put("CLASSIFIER", "Classifier");
        CLASS_LABELS.put("CLUSTERING", "Clustering");
    }

    private final Consumer<String> navigator;
    private final IndexManagerModule indexModule;
    private final JPanel view = new JPanel(new BorderLayout());

    // Katalog
    private final DefaultMutableTreeNode root = new DefaultMutableTreeNode("Katalog");
    private final DefaultTreeModel treeModel = new DefaultTreeModel(root);
    private final JTree tree = new JTree(treeModel);
    private final FTextField catalogFilter = new FTextField("", 14);
    private final FCheckBox showSystem = new FCheckBox("CTXSYS-Vorgaben");
    private final JLabel catalogInfo = FLabel.dim("Nicht verbunden.");

    // Editoren
    private final PreferenceEditor prefEditor = new PreferenceEditor(this::editorChanged);
    private final StoplistEditor stopEditor = new StoplistEditor(this::editorChanged);
    private final SectionGroupEditor sectEditor = new SectionGroupEditor(this::editorChanged);
    private final MultiLexerEditor multiEditor = new MultiLexerEditor(this::editorChanged);
    private List<String> languages = new ArrayList<>();
    private final JPanel editorCards = new JPanel(new CardLayout());
    private final JLabel title = FLabel.title("Nichts gewählt");
    private final JLabel sub = FLabel.dim(" ");
    private final JLabel objectDesc = FLabel.dim(" ");
    private final JLabel notice = FLabel.dim(" ");
    private final JLabel problems = FLabel.dim(" ");
    private final JTabbedPane tabs = FTabbedPaneUI.create();
    private final TokenWorkbench workbench = new TokenWorkbench(this::lexerDraft, this::stoplistDraft);

    // Live-DDL
    private final FCodeEditor ddl = new FCodeEditor();

    // Aktionen
    private final FButton newBtn = new FButton("Neu", FGlyph.PLUS, FButtonVariant.PRIMARY);
    private final FButton copyBtn = new FButton("Kopieren", FGlyph.SCRIPT, FButtonVariant.GHOST);
    private final FButton saveTplBtn = new FButton("Als Vorlage …", FGlyph.EXPORT, FButtonVariant.GHOST);
    private final FButton saveBtn = new FButton("Speichern", FGlyph.SAVE, FButtonVariant.SUCCESS);
    private final FButton discardBtn = new FButton("Verwerfen", FGlyph.CLOSE, FButtonVariant.GHOST);
    private final FButton dropBtn = new FButton("Löschen", FGlyph.TRASH, FButtonVariant.DANGER);
    private final FButton wizardBtn = new FButton("In Index-Wizard", FGlyph.INDEX, FButtonVariant.GHOST);
    private final FButton reloadBtn = new FButton("", FGlyph.REFRESH, FButtonVariant.GHOST);

    // Daten
    private List<CtxPreference> catalog = new ArrayList<>();
    private List<String[]> objects = new ArrayList<>();
    private Map<String, List<CtxObjectAttribute>> attributes;

    // Zustand
    private Mode mode = Mode.NONE;
    // Vorlagen (Stufe C2)
    private final TemplateStore templateStore = new TemplateStore();
    private List<Template> templates = new ArrayList<>();
    private Template currentTemplate;
    private final TemplateView templateView = new TemplateView(new TemplateView.Actions() {
        @Override public void apply(Template t) { applyTemplate(t); }
        @Override public void rename(Template t) { renameTemplate(t); }
        @Override public void delete(Template t) { deleteTemplate(t); }
        @Override public void openFolder() { openTemplateFolder(); }
        @Override public void restoreBuiltins() { restoreBuiltinTemplates(); }
    });
    private CtxPreference current;
    private String draftName;
    private String draftClass;
    private String draftObject;
    private boolean adjustingSelection;
    private boolean loading;

    public PreferencesModule(Consumer<String> navigator, IndexManagerModule indexModule) {
        this.navigator = navigator;
        this.indexModule = indexModule;
        view.setOpaque(false);
        view.setBorder(new EmptyBorder(16, 18, 12, 18));
        view.add(header(), BorderLayout.NORTH);
        stopEditor.setOnAddToIndex(this::addToIndex);
        sectEditor.setOnAddToIndex(this::addSectionsToIndex);
        multiEditor.setOnAddToIndex(this::addSubLexersToIndex);

        FSplitPane inner = new FSplitPane(JSplitPane.HORIZONTAL_SPLIT, editorCard(), ddlCard());
        inner.setResizeWeight(0.6);
        inner.setInitialRatio(0.6);
        FSplitPane outer = new FSplitPane(JSplitPane.HORIZONTAL_SPLIT, catalogCard(), inner);
        outer.setResizeWeight(0.0);
        outer.setInitialLocation(270);
        JPanel c = new JPanel(new BorderLayout());
        c.setOpaque(false);
        c.setBorder(new EmptyBorder(12, 0, 0, 0));
        c.add(outer, BorderLayout.CENTER);
        view.add(c, BorderLayout.CENTER);
        showNone("Bitte zuerst verbinden.");
    }

    // ================================================================== Aufbau

    private JComponent header() {
        JPanel h = new JPanel(new BorderLayout());
        h.setOpaque(false);
        JPanel t = new JPanel(new BorderLayout(0, 2));
        t.setOpaque(false);
        t.add(FLabel.hero("Preferences"), BorderLayout.NORTH);
        t.add(FLabel.dim("Datastore · Filter · Lexer · Wordlist · Stoplist · Section Group · Storage — datengetrieben aus dem Oracle-Text-Dictionary"),
                BorderLayout.CENTER);
        h.add(t, BorderLayout.WEST);
        FToolbar tb = new FToolbar();
        newBtn.addActionListener(e -> createNew());
        copyBtn.addActionListener(e -> copyCurrent());
        saveTplBtn.addActionListener(e -> saveAsTemplate());
        saveBtn.addActionListener(e -> save());
        discardBtn.addActionListener(e -> discard());
        dropBtn.addActionListener(e -> drop());
        wizardBtn.addActionListener(e -> toWizard());
        reloadBtn.setToolTipText("Katalog neu laden");
        reloadBtn.addActionListener(e -> { if (confirmDiscard()) loadAll(selectedKey()); });
        copyBtn.setToolTipText("Als neuen eigenen Eintrag übernehmen (auch CTXSYS-Vorgaben)");
        saveTplBtn.setToolTipText("Diesen Eintrag als Vorlage unter ~/.ctxstudio/templates speichern");
        wizardBtn.setToolTipText("Neuen Index mit diesem Eintrag anlegen");
        tb.add(newBtn);
        tb.add(copyBtn);
        tb.add(saveTplBtn);
        tb.separator();
        tb.add(saveBtn);
        tb.add(discardBtn);
        tb.add(dropBtn);
        tb.separator();
        tb.add(wizardBtn);
        tb.add(reloadBtn);
        h.add(tb, BorderLayout.EAST);
        return h;
    }

    private JComponent catalogCard() {
        FGlassPanel card = new FGlassPanel("Katalog", FGlyph.PREFERENCES);
        catalogFilter.setPlaceholder("Name oder Objekt filtern");
        catalogFilter.getDocument().addDocumentListener(docListener(this::rebuildTree));
        showSystem.setSelected(true);
        showSystem.setOpaque(false);
        showSystem.setToolTipText("CTXSYS-Vorgaben anzeigen (schreibgeschützt, als Kopiervorlage)");
        showSystem.addActionListener(e -> rebuildTree());
        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);
        top.add(catalogFilter, BorderLayout.NORTH);
        top.add(showSystem, BorderLayout.SOUTH);
        top.setBorder(new EmptyBorder(0, 0, 8, 0));
        card.add(top, BorderLayout.NORTH);

        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setBackground(FTheme.PANEL);
        tree.setRowHeight(26);
        tree.setCellRenderer(new CatalogRenderer());
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        tree.addTreeSelectionListener(e -> {
            if (!adjustingSelection) selectionChanged(e.getOldLeadSelectionPath());
        });
        card.add(new FScrollPane(tree), BorderLayout.CENTER);
        catalogInfo.setBorder(new EmptyBorder(8, 2, 0, 0));
        card.add(catalogInfo, BorderLayout.SOUTH);
        return card;
    }

    private JComponent editorCard() {
        FGlassPanel card = new FGlassPanel();
        JPanel editTab = new JPanel(new BorderLayout(0, 8));
        editTab.setOpaque(false);
        editTab.setBorder(new EmptyBorder(10, 4, 4, 4));

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        for (JComponent c : new JComponent[]{title, sub, objectDesc, notice}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            head.add(c);
            head.add(Box.createVerticalStrut(2));
        }
        notice.setForeground(FTheme.WARN);
        editTab.add(head, BorderLayout.NORTH);

        editorCards.setOpaque(false);
        editorCards.add(prefEditor.view(), "pref");
        editorCards.add(stopEditor.view(), "stop");
        editorCards.add(sectEditor.view(), "sect");
        editorCards.add(multiEditor.view(), "multi");
        editorCards.add(templateView, "tmpl");
        editTab.add(editorCards, BorderLayout.CENTER);
        problems.setBorder(new EmptyBorder(4, 2, 0, 0));
        editTab.add(problems, BorderLayout.SOUTH);

        tabs.addTab("Editor", editTab);
        tabs.addTab("Test-Werkbank", workbench);
        tabs.addChangeListener(e -> { if (tabs.getSelectedComponent() == workbench) refreshWorkbench(); });
        card.add(tabs, BorderLayout.CENTER);
        return card;
    }

    private JComponent ddlCard() {
        FGlassPanel card = new FGlassPanel("Live-DDL", FGlyph.SCRIPT);
        ddl.setEditable(false);
        card.add(ddl.wrap(), BorderLayout.CENTER);
        FToolbar tb = new FToolbar();
        FButton copy = new FButton("Kopieren", FGlyph.EXPORT, FButtonVariant.GHOST);
        copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(ddl.getText()), null));
        tb.add(copy);
        tb.add(FLabel.dim("Wird mit „Speichern“ ausgeführt"));
        card.add(tb, BorderLayout.SOUTH);
        return card;
    }

    private static DocumentListener docListener(Runnable r) {
        return new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { r.run(); }
            @Override public void removeUpdate(DocumentEvent e) { r.run(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        };
    }

    // ================================================================== Editor-Auswahl

    /** Editor je Klasse – innerhalb der Lexer hat der MULTI_LEXER (keine eigenen Attribute) einen eigenen. */
    private CatalogEditor editorFor(String cls, String object) {
        if ("LEXER".equals(cls) && MultiLexerSpec.OBJECT.equals(object)) return multiEditor;
        return "STOPLIST".equals(cls) ? stopEditor : "SECTION_GROUP".equals(cls) ? sectEditor : prefEditor;
    }

    private static boolean isMulti(String cls, String object) {
        return "LEXER".equals(cls) && MultiLexerSpec.OBJECT.equals(object);
    }

    /** Namensraum: Preferences, Stoplists und Section Groups dürfen gleich heißen. */
    private static String namespace(String cls) {
        return "STOPLIST".equals(cls) ? "STOPLIST" : "SECTION_GROUP".equals(cls) ? "SECTION_GROUP" : "PREF";
    }

    private CatalogEditor editor() {
        return editorFor(currentClass(), currentObject());
    }

    private void showCard(String cls, String object) {
        ((CardLayout) editorCards.getLayout()).show(editorCards, isMulti(cls, object) ? "multi"
                : "STOPLIST".equals(cls) ? "stop" : "SECTION_GROUP".equals(cls) ? "sect" : "pref");
    }

    // ================================================================== Laden

    private StudioContext ctx() { return StudioContext.get(); }

    private CtxPreferenceDao dao() { return new CtxPreferenceDao(ctx().getSession()); }

    /** Lädt Katalog (Preferences + Stoplists), Objekte und Attribut-Metadaten (einmal je Sitzung). */
    private void loadAll(String selectKey) {
        if (!ctx().isConnected() || loading) return;
        loading = true;
        final boolean needAttrs = attributes == null;
        catalogInfo.setText("Lade …");
        ctx().run("Katalog laden", () -> {
            CtxPreferenceDao d = dao();
            Object[] r = new Object[6];
            CtxSectionGroupDao sg = new CtxSectionGroupDao(ctx().getSession());
            List<CtxPreference> cat = new ArrayList<>(d.catalog());
            cat.addAll(new CtxStoplistDao(ctx().getSession()).catalog());
            cat.addAll(sg.catalog());
            r[0] = cat;
            r[1] = d.objects();
            r[2] = needAttrs ? d.attributes() : attributes;
            r[3] = needAttrs ? sg.allowedKinds() : null;
            r[4] = needAttrs ? d.languages() : null;
            r[5] = d.subLexerCandidates();
            return r;
        }, r -> {
            loading = false;
            @SuppressWarnings("unchecked") List<CtxPreference> cat = (List<CtxPreference>) r[0];
            @SuppressWarnings("unchecked") List<String[]> obj = (List<String[]>) r[1];
            @SuppressWarnings("unchecked") Map<String, List<CtxObjectAttribute>> at = (Map<String, List<CtxObjectAttribute>>) r[2];
            catalog = cat;
            objects = obj;
            attributes = at;
            prefEditor.setAttributes(at);
            @SuppressWarnings("unchecked") Map<String, Set<SectionEntry.Kind>> kinds = (Map<String, Set<SectionEntry.Kind>>) r[3];
            sectEditor.setAllowedKinds(kinds);
            @SuppressWarnings("unchecked") List<String> langs = (List<String>) r[4];
            if (langs != null) languages = langs;
            @SuppressWarnings("unchecked") List<String> cand = (List<String>) r[5];
            multiEditor.setChoices(languages, cand);
            loadTemplates();
            rebuildTree();
            if (selectKey != null) select(selectKey);
            else if (mode == Mode.NONE) showNone("Eintrag im Katalog wählen oder mit „Neu“ anlegen.");
            refreshWorkbench();
        }, err -> {
            loading = false;
            catalogInfo.setText("Laden fehlgeschlagen – siehe Protokoll.");
            SqlLog.error("Katalog laden: " + err.getMessage(), err);
            FDialogs.error(view, "Katalog laden", err);
        });
    }

    private String user() {
        CtxSession s = ctx().getSession();
        return s == null ? null : s.getUser();
    }

    private boolean isOwn(CtxPreference p) {
        return p != null && p.owner != null && p.owner.equalsIgnoreCase(user());
    }

    // ================================================================== Katalog-Baum

    private void rebuildTree() {
        String f = catalogFilter.getText().trim().toUpperCase(Locale.ROOT);
        String keep = selectedKey();
        adjustingSelection = true;
        try {
            root.removeAllChildren();
            int own = 0, sys = 0;
            for (String cls : CLASS_LABELS.keySet()) {
                DefaultMutableTreeNode cn = new DefaultMutableTreeNode(new ClassNode(cls));
                int o = 0, s = 0;
                for (CtxPreference p : catalog) {
                    if (!cls.equals(p.prefClass)) continue;
                    boolean mine = isOwn(p);
                    if (!mine && !showSystem.isSelected()) continue;
                    if (!f.isEmpty() && !p.name.contains(f) && (p.object == null || !p.object.contains(f))) continue;
                    cn.add(new DefaultMutableTreeNode(p, false));
                    if (mine) o++; else s++;
                }
                ((ClassNode) cn.getUserObject()).own = o;
                ((ClassNode) cn.getUserObject()).system = s;
                own += o;
                sys += s;
                if (cn.getChildCount() > 0 || f.isEmpty()) root.add(cn);
            }
            if (ctx().isConnected()) {
                DefaultMutableTreeNode tn = new DefaultMutableTreeNode(new TemplatesNode());
                for (Template t : templates) {
                    if (!f.isEmpty() && !t.name.toUpperCase(Locale.ROOT).contains(f)) continue;
                    tn.add(new DefaultMutableTreeNode(t, false));
                }
                ((TemplatesNode) tn.getUserObject()).count = tn.getChildCount();
                if (tn.getChildCount() > 0 || f.isEmpty()) root.add(tn);
            }
            treeModel.reload();
            for (int i = 0; i < tree.getRowCount(); i++) tree.expandRow(i);
            catalogInfo.setText(own + " eigene" + (showSystem.isSelected() ? "  ·  " + sys + " CTXSYS" : "")
                    + "  ·  " + templates.size() + " Vorlagen  ·  angemeldet als " + user());
            if (keep != null) select(keep);
        } finally {
            adjustingSelection = false;
        }
    }

    /** Schlüssel NAMENSRAUM:OWNER.NAME – Preferences, Stoplists und Section Groups haben getrennte Namensräume. */
    private static String key(CtxPreference p) {
        return namespace(p.prefClass) + ":" + p.qualified();
    }

    private static String key(Template t) {
        return "TEMPLATE:" + (t.file == null ? t.name : t.file.getName());
    }

    private String selectedKey() {
        if (mode == Mode.NEW) return null;
        if (mode == Mode.TEMPLATE) return currentTemplate == null ? null : key(currentTemplate);
        return current == null ? null : key(current);
    }

    /** Wählt einen Eintrag im Baum aus und öffnet ihn. */
    private void select(String k) {
        for (int i = 0; i < root.getChildCount(); i++) {
            DefaultMutableTreeNode cn = (DefaultMutableTreeNode) root.getChildAt(i);
            for (int j = 0; j < cn.getChildCount(); j++) {
                DefaultMutableTreeNode n = (DefaultMutableTreeNode) cn.getChildAt(j);
                if (n.getUserObject() instanceof Template) {
                    Template t = (Template) n.getUserObject();
                    if (!key(t).equalsIgnoreCase(k)) continue;
                    TreePath path = new TreePath(n.getPath());
                    boolean wasAdjusting = adjustingSelection;
                    adjustingSelection = true;
                    tree.setSelectionPath(path);
                    tree.scrollPathToVisible(path);
                    adjustingSelection = wasAdjusting;
                    openTemplate(t);
                    return;
                }
                CtxPreference p = (CtxPreference) n.getUserObject();
                if (key(p).equalsIgnoreCase(k)) {
                    TreePath path = new TreePath(n.getPath());
                    boolean wasAdjusting = adjustingSelection;
                    adjustingSelection = true;
                    tree.setSelectionPath(path);
                    tree.scrollPathToVisible(path);
                    JScrollPane sp = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, tree);
                    if (sp != null) sp.getHorizontalScrollBar().setValue(0);
                    adjustingSelection = wasAdjusting;
                    if (!wasAdjusting || current == null || !key(current).equalsIgnoreCase(k)) open(p);
                    return;
                }
            }
        }
    }

    private void selectionChanged(TreePath oldPath) {
        TreePath p = tree.getSelectionPath();
        Object u = p == null ? null : ((DefaultMutableTreeNode) p.getLastPathComponent()).getUserObject();
        if (u instanceof Template) {
            Template t = (Template) u;
            if (mode == Mode.TEMPLATE && currentTemplate == t) return;
            if (!confirmDiscard()) {
                adjustingSelection = true;
                if (oldPath != null) tree.setSelectionPath(oldPath); else tree.clearSelection();
                adjustingSelection = false;
                return;
            }
            openTemplate(t);
            return;
        }
        if (!(u instanceof CtxPreference)) return;
        CtxPreference pref = (CtxPreference) u;
        if (current != null && mode != Mode.NEW && key(pref).equals(key(current))) return;
        if (!confirmDiscard()) {
            adjustingSelection = true;
            if (oldPath != null) tree.setSelectionPath(oldPath); else tree.clearSelection();
            adjustingSelection = false;
            return;
        }
        open(pref);
    }

    // ================================================================== Editor-Zustände

    private void open(CtxPreference p) {
        final CatalogEditor ed = editorFor(p.prefClass, p.object);
        ctx().run(ed.noun() + " " + p.qualified() + " laden", () -> ed.load(ctx().getSession(), p), data -> {
            current = p;
            draftName = null;
            mode = isOwn(p) ? Mode.OWN : Mode.SYSTEM;
            showCard(p.prefClass, p.object);
            ed.show(p, data, mode == Mode.OWN);
            updateState();
        });
    }

    private void showNone(String message) {
        mode = Mode.NONE;
        current = null;
        currentTemplate = null;
        draftName = null;
        prefEditor.clear(message);
        stopEditor.clear(null);
        sectEditor.clear(null);
        multiEditor.clear(null);
        showCard(null, null);
        updateState();
    }

    private void startDraft(String name, String cls, String object, Object copy, String fromWhat) {
        mode = Mode.NEW;
        current = null;
        draftName = name;
        draftClass = cls;
        draftObject = object;
        adjustingSelection = true;
        tree.clearSelection();
        adjustingSelection = false;
        showCard(cls, object);
        editorFor(cls, object).startDraft(cls, object, copy);
        tabs.setSelectedIndex(0);
        updateState();
        if (fromWhat != null) SqlLog.info("Entwurf " + name + " aus " + fromWhat + " – mit „Speichern“ anlegen.");
    }

    private void editorChanged() {
        updateState();
    }

    private boolean isDirty() {
        if (mode == Mode.NEW) return true;
        if (mode != Mode.OWN) return false;
        return editor().changeCount() > 0;
    }

    private String currentClass() {
        return mode == Mode.NEW ? draftClass : current == null ? null : current.prefClass;
    }

    private String currentObject() {
        return mode == Mode.NEW ? draftObject : current == null ? null : current.object;
    }

    /** Titel, Hinweise, Live-DDL, Probleme und Knöpfe an den Zustand anpassen. */
    private void updateState() {
        boolean connected = ctx().isConnected();
        boolean dirty = isDirty();
        CatalogEditor ed = editor();
        List<String> probs = mode == Mode.NEW || mode == Mode.OWN ? ed.problems() : Collections.<String>emptyList();
        String cls = currentClass();
        String obj = currentObject();
        String noun = ed.noun();

        switch (mode) {
            case TEMPLATE:
                title.setText(currentTemplate.name);
                sub.setText("Vorlage  ·  " + currentTemplate.entries.size() + (currentTemplate.entries.size() == 1 ? " Eintrag" : " Einträge")
                        + "  ·  " + (currentTemplate.builtin ? "Werksvorlage" : "eigene Vorlage"));
                notice.setText(" ");
                ddl.setText("-- Vorschau mit Präfix " + suggestedPrefix() + " – das Präfix wählst du beim Anwenden\n\n"
                        + currentTemplate.script(suggestedPrefix()));
                break;
            case NONE:
                title.setText("Nichts gewählt");
                sub.setText(" ");
                notice.setText(" ");
                ddl.setText("-- Eintrag im Katalog wählen oder mit „Neu“ anlegen.\n"
                        + "-- CTXSYS-Vorgaben lassen sich mit „Kopieren“ als eigener Eintrag übernehmen.");
                break;
            case SYSTEM:
                title.setText(current.qualified());
                sub.setText(label(cls) + "  ·  " + obj + "  ·  CTXSYS-Vorgabe – schreibgeschützt");
                notice.setText(" ");
                ddl.setText("-- " + current.qualified() + " (CTXSYS-Vorgabe, schreibgeschützt)\n"
                        + "-- Mit „Kopieren“ als eigene " + noun + " übernehmen.\n"
                        + ed.createScript(current.name, obj) + "\n/");
                break;
            case OWN:
                title.setText(current.name + (dirty ? "  ●" : ""));
                sub.setText(label(cls) + "  ·  " + obj + "  ·  " + (dirty ? ed.changeCount() + " ungespeicherte Änderung(en)" : "eigene " + noun));
                notice.setText(ed.ownNotice());
                if (dirty) {
                    ddl.setText("-- Änderungen an " + current.name + " – werden mit „Speichern“ ausgeführt\n"
                            + ed.updateScript(current.name) + "\n/\n\n"
                            + "-- Bestehende Indizes übernehmen das erst nach REBUILD bzw. Neuanlage.");
                } else {
                    ddl.setText("-- Definition von " + current.name + "\n" + ed.createScript(current.name, obj) + "\n/");
                }
                break;
            case NEW:
            default:
                title.setText("Neu: " + draftName + "  ●");
                sub.setText(label(cls) + "  ·  " + obj + "  ·  noch nicht gespeichert");
                notice.setText(ed.ownNotice());
                ddl.setText("-- Neue " + noun + " " + draftName + " – wird mit „Speichern“ angelegt\n"
                        + ed.createScript(draftName, obj) + "\n/");
                break;
        }
        ddl.setCaretPosition(0);
        notice.setToolTipText(notice.getText().trim().isEmpty() ? null : notice.getText());
        objectDesc.setText(mode == Mode.TEMPLATE ? "Bündel aus Katalog-Einträgen – {P} steht für das Präfix"
                : obj == null ? " " : describe(cls, obj));

        if (!probs.isEmpty()) {
            problems.setForeground(FTheme.ERROR);
            problems.setIcon(FGlyph.WARNING.asSwingIcon(14));
            problems.setText(probs.size() + " Eingabe(n) prüfen: " + String.join("  ·  ", probs.subList(0, Math.min(2, probs.size())))
                    + (probs.size() > 2 ? "  …" : ""));
        } else {
            problems.setForeground(FTheme.TEXT_MUTED);
            problems.setIcon(null);
            problems.setText(mode == Mode.NONE ? " " : mode == Mode.TEMPLATE
                    ? (currentTemplate.file == null ? " " : "Datei: " + currentTemplate.file.getName()) : ed.summary());
        }

        newBtn.setEnabled(connected);
        copyBtn.setEnabled(connected && (mode == Mode.OWN || mode == Mode.SYSTEM) && !dirty);
        saveTplBtn.setEnabled(connected && (mode == Mode.OWN || mode == Mode.SYSTEM) && !dirty);
        templateView.setConnected(connected);
        saveBtn.setEnabled(connected && dirty && probs.isEmpty());
        discardBtn.setEnabled(dirty);
        dropBtn.setEnabled(connected && mode == Mode.OWN);
        wizardBtn.setEnabled(connected && (mode == Mode.OWN || mode == Mode.SYSTEM) && !dirty && WIZARD_CLASSES.contains(cls));
        reloadBtn.setEnabled(connected);
        if (tabs.getSelectedComponent() == workbench) refreshWorkbench();
    }

    private String describe(String cls, String obj) {
        for (String[] o : objects) if (o[0].equals(cls) && o[1].equals(obj)) return o[2] == null ? " " : o[2];
        return " ";
    }

    private static String label(String cls) {
        String l = cls == null ? null : CLASS_LABELS.get(cls);
        return l == null ? String.valueOf(cls) : l;
    }

    // ================================================================== Aktionen

    private boolean confirmDiscard() {
        if (!isDirty()) return true;
        String what = mode == Mode.NEW ? "Der Entwurf " + draftName + " ist noch nicht gespeichert." : "Die Änderungen an " + current.name + " sind noch nicht gespeichert.";
        return FDialogs.confirm(view, "Ungespeicherte Änderungen", what + "\nVerwerfen?", "Verwerfen", true);
    }

    /** Eigene Namen je Namensraum (Preferences, Stoplists, Section Groups). */
    private Set<String> ownNames(String cls) {
        String ns = namespace(cls);
        Set<String> s = new HashSet<>();
        for (CtxPreference p : catalog) {
            if (isOwn(p) && namespace(p.prefClass).equals(ns)) s.add(p.name.toUpperCase(Locale.ROOT));
        }
        return s;
    }

    private void createNew() {
        if (!ctx().isConnected() || attributes == null || !confirmDiscard()) return;
        NewPreferenceDialog d = new NewPreferenceDialog(SwingUtilities.getWindowAncestor(view), objects,
                new ArrayList<>(CLASS_LABELS.keySet()), this::ownNames, currentClass());
        if (d.showDialog()) startDraft(d.getPrefName(), d.getPrefClass(), d.getObject(), null, null);
    }

    private void copyCurrent() {
        if (current == null || isDirty()) return;
        CatalogEditor ed = editorFor(current.prefClass, current.object);
        String base = current.name.toUpperCase(Locale.ROOT);
        String suggestion = isOwn(current) ? base + "_KOPIE" : "MEIN_" + base;
        if (suggestion.length() > 128) suggestion = suggestion.substring(0, 128);
        String name = FDialogs.input(view, ed.noun() + " kopieren", "Name der Kopie von " + current.qualified() + ":", suggestion);
        if (name == null) return;
        name = name.trim().toUpperCase(Locale.ROOT);
        if (!PreferenceSpec.isValidName(name) || name.startsWith("CTXS_TEST_")) {
            FDialogs.error(view, ed.noun() + " kopieren", "Ungültiger Name: " + name);
            return;
        }
        if (ownNames(current.prefClass).contains(name)) {
            FDialogs.error(view, ed.noun() + " kopieren", "Eine " + ed.noun() + " " + name + " gibt es schon.");
            return;
        }
        startDraft(name, current.prefClass, current.object, ed.snapshot(), current.qualified());
    }

    private void save() {
        CatalogEditor ed = editor();
        if (!isDirty() || !ed.problems().isEmpty()) return;
        final String noun = ed.noun();
        if (mode == Mode.NEW) {
            final String name = draftName;
            final String cls = draftClass;
            final String script = ed.createScript(name, draftObject);
            final String owner = user();
            ctx().run(noun + " " + name + " anlegen", () -> {
                if (ed.exists(ctx().getSession(), name)) throw new IllegalStateException("Eine " + noun + " " + name + " gibt es schon.");
                dao().execute(script);
                return null;
            }, x -> {
                SqlLog.ok(noun + " " + name + " angelegt.");
                mode = Mode.NONE;
                CtxPreference k = new CtxPreference();
                k.owner = owner;
                k.name = name;
                k.prefClass = cls;
                loadAll(key(k));
            });
        } else if (mode == Mode.OWN) {
            final CtxPreference p = current;
            final String script = ed.updateScript(p.name);
            if (script == null) return;
            ctx().run(noun + " " + p.name + " ändern", () -> { dao().execute(script); return null; }, x -> {
                SqlLog.ok(noun + " " + p.name + " geändert. Bestehende Indizes übernehmen das erst nach Rebuild bzw. Neuanlage.");
                open(p);
            });
        }
    }

    private void discard() {
        if (mode == Mode.NEW) {
            showNone("Entwurf verworfen. Eintrag im Katalog wählen oder mit „Neu“ anlegen.");
        } else if (mode == Mode.OWN && current != null) {
            open(current);
        }
    }

    private void drop() {
        if (mode != Mode.OWN || current == null) return;
        final CtxPreference p = current;
        final CatalogEditor ed = editorFor(p.prefClass, p.object);
        if ("LEXER".equals(p.prefClass) && !isMulti(p.prefClass, p.object)) {
            // Oracle verweigert das Löschen, solange ein MULTI_LEXER den Lexer als Sub-Lexer nutzt – vorher klar sagen
            ctx().run("Verwendung von " + p.name + " prüfen", () -> dao().usedAsSubLexer(p.owner, p.name), usage -> {
                if (usage.isEmpty()) { confirmDrop(p, ed); return; }
                Map<String, List<String>> byMulti = new LinkedHashMap<>();
                for (String[] u : usage) byMulti.computeIfAbsent(u[0], k -> new ArrayList<>()).add(u[1]);
                List<String> multis = new ArrayList<>();
                for (Map.Entry<String, List<String>> m : byMulti.entrySet()) multis.add(m.getKey() + " (" + String.join(", ", m.getValue()) + ")");
                FDialogs.error(view, "Lexer löschen", p.name + " ist Sub-Lexer in " + String.join(", ", multis)
                        + ".\nErst dort entfernen oder austauschen, dann lässt er sich löschen.");
            });
            return;
        }
        confirmDrop(p, ed);
    }

    private void confirmDrop(CtxPreference p, CatalogEditor ed) {
        if (!FDialogs.confirm(view, ed.noun() + " löschen", ed.noun() + " " + p.name + " (" + p.object + ") löschen?\n"
                + "Bestehende Indizes behalten ihre Kopie der Einstellungen.", "Löschen", true)) return;
        ctx().run(ed.noun() + " " + p.name + " löschen", () -> { dao().execute(ed.dropScript(p.name)); return null; }, x -> {
            SqlLog.ok(ed.noun() + " " + p.name + " gelöscht.");
            showNone(ed.noun() + " gelöscht.");
            loadAll(null);
        });
    }

    private void toWizard() {
        if (current == null || isDirty() || !WIZARD_CLASSES.contains(current.prefClass)) return;
        if (indexModule == null) return;
        navigator.accept("index");
        indexModule.createWith(current.prefClass, current.qualified());
    }

    /** Stoppwörter per ALTER INDEX … PARAMETERS ('add stopword …') auf einen bestehenden Index übertragen. */
    private void addToIndex(List<StopEntry>[] words) {
        if (mode != Mode.OWN || current == null || !"STOPLIST".equals(current.prefClass) || isDirty()) return;
        final boolean multi = StoplistSpec.isMulti(current.object);
        final String stoplist = current.name;
        ctx().run("Indizes laden", () -> new CtxStoplistDao(ctx().getSession()).targetIndexes(), indexes -> {
            if (indexes.isEmpty()) {
                FDialogs.info(view, "Zu Index hinzufügen", "Es gibt keinen eigenen CONTEXT- oder CTXRULE-Index.");
                return;
            }
            List<String[]> targets = new ArrayList<>();
            for (String i : indexes) targets.add(new String[]{i, i});
            AddToIndexDialog d = new AddToIndexDialog(SwingUtilities.getWindowAncestor(view), "Stoppwörter zu Index hinzufügen",
                    "Wirkt ohne Rebuild. Übertragen lassen sich so nur Stoppwörter – keine Klassen oder Themen.", targets,
                    "nur ausgewählte Wörter (" + words[0].size() + ")", !words[0].isEmpty(),
                    "alle Wörter der Stoplist " + stoplist + " (" + words[1].size() + ")",
                    (idx, sel) -> StoplistSpec.addToIndexStatements(idx, sel ? words[0] : words[1], multi));
            if (!d.showDialog()) return;
            final List<String> statements = d.getStatements();
            final String idx = d.getIndex();
            if (statements.isEmpty()) return;
            ctx().run("Stoppwörter zu " + idx + " hinzufügen", () -> new CtxStoplistDao(ctx().getSession()).addToIndex(statements),
                    n -> SqlLog.ok(n + " Stoppwort/Stoppwörter zu Index " + idx + " hinzugefügt (ohne Rebuild)."));
        });
    }

    /**
     * Sections per ALTER INDEX … PARAMETERS ('add zone|field|attr|stop section …') auf einen bestehenden Index übertragen.
     * Angeboten werden nur Indizes, deren Section Group mindestens eine der Arten erlaubt; was der Index schon hat,
     * wird übersprungen.
     */
    private void addSectionsToIndex(List<SectionEntry>[] entries) {
        if (mode != Mode.OWN || current == null || !"SECTION_GROUP".equals(current.prefClass) || isDirty()) return;
        final String group = current.name;
        ctx().run("Indizes laden", () -> {
            CtxSectionGroupDao d = new CtxSectionGroupDao(ctx().getSession());
            return new Object[]{d.targetIndexes(), d.indexSections()};
        }, r -> {
            @SuppressWarnings("unchecked") List<String[]> all = (List<String[]>) r[0];
            @SuppressWarnings("unchecked") Map<String, Set<String>> present = (Map<String, Set<String>>) r[1];
            Set<SectionEntry.Kind> kinds = EnumSet.noneOf(SectionEntry.Kind.class);
            for (SectionEntry e : entries[1]) if (e.kind.indexAddable) kinds.add(e.kind);
            final Map<String, String> groupTypeOf = new HashMap<>();
            List<String[]> targets = new ArrayList<>();
            for (String[] t : all) {
                Set<SectionEntry.Kind> ok = EnumSet.noneOf(SectionEntry.Kind.class);
                ok.addAll(sectEditor.allowedFor(t[1]));
                ok.retainAll(kinds);
                if (ok.isEmpty()) continue;
                groupTypeOf.put(t[0], t[1]);
                targets.add(new String[]{t[0], t[0] + "   (" + t[1] + ")"});
            }
            if (targets.isEmpty()) {
                FDialogs.info(view, "Zu Index hinzufügen", "Kein eigener CONTEXT-Index hat eine Section Group, die diese Section-Arten erlaubt.");
                return;
            }
            AddToIndexDialog d = new AddToIndexDialog(SwingUtilities.getWindowAncestor(view), "Sections zu Index hinzufügen",
                    "Wirkt ohne Rebuild, nur für neu indizierte bzw. synchronisierte Dokumente. Möglich für Zone, Feld, Attribut und Stop.",
                    targets, "nur ausgewählte Sections (" + entries[0].size() + ")", !entries[0].isEmpty(),
                    "alle Sections von " + group + " (" + entries[1].size() + ")",
                    (idx, sel) -> SectionGroupSpec.addToIndexStatements(idx, sel ? entries[0] : entries[1],
                            sectEditor.allowedFor(groupTypeOf.get(idx)), present.get(idx)));
            if (!d.showDialog()) return;
            final List<String> statements = d.getStatements();
            final String idx = d.getIndex();
            if (statements.isEmpty()) {
                FDialogs.info(view, "Zu Index hinzufügen", "Nichts zu tun – alle passenden Sections hat " + idx + " schon.");
                return;
            }
            ctx().run("Sections zu " + idx + " hinzufügen", () -> new CtxSectionGroupDao(ctx().getSession()).addToIndex(statements),
                    n -> SqlLog.ok(n + " Section(s) zu Index " + idx + " hinzugefügt (ohne Rebuild)."));
        });
    }

    /**
     * Neue Sprachen per ALTER INDEX … PARAMETERS ('ADD SUB_LEXER …') auf einen bestehenden MULTI_LEXER-Index übertragen.
     * Sprachen, die der Index schon hat, werden übersprungen – ändern geht dort nur per Rebuild.
     */
    private void addSubLexersToIndex(List<SubLexerEntry>[] entries) {
        if (mode != Mode.OWN || current == null || !isMulti(current.prefClass, current.object) || isDirty()) return;
        final String lexer = current.name;
        ctx().run("Indizes laden", () -> new Object[]{dao().multiLexerIndexes(), dao().indexSubLexerLanguages()}, r -> {
            @SuppressWarnings("unchecked") List<String[]> idx = (List<String[]>) r[0];
            @SuppressWarnings("unchecked") Map<String, Set<String>> present = (Map<String, Set<String>>) r[1];
            if (idx.isEmpty()) {
                FDialogs.info(view, "Zu Index hinzufügen", "Es gibt keinen eigenen CONTEXT-Index mit MULTI_LEXER.");
                return;
            }
            List<String[]> targets = new ArrayList<>();
            for (String[] i : idx) targets.add(new String[]{i[0], i[0] + (i[1] == null ? "" : "   (Sprachspalte " + i[1] + ")")});
            AddToIndexDialog d = new AddToIndexDialog(SwingUtilities.getWindowAncestor(view), "Sub-Lexer zu Index hinzufügen",
                    "Wirkt ohne Rebuild, blockiert kurz die Synchronisation. Nur neue Sprachen – bestehende ändern geht nur per Rebuild.",
                    targets, "nur ausgewählte Sprachen (" + entries[0].size() + ")", !entries[0].isEmpty(),
                    "alle Sprachen von " + lexer + " (" + entries[1].size() + ")",
                    (i, sel) -> MultiLexerSpec.addToIndexStatements(i, sel ? entries[0] : entries[1], present.get(i)));
            if (!d.showDialog()) return;
            final List<String> statements = d.getStatements();
            final String target = d.getIndex();
            if (statements.isEmpty()) {
                FDialogs.info(view, "Zu Index hinzufügen", "Nichts zu tun – " + target + " hat alle diese Sprachen schon.");
                return;
            }
            ctx().run("Sub-Lexer zu " + target + " hinzufügen", () -> dao().alterIndex(statements),
                    n -> SqlLog.ok(n + " Sub-Lexer zu Index " + target + " hinzugefügt (ohne Rebuild)."));
        });
    }

    // ================================================================== Vorlagen (Stufe C2)

    /** Liest die Vorlagen aus ~/.ctxstudio/templates (installiert beim ersten Mal die Werksvorlagen). */
    private void loadTemplates() {
        try {
            TemplateStore.Listing l = templateStore.list();
            templates = l.templates;
            for (String pr : l.problems) SqlLog.warn("Vorlage nicht lesbar – " + pr);
        } catch (Exception e) {
            templates = new ArrayList<>();
            SqlLog.error("Vorlagen laden: " + e.getMessage(), e);
        }
    }

    private void reloadTemplates(String selectKey) {
        loadTemplates();
        rebuildTree();
        if (selectKey != null) select(selectKey);
    }

    private void openTemplate(Template t) {
        mode = Mode.TEMPLATE;
        current = null;
        draftName = null;
        currentTemplate = t;
        ((CardLayout) editorCards.getLayout()).show(editorCards, "tmpl");
        templateView.show(t);
        tabs.setSelectedIndex(0);
        updateState();
    }

    /** Häufigstes Präfix der eigenen Einträge (z. B. „CD_“), sonst „MEIN_“. */
    private String suggestedPrefix() {
        Map<String, Integer> n = new HashMap<>();
        for (CtxPreference p : catalog) {
            if (!isOwn(p)) continue;
            int us = p.name.indexOf('_');
            if (us > 0 && us < p.name.length() - 1) n.merge(p.name.substring(0, us + 1), 1, Integer::sum);
        }
        String best = "MEIN_";
        int max = 0;
        for (Map.Entry<String, Integer> e : n.entrySet()) if (e.getValue() > max) { max = e.getValue(); best = e.getKey(); }
        return best;
    }

    private boolean existsIn(CtxSession s, TemplateEntry e, String name) throws Exception {
        if (e.isStoplist()) return new CtxStoplistDao(s).exists(name);
        if (e.isSectionGroup()) return new CtxSectionGroupDao(s).exists(name);
        return new CtxPreferenceDao(s).exists(name);
    }

    /** Vorlage anwenden – alles oder nichts: scheitert ein Eintrag, werden die schon angelegten wieder entfernt. */
    private void applyTemplate(Template t) {
        if (!ctx().isConnected() || !confirmDiscard()) return;
        TemplateApplyDialog d = new TemplateApplyDialog(SwingUtilities.getWindowAncestor(view), t, suggestedPrefix(),
                this::ownNamesInNamespace);
        if (!d.showDialog()) return;
        final String prefix = d.getPrefix();
        final boolean wizard = d.openWizard();
        final List<TemplateEntry> order = t.creationOrder();
        ctx().run("Vorlage " + t.name + " anwenden", () -> {
            CtxSession s = ctx().getSession();
            for (TemplateEntry e : order) {
                if (existsIn(s, e, e.resolve(prefix))) throw new IllegalStateException(e.resolve(prefix) + " gibt es schon.");
            }
            CtxPreferenceDao dao = new CtxPreferenceDao(s);
            List<TemplateEntry> done = new ArrayList<>();
            for (TemplateEntry e : order) {
                try {
                    dao.execute(e.createScript(prefix));
                    done.add(e);
                } catch (Exception ex) {
                    // auch den halb angelegten Eintrag wegräumen, dann die fertigen in umgekehrter Reihenfolge
                    done.add(e);
                    Collections.reverse(done);
                    for (TemplateEntry x : done) {
                        try {
                            dao.execute(x.dropScript(prefix));
                        } catch (Exception ignore) {
                            // war nicht (vollständig) angelegt
                        }
                    }
                    throw new IllegalStateException(e.resolve(prefix) + ": " + ex.getMessage()
                            + "\nAlle schon angelegten Einträge der Vorlage wurden wieder entfernt.", ex);
                }
            }
            return done.size();
        }, n -> {
            SqlLog.ok("Vorlage „" + t.name + "“ angewendet: " + n + (n == 1 ? " Eintrag" : " Einträge") + " mit Präfix " + prefix + " angelegt.");
            TemplateEntry first = order.get(order.size() - 1);
            CtxPreference k = new CtxPreference();
            k.owner = user();
            k.name = first.resolve(prefix);
            k.prefClass = first.prefClass;
            mode = Mode.NONE;
            currentTemplate = null;
            catalogFilter.setText("");   // sonst bleibt der neue Eintrag hinter einem Filter verborgen
            loadAll(key(k));
            if (wizard && indexModule != null) {
                navigator.accept("index");
                indexModule.createWithAll(t.wizardSelection(prefix, user()));
            }
        });
    }

    private Set<String> ownNamesInNamespace(String ns) {
        Set<String> s = new HashSet<>();
        for (CtxPreference p : catalog) if (isOwn(p) && namespace(p.prefClass).equals(ns)) s.add(p.name.toUpperCase(Locale.ROOT));
        return s;
    }

    private void renameTemplate(Template t) {
        String n = FDialogs.input(view, "Vorlage umbenennen", "Neuer Name:", t.name);
        if (n == null || n.trim().isEmpty() || n.trim().equals(t.name)) return;
        try {
            t.builtin = false;
            templateStore.rename(t, n.trim());
            SqlLog.ok("Vorlage umbenannt in „" + t.name + "“ (" + t.file.getName() + ").");
            reloadTemplates(key(t));
        } catch (Exception e) {
            FDialogs.error(view, "Vorlage umbenennen", e);
        }
    }

    private void deleteTemplate(Template t) {
        if (!FDialogs.confirm(view, "Vorlage löschen", "Vorlage „" + t.name + "“ löschen?\n" + (t.file == null ? "" : t.file.getAbsolutePath())
                + (t.builtin ? "\nWerksvorlagen lassen sich später wiederherstellen." : ""), "Löschen", true)) return;
        try {
            templateStore.delete(t);
            SqlLog.ok("Vorlage „" + t.name + "“ gelöscht.");
            showNone("Vorlage gelöscht.");
            reloadTemplates(null);
        } catch (Exception e) {
            FDialogs.error(view, "Vorlage löschen", e);
        }
    }

    private void openTemplateFolder() {
        try {
            templateStore.ensure();
            Desktop.getDesktop().open(templateStore.dir());
        } catch (Exception e) {
            FDialogs.info(view, "Vorlagenordner", "Der Ordner liegt unter\n" + templateStore.dir().getAbsolutePath());
        }
    }

    private void restoreBuiltinTemplates() {
        if (!FDialogs.confirm(view, "Werksvorlagen wiederherstellen", "Die mitgelieferten Vorlagen neu schreiben?\n"
                + "Geänderte Werksvorlagen werden überschrieben, eigene Vorlagen bleiben unberührt.", "Wiederherstellen", false)) return;
        try {
            int n = templateStore.restoreBuiltins();
            SqlLog.ok(n + " Werksvorlagen wiederhergestellt.");
            reloadTemplates(selectedKey());
        } catch (Exception e) {
            FDialogs.error(view, "Werksvorlagen wiederherstellen", e);
        }
    }

    /** Den offenen Eintrag (eigen oder CTXSYS) als Vorlage speichern; ein MULTI_LEXER nimmt auf Wunsch seine Sub-Lexer mit. */
    private void saveAsTemplate() {
        if (current == null || isDirty() || (mode != Mode.OWN && mode != Mode.SYSTEM)) return;
        final CtxPreference p = current;
        final Object snap = editorFor(p.prefClass, p.object).snapshot();
        final List<String> subs = new ArrayList<>();
        if (isMulti(p.prefClass, p.object) && isOwn(p)) {
            @SuppressWarnings("unchecked") List<SubLexerEntry> l = (List<SubLexerEntry>) snap;
            for (SubLexerEntry e : MultiLexerSpec.sorted(l)) if (!subs.contains(e.subLexer)) subs.add(e.subLexer);
        }
        SaveTemplateDialog d = new SaveTemplateDialog(SwingUtilities.getWindowAncestor(view), p.name,
                label(p.prefClass) + " " + p.name, subs);
        if (!d.showDialog()) return;
        if (d.getTemplateName().isEmpty()) {
            FDialogs.error(view, "Als Vorlage speichern", "Bitte einen Vorlagennamen angeben.");
            return;
        }
        final boolean withSubs = d.includeSubLexers();
        final String tplName = d.getTemplateName();
        final String tplDescription = d.getDescription();
        // Namen in der Vorlage jetzt (EDT) bilden – der Hintergrund-Thread liest keine Dialogfelder
        final Map<String, String> names = new HashMap<>();
        names.put(p.name, d.templateName(p.name));
        for (String sl : subs) names.put(sl, d.templateName(sl));
        final Map<String, String> subObjects = new HashMap<>();
        for (CtxPreference c : catalog) if (isOwn(c) && "LEXER".equals(c.prefClass)) subObjects.put(c.name, c.object);
        ctx().run("Vorlage zusammenstellen", () -> {
            Template t = new Template();
            t.name = tplName;
            t.description = tplDescription;
            t.created = java.time.LocalDateTime.now().withNano(0).toString();
            if (withSubs) {
                CtxPreferenceDao dao = dao();
                for (String sl : subs) {
                    TemplateEntry e = new TemplateEntry();
                    e.name = names.get(sl);
                    e.prefClass = "LEXER";
                    e.object = subObjects.get(sl);
                    if (e.object == null) throw new IllegalStateException("Sub-Lexer " + sl + " ist kein eigener Lexer.");
                    e.attributes.putAll(metadataValues("LEXER", e.object, dao.values(p.owner, sl)));
                    t.entries.add(e);
                }
            }
            t.entries.add(entryFrom(p, snap, names, withSubs));
            templateStore.save(t);
            return t;
        }, t -> {
            SqlLog.ok("Vorlage „" + t.name + "“ gespeichert: " + t.file.getAbsolutePath());
            catalogFilter.setText("");
            reloadTemplates(key(t));
        });
    }

    /** Nur Attribute aus den Metadaten, Werte in Editor-Form (z. B. YES → TRUE) – interne Werte setzt Oracle selbst. */
    private Map<String, String> metadataValues(String cls, String object, Map<String, String> raw) {
        Map<String, String> m = new LinkedHashMap<>();
        List<CtxObjectAttribute> meta = attributes == null ? null : attributes.get(cls + "." + object);
        if (meta == null) return m;
        for (CtxObjectAttribute a : meta) {
            String v = raw.get(a.name);
            if (v != null) m.put(a.name, a.normalize(v));
        }
        return m;
    }

    @SuppressWarnings("unchecked")
    private TemplateEntry entryFrom(CtxPreference p, Object snap, Map<String, String> names, boolean withSubs) {
        TemplateEntry e = new TemplateEntry();
        e.name = names.get(p.name);
        e.prefClass = p.prefClass;
        e.object = p.object;
        if ("STOPLIST".equals(p.prefClass)) {
            e.stopwords.addAll((List<StopEntry>) snap);
        } else if ("SECTION_GROUP".equals(p.prefClass)) {
            for (SectionEntry s : (List<SectionEntry>) snap) {
                // interne Sections der CTXSYS-Vorlagen lassen sich nicht nachbilden
                boolean nameOk = s.kind == SectionEntry.Kind.STOP || SectionEntry.isValidName(s.name);
                if (s.kind != SectionEntry.Kind.OTHER && nameOk) e.sections.add(s.withoutId());
            }
        } else if (isMulti(p.prefClass, p.object)) {
            for (SubLexerEntry s : (List<SubLexerEntry>) snap) {
                String ref = withSubs && names.containsKey(s.subLexer) ? names.get(s.subLexer) : s.subLexer;
                e.subLexers.add(new SubLexerEntry(s.language, s.altValue, ref, s.languageDependent));
            }
        } else {
            e.attributes.putAll((Map<String, String>) snap);
        }
        return e;
    }

    // ================================================================== Test-Werkbank

    /** Lexer-Entwurf für die Werkbank: {Objekt, Werte} bzw. {MULTI_LEXER, Sub-Lexer}; sonst null. */
    private Object[] lexerDraft() {
        if (!"LEXER".equals(currentClass()) || mode == Mode.NONE) return null;
        if (isMulti(currentClass(), currentObject())) return new Object[]{MultiLexerSpec.OBJECT, multiEditor.entries()};
        return new Object[]{currentObject(), prefEditor.values()};
    }

    /** Stoplist-Entwurf für die Werkbank: {Typ, Einträge}, wenn eine Stoplist bearbeitet wird; sonst null. */
    private Object[] stoplistDraft() {
        if (!"STOPLIST".equals(currentClass()) || mode == Mode.NONE) return null;
        return stopEditor.draft();
    }

    private void refreshWorkbench() {
        List<String> lexers = new ArrayList<>();
        List<String> stoplists = new ArrayList<>();
        for (CtxPreference p : catalog) {
            if ("LEXER".equals(p.prefClass)) lexers.add(p.qualified());
            if ("STOPLIST".equals(p.prefClass)) stoplists.add(p.qualified());
        }
        boolean dirty = mode == Mode.NEW || isDirty();
        boolean lexDraft = "LEXER".equals(currentClass()) && dirty;
        boolean stopDraft = "STOPLIST".equals(currentClass()) && dirty;
        workbench.setChoices(lexers, stoplists, lexDraft, stopDraft);
        if (lexDraft) workbench.preselectLexer(TokenWorkbench.DRAFT);
        else if (current != null && "LEXER".equals(current.prefClass)) workbench.preselectLexer(current.qualified());
        if (stopDraft) workbench.preselectStoplist(TokenWorkbench.DRAFT);
        else if (current != null && "STOPLIST".equals(current.prefClass)) workbench.preselectStoplist(current.qualified());
        // Sprachen des MULTI_LEXER im Editor für Sprachauswahl und Sprachvergleich
        List<String[]> langs = new ArrayList<>();
        if (mode != Mode.NONE && isMulti(currentClass(), currentObject())) {
            for (SubLexerEntry e : MultiLexerSpec.sorted(multiEditor.entries())) langs.add(new String[]{e.language, e.subLexer});
        }
        workbench.setLanguages(langs);
    }

    // ================================================================== Modul

    @Override public String getId() { return "prefs"; }
    @Override public String getTitle() { return "Preferences"; }
    @Override public FIcon getGlyph() { return FGlyph.PREFERENCES; }
    @Override public JComponent getView() { return view; }

    @Override
    public void sessionChanged(CtxSession s) {
        attributes = null;
        loading = false;
        catalog = new ArrayList<>();
        objects = new ArrayList<>();
        rebuildTree();
        showNone(s == null ? "Bitte zuerst verbinden." : "Lade Katalog …");
        catalogInfo.setText(s == null ? "Nicht verbunden." : "Lade …");
        if (s != null) loadAll(null);
    }

    @Override
    public void shown() {
        if (ctx().isConnected() && catalog.isEmpty()) loadAll(null);
    }

    // ================================================================== Darstellung

    /** Klassenknoten im Katalog. */
    private static final class ClassNode {
        final String cls;
        int own;
        int system;

        ClassNode(String cls) { this.cls = cls; }

        @Override public String toString() { return label(cls); }
    }

    /** Knoten „Vorlagen“ im Katalog. */
    private static final class TemplatesNode {
        int count;

        @Override public String toString() { return "Vorlagen"; }
    }

    private final class CatalogRenderer extends DefaultTreeCellRenderer {
        CatalogRenderer() {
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
            if (u instanceof ClassNode) {
                ClassNode c = (ClassNode) u;
                setText("<html><b>" + label(c.cls) + "</b> <font color='#5C6B7A'>" + c.own + (c.system > 0 ? " + " + c.system : "") + "</font></html>");
                setIcon(FGlyph.PREFERENCES.asSwingIcon(16));
            } else if (u instanceof TemplatesNode) {
                setText("<html><b>Vorlagen</b> <font color='#5C6B7A'>" + ((TemplatesNode) u).count + "</font></html>");
                setIcon(FGlyph.SCRIPT.asSwingIcon(16));
            } else if (u instanceof Template) {
                Template tp = (Template) u;
                setText("<html><font color='" + (sel ? "#FFFFFF" : "#E6EEF5") + "'>" + tp.name + "</font> <font color='#5C6B7A'>"
                        + (tp.builtin ? "Werk · " : "") + tp.entries.size() + "</font></html>");
                setIcon(FGlyph.SCRIPT.asSwingIcon(14));
            } else if (u instanceof CtxPreference) {
                CtxPreference p = (CtxPreference) u;
                boolean mine = isOwn(p);
                String nameColor = sel ? "#FFFFFF" : mine ? "#E6EEF5" : "#8A9AAA";
                setText("<html><font color='" + nameColor + "'>" + p.name + "</font> <font color='#5C6B7A'>"
                        + (mine ? "" : "CTXSYS · ") + p.object + "</font></html>");
                setIcon((mine ? FGlyph.GEAR : FGlyph.DATABASE).asSwingIcon(14));
            }
            return this;
        }
    }
}
