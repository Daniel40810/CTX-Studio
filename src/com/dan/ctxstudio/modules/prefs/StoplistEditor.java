package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.dal.CtxStoplistDao;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.CtxPreference;
import com.dan.ctxstudio.model.StopEntry;
import com.dan.ctxstudio.model.StoplistSpec;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Editor für Stoplists (Stufe B1): Wörter, Klassen und – bei BASIC_STOPLIST – Themen.
 * Änderungen sammeln sich als Entwurf; „Zu Index hinzufügen“ überträgt Stoppwörter per ALTER INDEX.
 */
class StoplistEditor extends CatalogEditor {

    private static final String[] DEFAULT_LANGUAGES = {"ALL", "GERMAN", "ENGLISH", "DANISH", "DUTCH", "FINNISH", "FRENCH",
            "ITALIAN", "NORWEGIAN", "PORTUGUESE", "SPANISH", "SWEDISH"};

    private final JPanel view = new JPanel(new BorderLayout(0, 8));
    private final FTextField filter = new FTextField("", 14);
    private final FButton addBtn = new FButton("Hinzufügen …", FGlyph.PLUS, FButtonVariant.GHOST);
    private final FButton removeBtn = new FButton("", FGlyph.TRASH, FButtonVariant.GHOST);
    private final FButton toIndexBtn = new FButton("Zu Index …", FGlyph.INDEX, FButtonVariant.GHOST);
    private final JTabbedPane tabs = FTabbedPaneUI.create();
    private final FRowTableModel wordModel = new FRowTableModel("Wort", "Status");
    private final FRowTableModel classModel = new FRowTableModel("Klasse", "Muster", "Status");
    private final FRowTableModel themeModel = new FRowTableModel("Thema", "Status");
    private final FTable wordTable = new FTable(wordModel);
    private final FTable classTable = new FTable(classModel);
    private final FTable themeTable = new FTable(themeModel);
    private final JComponent themeTab;
    private final JLabel empty = FLabel.dim(" ");

    private String type = StoplistSpec.BASIC;
    private boolean editable;
    private List<StopEntry> original = new ArrayList<>();
    private final LinkedHashSet<StopEntry> current = new LinkedHashSet<>();
    private final List<StopEntry> shownWords = new ArrayList<>();
    private final List<StopEntry> shownClasses = new ArrayList<>();
    private final List<StopEntry> shownThemes = new ArrayList<>();
    private Consumer<List<StopEntry>[]> onAddToIndex;

    StoplistEditor(Runnable onChange) {
        super(onChange);
        view.setOpaque(false);
        filter.setPlaceholder("Einträge filtern");
        filter.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refreshTables(); }
            @Override public void removeUpdate(DocumentEvent e) { refreshTables(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        addBtn.addActionListener(e -> addEntries());
        removeBtn.addActionListener(e -> removeSelected());
        toIndexBtn.addActionListener(e -> {
            if (onAddToIndex != null) {
                @SuppressWarnings("unchecked") List<StopEntry>[] sel = new List[]{selectedWords(), words()};
                onAddToIndex.accept(sel);
            }
        });
        removeBtn.setToolTipText("Ausgewählte Einträge entfernen");
        toIndexBtn.setToolTipText("Stoppwörter ohne Rebuild in einen bestehenden Index übernehmen (ALTER INDEX … PARAMETERS)");
        FToolbar tb = new FToolbar();
        tb.add(addBtn);
        tb.add(removeBtn);
        tb.separator();
        tb.add(toIndexBtn);
        JPanel top = new JPanel(new BorderLayout(10, 0));
        top.setOpaque(false);
        // Werkzeugleiste behält ihre Breite, der Filter nimmt den Rest (und gibt als Erstes nach)
        top.add(tb, BorderLayout.WEST);
        filter.setPreferredSize(new Dimension(150, filter.getPreferredSize().height));
        JPanel filterBox = new JPanel(new GridBagLayout());
        filterBox.setOpaque(false);
        GridBagConstraints gc = new GridBagConstraints();
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.weightx = 1;
        filterBox.add(filter, gc);
        top.add(filterBox, BorderLayout.CENTER);
        view.add(top, BorderLayout.NORTH);

        for (FTable t : new FTable[]{wordTable, classTable, themeTable}) {
            t.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
            t.getSelectionModel().addListSelectionListener(e -> updateButtons());
        }
        tabs.addTab("Wörter", wordTable.wrap());
        tabs.addTab("Klassen", classTable.wrap());
        themeTab = themeTable.wrap();
        tabs.addTab("Themen", themeTab);
        tabs.addChangeListener(e -> updateButtons());
        view.add(tabs, BorderLayout.CENTER);
        view.add(empty, BorderLayout.SOUTH);
    }

    /** Rückruf für „Zu Index hinzufügen“: {ausgewählte Wörter, alle Wörter}. */
    void setOnAddToIndex(Consumer<List<StopEntry>[]> c) {
        this.onAddToIndex = c;
    }

    boolean isMulti() { return StoplistSpec.isMulti(type); }

    @Override JComponent view() { return view; }

    @Override
    Object load(CtxSession s, CtxPreference p) throws Exception {
        return new CtxStoplistDao(s).entries(p.owner, p.name, p.object);
    }

    @Override
    @SuppressWarnings("unchecked")
    void show(CtxPreference p, Object data, boolean editable) {
        setContent(p.object, (List<StopEntry>) data, (List<StopEntry>) data, editable);
    }

    @Override
    @SuppressWarnings("unchecked")
    void startDraft(String prefClass, String object, Object copy) {
        List<StopEntry> entries = copy == null ? Collections.<StopEntry>emptyList() : (List<StopEntry>) copy;
        setContent(object, Collections.<StopEntry>emptyList(), entries, true);
    }

    private void setContent(String type, List<StopEntry> original, List<StopEntry> entries, boolean editable) {
        this.type = type == null ? StoplistSpec.BASIC : type;
        this.editable = editable;
        boolean multi = isMulti();
        this.original = new ArrayList<>(original);
        current.clear();
        for (StopEntry e : entries) {
            // Themen gibt es nur bei BASIC_STOPLIST; BASIC kennt keine Sprache
            if (multi && e.type == StopEntry.Type.THEME) continue;
            current.add(multi ? e : e.withoutLanguage());
        }
        wordModel.setColumns(multi ? new String[]{"Wort", "Sprache", "Status"} : new String[]{"Wort", "Status"});
        int themeIndex = tabs.indexOfComponent(themeTab);
        if (multi && themeIndex >= 0) tabs.removeTabAt(themeIndex);
        if (!multi && themeIndex < 0) tabs.addTab("Themen", themeTab);
        filter.setText("");
        refreshTables();
        tabs.setSelectedIndex(0);
    }

    @Override Object snapshot() { return new ArrayList<>(current); }

    @Override
    void clear(String message) {
        original = new ArrayList<>();
        current.clear();
        editable = false;
        refreshTables();
        empty.setText(message == null ? " " : message);
    }

    @Override int changeCount() { return StoplistSpec.changeCount(original, current); }

    @Override
    List<String> problems() {
        List<String> l = new ArrayList<>();
        for (StopEntry e : current) {
            if (original.contains(e)) continue;
            int bytes = e.text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            if (bytes > 64) l.add("„" + shorten(e.text) + "“ ist länger als 64 Byte");
            else if (e.type == StopEntry.Type.WORD && e.text.matches(".*\\s.*")) l.add("„" + shorten(e.text) + "“ enthält Leerzeichen – ein Stoppwort ist ein einzelnes Wort");
            else if (e.type == StopEntry.Type.CLASS && e.pattern == null && !"NUMBERS".equals(e.text)) l.add("Klasse " + e.text + " braucht ein Muster");
        }
        return l;
    }

    private static String shorten(String s) {
        return s.length() > 24 ? s.substring(0, 23) + "…" : s;
    }

    @Override String createScript(String name, String object) { return StoplistSpec.createScript(name, object, current); }

    @Override String updateScript(String name) { return StoplistSpec.updateScript(name, type, original, current); }

    @Override String dropScript(String name) { return StoplistSpec.dropScript(name); }

    @Override
    String summary() {
        int[] n = counts(current);
        Set<StopEntry> before = new HashSet<>(original);
        Set<StopEntry> now = new HashSet<>(current);
        int added = 0, removed = 0;
        for (StopEntry e : now) if (!before.contains(e)) added++;
        for (StopEntry e : before) if (!now.contains(e)) removed++;
        String s = n[0] + " Wörter  ·  " + n[1] + " Klassen" + (isMulti() ? "" : "  ·  " + n[2] + " Themen");
        if (added > 0 || removed > 0) s += "  ·  " + added + " neu, " + removed + " entfernt (ungespeichert)";
        return s;
    }

    @Override String ownNotice() {
        return "Indizes nutzen eine Kopie – neue Wörter per „Zu Index …“ übertragen.";
    }

    @Override String noun() { return "Stoplist"; }

    @Override boolean exists(CtxSession s, String name) throws Exception { return new CtxStoplistDao(s).exists(name); }

    /** Entwurf für die Werkbank: {Typ, Einträge}. */
    Object[] draft() { return new Object[]{type, new ArrayList<>(current)}; }

    private static int[] counts(Collection<StopEntry> c) {
        int[] n = new int[3];
        for (StopEntry e : c) n[e.type.ordinal()]++;
        return n;
    }

    // ------------------------------------------------------------------ Tabellen

    private void refreshTables() {
        String f = filter.getText().trim().toUpperCase(Locale.ROOT);
        Set<StopEntry> before = new HashSet<>(original);
        boolean multi = isMulti();
        shownWords.clear();
        shownClasses.clear();
        shownThemes.clear();
        List<Object[]> w = new ArrayList<>(), c = new ArrayList<>(), t = new ArrayList<>();
        List<StopEntry> sorted = new ArrayList<>(current);
        sorted.sort(Comparator.comparing((StopEntry e) -> e.language == null ? "" : e.language).thenComparing(e -> e.text.toUpperCase(Locale.ROOT)));
        for (StopEntry e : sorted) {
            if (!f.isEmpty() && !e.text.toUpperCase(Locale.ROOT).contains(f)
                    && (e.language == null || !e.language.contains(f)) && (e.pattern == null || !e.pattern.toUpperCase(Locale.ROOT).contains(f))) continue;
            String status = before.contains(e) ? "" : "neu";
            switch (e.type) {
                case CLASS:
                    shownClasses.add(e);
                    c.add(new Object[]{e.text, e.pattern == null ? "" : e.pattern, status});
                    break;
                case THEME:
                    shownThemes.add(e);
                    t.add(new Object[]{e.text, status});
                    break;
                default:
                    shownWords.add(e);
                    w.add(multi ? new Object[]{e.text, e.language == null ? "ALL" : e.language, status} : new Object[]{e.text, status});
            }
        }
        wordModel.setRows(w);
        classModel.setRows(c);
        themeModel.setRows(t);
        int[] n = counts(current);
        tabs.setTitleAt(0, "Wörter (" + n[0] + ")");
        tabs.setTitleAt(1, "Klassen (" + n[1] + ")");
        int ti = tabs.indexOfComponent(themeTab);
        if (ti >= 0) tabs.setTitleAt(ti, "Themen (" + n[2] + ")");
        empty.setText(current.isEmpty() ? (editable ? "Noch keine Einträge – mit „Hinzufügen …“ ergänzen." : "Keine Einträge.") : " ");
        updateButtons();
    }

    private void updateButtons() {
        addBtn.setEnabled(editable);
        removeBtn.setEnabled(editable && selectedTable().getSelectedRowCount() > 0);
        toIndexBtn.setEnabled(editable && changeCount() == 0 && !original.isEmpty() && !words().isEmpty());
    }

    private FTable selectedTable() {
        Component c = tabs.getSelectedComponent();
        if (c == themeTab) return themeTable;
        return tabs.getSelectedIndex() == 1 ? classTable : wordTable;
    }

    private List<StopEntry> shownFor(FTable t) {
        return t == themeTable ? shownThemes : t == classTable ? shownClasses : shownWords;
    }

    private List<StopEntry> words() {
        List<StopEntry> l = new ArrayList<>();
        for (StopEntry e : current) if (e.type == StopEntry.Type.WORD) l.add(e);
        return l;
    }

    private List<StopEntry> selectedWords() {
        List<StopEntry> l = new ArrayList<>();
        if (selectedTable() != wordTable) return l;
        for (int v : wordTable.getSelectedRows()) l.add(shownWords.get(wordTable.convertRowIndexToModel(v)));
        return l;
    }

    // ------------------------------------------------------------------ Aktionen

    private void addEntries() {
        if (!editable) return;
        Set<String> langs = new LinkedHashSet<>(Arrays.asList(DEFAULT_LANGUAGES));
        for (StopEntry e : current) if (e.language != null) langs.add(e.language);
        StopEntry.Type preset = selectedTable() == classTable ? StopEntry.Type.CLASS
                : selectedTable() == themeTable ? StopEntry.Type.THEME : StopEntry.Type.WORD;
        StopEntryDialog d = new StopEntryDialog(SwingUtilities.getWindowAncestor(view), isMulti(), new ArrayList<>(langs), preset);
        if (!d.showDialog()) return;
        int added = 0, dup = 0;
        for (StopEntry e : d.getEntries()) {
            if (current.add(e)) added++; else dup++;
        }
        refreshTables();
        if (dup > 0) empty.setText(added + " hinzugefügt, " + dup + " schon vorhanden.");
        onChange.run();
    }

    private void removeSelected() {
        if (!editable) return;
        FTable t = selectedTable();
        List<StopEntry> shown = shownFor(t);
        List<StopEntry> gone = new ArrayList<>();
        for (int v : t.getSelectedRows()) gone.add(shown.get(t.convertRowIndexToModel(v)));
        if (gone.isEmpty()) return;
        current.removeAll(gone);
        refreshTables();
        onChange.run();
    }
}
