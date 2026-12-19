package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.dal.CtxSectionGroupDao;
import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.CtxPreference;
import com.dan.ctxstudio.model.SectionEntry;
import com.dan.ctxstudio.model.SectionEntry.Kind;
import com.dan.ctxstudio.model.SectionGroupSpec;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Editor für Section Groups (Stufe B2): Tabelle der Sections, angeboten werden nur die Arten, die der Gruppentyp
 * laut CTX_OBJECT_ATTRIBUTES erlaubt. Änderungen sammeln sich als Entwurf; „Zu Index …“ überträgt Zone-, Feld-,
 * Attribut- und Stop-Sections per ALTER INDEX. Gruppen- und Section-Attribute (z. B. JSON_ENABLE, OPTIMIZED_FOR)
 * sind im Dictionary nicht lesbar und werden deshalb nicht bearbeitet.
 */
class SectionGroupEditor extends CatalogEditor {

    private final JPanel view = new JPanel(new BorderLayout(0, 8));
    private final FTextField filter = new FTextField("", 14);
    private final FButton addBtn = new FButton("Hinzufügen …", FGlyph.PLUS, FButtonVariant.GHOST);
    private final FButton removeBtn = new FButton("", FGlyph.TRASH, FButtonVariant.GHOST);
    private final FButton toIndexBtn = new FButton("Zu Index …", FGlyph.INDEX, FButtonVariant.GHOST);
    private final FRowTableModel model = new FRowTableModel("Art", "Name", "Tag", "Eigenschaft", "Status");
    private final FTable table = new FTable(model);
    private final JLabel allowedLabel = FLabel.dim(" ");
    private final JLabel empty = FLabel.dim(" ");

    private Map<String, Set<Kind>> allowedKinds = new HashMap<>();
    private String type = "BASIC_SECTION_GROUP";
    private boolean editable;
    private List<SectionEntry> original = new ArrayList<>();
    private final LinkedHashSet<SectionEntry> current = new LinkedHashSet<>();
    private final List<SectionEntry> shown = new ArrayList<>();
    private Consumer<List<SectionEntry>[]> onAddToIndex;
    private String draftNote;

    SectionGroupEditor(Runnable onChange) {
        super(onChange);
        view.setOpaque(false);
        filter.setPlaceholder("Sections filtern");
        filter.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refreshTable(); }
            @Override public void removeUpdate(DocumentEvent e) { refreshTable(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        addBtn.addActionListener(e -> addEntries());
        removeBtn.addActionListener(e -> removeSelected());
        removeBtn.setToolTipText("Ausgewählte Sections entfernen");
        toIndexBtn.addActionListener(e -> {
            if (onAddToIndex != null) {
                @SuppressWarnings("unchecked") List<SectionEntry>[] sel = new List[]{selected(), new ArrayList<>(current)};
                onAddToIndex.accept(sel);
            }
        });
        toIndexBtn.setToolTipText("Zone-, Feld-, Attribut- und Stop-Sections ohne Rebuild in einen bestehenden Index übernehmen");

        FToolbar tb = new FToolbar();
        tb.add(addBtn);
        tb.add(removeBtn);
        tb.separator();
        tb.add(toIndexBtn);
        JPanel bar = new JPanel(new BorderLayout(10, 0));
        bar.setOpaque(false);
        bar.add(tb, BorderLayout.WEST);
        filter.setPreferredSize(new Dimension(150, filter.getPreferredSize().height));
        JPanel filterBox = new JPanel(new GridBagLayout());
        filterBox.setOpaque(false);
        GridBagConstraints gc = new GridBagConstraints();
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.weightx = 1;
        filterBox.add(filter, gc);
        bar.add(filterBox, BorderLayout.CENTER);
        JPanel top = new JPanel(new BorderLayout(0, 4));
        top.setOpaque(false);
        top.add(bar, BorderLayout.NORTH);
        top.add(allowedLabel, BorderLayout.SOUTH);
        view.add(top, BorderLayout.NORTH);

        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        view.add(table.wrap(), BorderLayout.CENTER);
        view.add(empty, BorderLayout.SOUTH);
    }

    void setAllowedKinds(Map<String, Set<Kind>> m) {
        if (m != null) allowedKinds = m;
    }

    /** Rückruf für „Zu Index …“: {ausgewählte Sections, alle Sections}. */
    void setOnAddToIndex(Consumer<List<SectionEntry>[]> c) {
        this.onAddToIndex = c;
    }

    String type() { return type; }

    Set<Kind> allowed() {
        return allowedFor(type);
    }

    Set<Kind> allowedFor(String groupType) {
        Set<Kind> s = groupType == null ? null : allowedKinds.get(groupType);
        return s == null ? EnumSet.noneOf(Kind.class) : s;
    }

    @Override JComponent view() { return view; }

    @Override
    Object load(CtxSession s, CtxPreference p) throws Exception {
        return new CtxSectionGroupDao(s).sections(p.owner, p.name);
    }

    @Override
    @SuppressWarnings("unchecked")
    void show(CtxPreference p, Object data, boolean editable) {
        draftNote = null;
        setContent(p.object, (List<SectionEntry>) data, (List<SectionEntry>) data, editable);
    }

    @Override
    @SuppressWarnings("unchecked")
    void startDraft(String prefClass, String object, Object copy) {
        List<SectionEntry> entries = new ArrayList<>();
        int skipped = 0;
        if (copy != null) {
            for (SectionEntry e : (List<SectionEntry>) copy) {
                // interne Sections der CTXSYS-Vorlagen (z. B. CTXSYS.JSON_SEARCH_GROUPNUM*) lassen sich nicht nachbilden
                boolean nameOk = e.kind == Kind.STOP || SectionEntry.isValidName(e.name);
                if (e.kind == Kind.OTHER || !nameOk) { skipped++; continue; }
                entries.add(e.withoutId());
            }
        }
        draftNote = skipped > 0 ? skipped + " interne Section(s) der Vorlage nicht übernommen – so nicht nachbildbar." : null;
        setContent(object, Collections.<SectionEntry>emptyList(), entries, true);
    }

    private void setContent(String type, List<SectionEntry> original, List<SectionEntry> entries, boolean editable) {
        this.type = type == null ? "BASIC_SECTION_GROUP" : type;
        this.editable = editable;
        this.original = new ArrayList<>(original);
        current.clear();
        current.addAll(entries);
        List<String> labels = new ArrayList<>();
        for (Kind k : allowed()) labels.add(k.label);
        allowedLabel.setText(labels.isEmpty() ? "Für diesen Gruppentyp sind keine Sections vorgesehen."
                : "Erlaubt: " + String.join(" · ", labels));
        allowedLabel.setToolTipText(labels.isEmpty() ? null : "Erlaubt in " + this.type + ": " + String.join(", ", labels)
                + " – laut CTX_OBJECT_ATTRIBUTES");
        filter.setText("");
        refreshTable();
    }

    @Override Object snapshot() { return new ArrayList<>(current); }

    @Override
    void clear(String message) {
        original = new ArrayList<>();
        current.clear();
        editable = false;
        draftNote = null;
        allowedLabel.setText(" ");
        refreshTable();
        empty.setText(message == null ? " " : message);
    }

    @Override int changeCount() { return SectionGroupSpec.changeCount(original, current); }

    @Override
    List<String> problems() {
        List<String> l = new ArrayList<>();
        Set<String> before = SectionGroupSpec.signatures(original);
        Set<Kind> allowed = allowed();
        for (SectionEntry e : current) {
            if (before.contains(e.signature())) continue;
            String who = e.name != null ? e.name : e.tag != null ? "<" + e.tag + ">" : e.kind.label;
            if (!allowed.contains(e.kind)) { l.add(e.kind.label + " ist in " + type + " nicht erlaubt"); continue; }
            if (e.kind != Kind.STOP && !SectionEntry.isValidName(e.name)) {
                l.add("Name " + (e.name == null ? "fehlt" : "„" + e.name + "“ ungültig") + " (Buchstabe, dann A–Z, 0–9, _)");
                continue;
            }
            if (e.kind == Kind.SPECIAL) {
                if (!Arrays.asList(SectionEntry.SPECIAL_NAMES).contains(e.name)) l.add(who + ": Spezial-Sections heißen SENTENCE oder PARAGRAPH");
                continue;
            }
            if (e.tag == null) { l.add(who + ": Tag fehlt"); continue; }
            if (e.tag.matches(".*\\s.*")) l.add(who + ": Tag enthält Leerzeichen");
            else if (e.tag.getBytes(StandardCharsets.UTF_8).length > 64) l.add(who + ": Tag ist länger als 64 Byte");
            else if (e.kind == Kind.ATTR && !e.tag.matches("[^@]+@[^@]+")) l.add(who + ": Attribut-Tag braucht die Form element@attribut");
        }
        return l;
    }

    @Override String createScript(String name, String object) { return SectionGroupSpec.createScript(name, object, current); }

    @Override String updateScript(String name) { return SectionGroupSpec.updateScript(name, original, current); }

    @Override String dropScript(String name) { return SectionGroupSpec.dropScript(name); }

    @Override
    String summary() {
        Map<Kind, Integer> n = new EnumMap<>(Kind.class);
        for (SectionEntry e : current) n.merge(e.kind, 1, Integer::sum);
        List<String> parts = new ArrayList<>();
        for (Map.Entry<Kind, Integer> x : n.entrySet()) parts.add(x.getValue() + " " + x.getKey().label);
        String s = current.isEmpty() ? "Keine Sections" : current.size() + " Sections: " + String.join(", ", parts);
        Set<String> before = SectionGroupSpec.signatures(original);
        Set<String> now = SectionGroupSpec.signatures(current);
        int added = 0, removed = 0;
        for (String x : now) if (!before.contains(x)) added++;
        for (String x : before) if (!now.contains(x)) removed++;
        if (added > 0 || removed > 0) s += "  ·  " + added + " neu, " + removed + " entfernt (ungespeichert)";
        return s;
    }

    @Override
    String ownNotice() {
        if (SectionGroupSpec.PATH.equals(type)) return "Gruppen-Attribute (JSON_ENABLE …) sind nicht lesbar – hier nur Sections.";
        return "Indizes nutzen eine Kopie – Zone/Feld/Attribut/Stop per „Zu Index …“ übertragen.";
    }

    @Override String noun() { return "Section Group"; }

    @Override boolean exists(CtxSession s, String name) throws Exception { return new CtxSectionGroupDao(s).exists(name); }

    // ------------------------------------------------------------------ Tabelle

    private void refreshTable() {
        String f = filter.getText().trim().toUpperCase(Locale.ROOT);
        Set<String> before = SectionGroupSpec.signatures(original);
        Set<String> beforeKeys = new HashSet<>();
        for (SectionEntry e : original) beforeKeys.add(e.key());
        shown.clear();
        List<Object[]> rows = new ArrayList<>();
        List<SectionEntry> sorted = new ArrayList<>(current);
        sorted.sort(Comparator.comparing((SectionEntry e) -> e.kind.ordinal())
                .thenComparing(e -> e.id == null ? Integer.MAX_VALUE : e.id)
                .thenComparing(SectionEntry::key));
        for (SectionEntry e : sorted) {
            String hay = (e.kind.label + " " + (e.name == null ? "" : e.name) + " " + (e.tag == null ? "" : e.tag) + " " + e.properties())
                    .toUpperCase(Locale.ROOT);
            if (!f.isEmpty() && !hay.contains(f)) continue;
            String status = before.contains(e.signature()) ? "" : beforeKeys.contains(e.key()) ? "geändert" : "neu";
            shown.add(e);
            rows.add(new Object[]{e.kind.label, e.name == null ? "" : e.name, e.tag == null ? "" : e.tag, e.properties(), status});
        }
        model.setRows(rows);
        if (draftNote != null) empty.setText(draftNote);
        else if (current.isEmpty()) empty.setText(editable ? (allowed().isEmpty() ? "Dieser Gruppentyp hat keine Sections."
                : "Noch keine Sections – mit „Hinzufügen …“ ergänzen.") : "Keine Sections.");
        else empty.setText(" ");
        updateButtons();
    }

    private void updateButtons() {
        addBtn.setEnabled(editable && !allowed().isEmpty());
        removeBtn.setEnabled(editable && table.getSelectedRowCount() > 0);
        boolean addable = false;
        for (SectionEntry e : original) addable |= e.kind.indexAddable;
        toIndexBtn.setEnabled(editable && changeCount() == 0 && addable);
    }

    private List<SectionEntry> selected() {
        List<SectionEntry> l = new ArrayList<>();
        for (int v : table.getSelectedRows()) l.add(shown.get(table.convertRowIndexToModel(v)));
        return l;
    }

    // ------------------------------------------------------------------ Aktionen

    private void addEntries() {
        if (!editable || allowed().isEmpty()) return;
        List<SectionEntry> sel = selected();
        Kind preset = sel.isEmpty() ? null : sel.get(0).kind;
        SectionEntryDialog d = new SectionEntryDialog(SwingUtilities.getWindowAncestor(view), type, allowed(), preset);
        if (!d.showDialog()) return;
        int added = 0, dup = 0;
        for (SectionEntry e : d.getEntries()) {
            if (current.add(e)) added++; else dup++;
        }
        draftNote = null;
        refreshTable();
        if (dup > 0) empty.setText(added + " hinzugefügt, " + dup + " Name(n) schon vergeben.");
        onChange.run();
    }

    private void removeSelected() {
        if (!editable) return;
        List<SectionEntry> gone = selected();
        if (gone.isEmpty()) return;
        current.removeAll(gone);
        refreshTable();
        onChange.run();
    }
}
