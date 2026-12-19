package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.dal.CtxPreferenceDao;
import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.CtxPreference;
import com.dan.ctxstudio.model.MultiLexerSpec;
import com.dan.ctxstudio.model.SubLexerEntry;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;

/**
 * Editor für MULTI_LEXER (Stufe C1). Ein MULTI_LEXER hat keine eigenen Attribute, er besteht nur aus Sub-Lexern
 * je Sprache. Änderungen sammeln sich als Entwurf; „Zu Index …“ überträgt neue Sprachen per
 * ALTER INDEX … PARAMETERS ('ADD SUB_LEXER …') ohne Rebuild.
 */
class MultiLexerEditor extends CatalogEditor {

    private final JPanel view = new JPanel(new BorderLayout(0, 8));
    private final FButton addBtn = new FButton("Hinzufügen …", FGlyph.PLUS, FButtonVariant.GHOST);
    private final FButton editBtn = new FButton("", FGlyph.GEAR, FButtonVariant.GHOST);
    private final FButton removeBtn = new FButton("", FGlyph.TRASH, FButtonVariant.GHOST);
    private final FButton toIndexBtn = new FButton("Zu Index …", FGlyph.INDEX, FButtonVariant.GHOST);
    private final FRowTableModel model = new FRowTableModel("Sprache", "Sub-Lexer", "Alt.-Wert", "Sprachabh.", "Status");
    private final FTable table = new FTable(model);
    private final JLabel info = FLabel.dim("<html>DEFAULT greift, wenn die Sprachspalte leer ist oder keine Sprache passt. "
            + "Sub-Lexer müssen eigene Lexer sein.</html>");
    private final JLabel empty = FLabel.dim(" ");

    private List<String> languages = new ArrayList<>();
    private List<String> candidates = new ArrayList<>();
    private boolean editable;
    private List<SubLexerEntry> original = new ArrayList<>();
    private final LinkedHashSet<SubLexerEntry> current = new LinkedHashSet<>();
    private final List<SubLexerEntry> shown = new ArrayList<>();
    private Consumer<List<SubLexerEntry>[]> onAddToIndex;

    MultiLexerEditor(Runnable onChange) {
        super(onChange);
        view.setOpaque(false);
        addBtn.addActionListener(e -> add());
        editBtn.addActionListener(e -> edit());
        removeBtn.addActionListener(e -> remove());
        editBtn.setToolTipText("Ausgewählten Sub-Lexer bearbeiten (auch Doppelklick)");
        removeBtn.setToolTipText("Ausgewählte Sub-Lexer entfernen (DEFAULT bleibt immer)");
        toIndexBtn.addActionListener(e -> {
            if (onAddToIndex != null) {
                @SuppressWarnings("unchecked") List<SubLexerEntry>[] sel = new List[]{selected(), new ArrayList<>(current)};
                onAddToIndex.accept(sel);
            }
        });
        toIndexBtn.setToolTipText("Neue Sprachen ohne Rebuild in einen bestehenden MULTI_LEXER-Index übernehmen");
        FToolbar tb = new FToolbar();
        tb.add(addBtn);
        tb.add(editBtn);
        tb.add(removeBtn);
        tb.separator();
        tb.add(toIndexBtn);
        JPanel top = new JPanel(new BorderLayout(0, 4));
        top.setOpaque(false);
        top.add(tb, BorderLayout.NORTH);
        top.add(info, BorderLayout.SOUTH);
        view.add(top, BorderLayout.NORTH);
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        int[] widths = {90, 150, 80, 80, 70};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) edit();
            }
        });
        view.add(table.wrap(), BorderLayout.CENTER);
        view.add(empty, BorderLayout.SOUTH);
    }

    /** Sprachliste (V$NLS_VALID_VALUES) und eigene Lexer als mögliche Sub-Lexer. */
    void setChoices(List<String> languages, List<String> candidates) {
        if (languages != null) this.languages = languages;
        if (candidates != null) this.candidates = candidates;
    }

    void setOnAddToIndex(Consumer<List<SubLexerEntry>[]> c) {
        this.onAddToIndex = c;
    }

    /** Aktueller Inhalt – für den Werkbank-Entwurf. */
    List<SubLexerEntry> entries() {
        return new ArrayList<>(current);
    }

    @Override JComponent view() { return view; }

    @Override
    Object load(CtxSession s, CtxPreference p) throws Exception {
        return new CtxPreferenceDao(s).subLexers(p.owner, p.name);
    }

    @Override
    @SuppressWarnings("unchecked")
    void show(CtxPreference p, Object data, boolean editable) {
        setContent((List<SubLexerEntry>) data, (List<SubLexerEntry>) data, editable);
    }

    @Override
    @SuppressWarnings("unchecked")
    void startDraft(String prefClass, String object, Object copy) {
        setContent(Collections.<SubLexerEntry>emptyList(), copy == null ? Collections.<SubLexerEntry>emptyList() : (List<SubLexerEntry>) copy, true);
    }

    private void setContent(List<SubLexerEntry> original, List<SubLexerEntry> entries, boolean editable) {
        this.original = new ArrayList<>(original);
        this.editable = editable;
        current.clear();
        current.addAll(entries);
        refreshTable();
    }

    @Override Object snapshot() { return new ArrayList<>(current); }

    @Override
    void clear(String message) {
        original = new ArrayList<>();
        current.clear();
        editable = false;
        refreshTable();
        empty.setText(message == null ? " " : message);
    }

    @Override int changeCount() { return MultiLexerSpec.changeCount(original, current); }

    @Override
    List<String> problems() {
        List<String> l = new ArrayList<>();
        boolean hadDefault = false, hasDefault = false;
        for (SubLexerEntry e : original) hadDefault |= e.isDefault();
        for (SubLexerEntry e : current) hasDefault |= e.isDefault();
        if (hadDefault && !hasDefault) l.add("DEFAULT lässt sich nicht entfernen – den Sub-Lexer per Doppelklick austauschen");
        Set<String> langs = new HashSet<>(languages);
        Set<String> alts = new HashSet<>();
        Set<String> cand = new HashSet<>(candidates);
        Set<String> before = new HashSet<>();
        for (SubLexerEntry e : original) before.add(e.signature());
        for (SubLexerEntry e : current) {
            if (before.contains(e.signature())) continue;
            if (e.language.isEmpty()) { l.add("Sprache fehlt"); continue; }
            if (e.subLexer.isEmpty()) l.add(e.language + ": Sub-Lexer fehlt");
            else if (!cand.isEmpty() && !cand.contains(e.subLexer)) l.add(e.language + ": " + e.subLexer + " ist kein eigener Lexer (oder ein MULTI_LEXER)");
            if (e.isDefault() && e.altValue != null) l.add("DEFAULT darf keinen Alternativwert haben");
            if (e.isDefault() && !e.languageDependent) l.add("DEFAULT kann nicht sprachunabhängig sein");
            if (e.altValue != null) {
                String a = e.altValue.toUpperCase(Locale.ROOT);
                if (e.altValue.getBytes(StandardCharsets.UTF_8).length > 30) l.add(e.language + ": Alternativwert länger als 30 Byte");
                else if (langs.contains(a) || SubLexerEntry.DEFAULT.equals(a)) l.add(e.language + ": Alternativwert darf kein Sprachname sein");
                else if (!alts.add(a)) l.add(e.language + ": Alternativwert " + e.altValue + " ist doppelt");
            }
        }
        return l;
    }

    @Override String createScript(String name, String object) { return MultiLexerSpec.createScript(name, current); }

    @Override String updateScript(String name) { return MultiLexerSpec.updateScript(name, original, current); }

    @Override String dropScript(String name) { return MultiLexerSpec.dropScript(name); }

    @Override
    String summary() {
        boolean hasDefault = false;
        for (SubLexerEntry e : current) hasDefault |= e.isDefault();
        String s = current.size() + (current.size() == 1 ? " Sprache" : " Sprachen");
        if (!hasDefault) s += "  ·  DEFAULT fehlt noch – ohne ihn lässt sich kein Index anlegen";
        int n = changeCount();
        if (n > 0) s += "  ·  " + n + " Änderung(en) ungespeichert";
        return s;
    }

    @Override
    String ownNotice() {
        return "Indizes nutzen eine Kopie – neue Sprachen per „Zu Index …“, Änderungen nur per Rebuild.";
    }

    @Override String noun() { return "Preference"; }

    @Override boolean exists(CtxSession s, String name) throws Exception { return new CtxPreferenceDao(s).exists(name); }

    // ------------------------------------------------------------------ Tabelle

    private void refreshTable() {
        Map<String, SubLexerEntry> before = new HashMap<>();
        for (SubLexerEntry e : original) before.put(e.language, e);
        shown.clear();
        List<Object[]> rows = new ArrayList<>();
        for (SubLexerEntry e : MultiLexerSpec.sorted(current)) {
            SubLexerEntry old = before.get(e.language);
            String status = old == null ? "neu" : old.signature().equals(e.signature()) ? "" : "geändert";
            shown.add(e);
            rows.add(new Object[]{e.language, e.subLexer, e.altValue == null ? "" : e.altValue, e.languageDependent ? "ja" : "nein", status});
        }
        model.setRows(rows);
        empty.setText(current.isEmpty() ? (editable ? "Noch keine Sub-Lexer – mit „Hinzufügen …“ zuerst DEFAULT festlegen." : "Keine Sub-Lexer.") : " ");
        updateButtons();
    }

    private void updateButtons() {
        int n = table.getSelectedRowCount();
        addBtn.setEnabled(editable);
        editBtn.setEnabled(editable && n == 1);
        boolean onlyDefault = true;
        for (SubLexerEntry e : selected()) onlyDefault &= e.isDefault();
        removeBtn.setEnabled(editable && n > 0 && !onlyDefault);
        boolean addable = false;
        for (SubLexerEntry e : original) addable |= !e.isDefault();
        toIndexBtn.setEnabled(editable && changeCount() == 0 && addable);
    }

    private List<SubLexerEntry> selected() {
        List<SubLexerEntry> l = new ArrayList<>();
        for (int v : table.getSelectedRows()) l.add(shown.get(table.convertRowIndexToModel(v)));
        return l;
    }

    // ------------------------------------------------------------------ Aktionen

    private boolean hasDefault() {
        for (SubLexerEntry e : current) if (e.isDefault()) return true;
        return false;
    }

    private void add() {
        if (!editable) return;
        SubLexerDialog d = new SubLexerDialog(SwingUtilities.getWindowAncestor(view), languages, candidates, null, hasDefault());
        if (!d.showDialog()) return;
        SubLexerEntry e = d.getEntry();
        if (!current.add(e)) {
            empty.setText("Für " + e.language + " gibt es schon einen Sub-Lexer – per Doppelklick bearbeiten.");
            return;
        }
        refreshTable();
        onChange.run();
    }

    private void edit() {
        List<SubLexerEntry> sel = selected();
        if (!editable || sel.size() != 1) return;
        SubLexerDialog d = new SubLexerDialog(SwingUtilities.getWindowAncestor(view), languages, candidates, sel.get(0), true);
        if (!d.showDialog()) return;
        SubLexerEntry e = d.getEntry();
        current.remove(sel.get(0));
        current.add(e);
        refreshTable();
        onChange.run();
    }

    private void remove() {
        if (!editable) return;
        int skipped = 0;
        for (SubLexerEntry e : selected()) {
            if (e.isDefault()) { skipped++; continue; }
            current.remove(e);
        }
        refreshTable();
        if (skipped > 0) empty.setText("DEFAULT bleibt – Oracle erlaubt nur, ihn auszutauschen.");
        onChange.run();
    }
}
