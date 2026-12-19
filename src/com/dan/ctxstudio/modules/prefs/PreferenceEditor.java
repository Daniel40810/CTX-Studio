package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.dal.CtxPreferenceDao;
import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.model.CtxObjectAttribute;
import com.dan.ctxstudio.model.CtxPreference;
import com.dan.ctxstudio.model.PreferenceSpec;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Editor für Attribut-Preferences (Datastore, Filter, Lexer, Wordlist, Storage …) – Stufe A. */
class PreferenceEditor extends CatalogEditor {

    private final JPanel view = new JPanel(new BorderLayout(0, 8));
    private final FTextField attrFilter = new FTextField("", 14);
    private final FCheckBox onlySet = new FCheckBox("nur gesetzte");
    private final AttributeForm form;
    private Map<String, List<CtxObjectAttribute>> attributes;
    private Map<String, String> original = new LinkedHashMap<>();
    private String key;

    PreferenceEditor(Runnable onChange) {
        super(onChange);
        form = new AttributeForm(onChange);
        view.setOpaque(false);
        attrFilter.setPlaceholder("Attribut suchen");
        attrFilter.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void removeUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        onlySet.setOpaque(false);
        onlySet.addActionListener(e -> applyFilter());
        JPanel filterRow = new JPanel(new BorderLayout(10, 0));
        filterRow.setOpaque(false);
        filterRow.add(attrFilter, BorderLayout.CENTER);
        filterRow.add(onlySet, BorderLayout.EAST);
        view.add(filterRow, BorderLayout.NORTH);
        FScrollPane scroll = new FScrollPane(form);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        view.add(scroll, BorderLayout.CENTER);
    }

    /** Attribut-Metadaten (einmal je Sitzung geladen). */
    void setAttributes(Map<String, List<CtxObjectAttribute>> attributes) {
        this.attributes = attributes;
    }

    private List<CtxObjectAttribute> attrs(String cls, String object) {
        if (attributes == null) return Collections.emptyList();
        List<CtxObjectAttribute> l = attributes.get(cls + "." + object);
        return l == null ? Collections.emptyList() : l;
    }

    private void applyFilter() {
        form.setFilter(attrFilter.getText(), onlySet.isSelected());
    }

    @Override JComponent view() { return view; }

    @Override
    Object load(CtxSession s, CtxPreference p) throws Exception {
        CtxPreferenceDao d = new CtxPreferenceDao(s);
        Map<String, String> values = d.values(p.owner, p.name);
        List<String[]> usage = "LEXER".equals(p.prefClass) ? d.usedAsSubLexer(p.owner, p.name) : null;
        return new Object[]{values, usage};
    }

    @Override
    void show(CtxPreference p, Object data, boolean editable) {
        Object[] r = (Object[]) data;
        @SuppressWarnings("unchecked") Map<String, String> values = (Map<String, String>) r[0];
        @SuppressWarnings("unchecked") List<String[]> usage = (List<String[]>) r[1];
        String k = p.qualified();
        if (!k.equals(key)) attrFilter.setText("");
        key = k;
        form.setAttributes(attrs(p.prefClass, p.object), values, editable);
        original = form.getValues();
        if (usage != null && !usage.isEmpty()) form.addExtra(usagePanel(usage));
        applyFilter();
    }

    @Override
    void startDraft(String prefClass, String object, Object copy) {
        @SuppressWarnings("unchecked") Map<String, String> values = copy == null ? new HashMap<>() : new LinkedHashMap<>((Map<String, String>) copy);
        key = null;
        attrFilter.setText("");
        form.setAttributes(attrs(prefClass, object), values, true);
        original = new LinkedHashMap<>();
        applyFilter();
    }

    /** Nur Attribute aus den Metadaten – interne Werte setzt Oracle selbst. */
    @Override Object snapshot() { return new LinkedHashMap<>(form.getValues()); }

    @Override
    void clear(String message) {
        key = null;
        original = new LinkedHashMap<>();
        form.clear(message);
    }

    @Override int changeCount() { return PreferenceSpec.changeCount(original, form.getValues()); }

    @Override List<String> problems() { return form.problems(); }

    @Override String createScript(String name, String object) { return PreferenceSpec.createScript(name, object, form.getValues()); }

    @Override String updateScript(String name) { return PreferenceSpec.updateScript(name, original, form.getValues()); }

    @Override String dropScript(String name) { return PreferenceSpec.dropScript(name); }

    @Override String summary() { return form.setCount() + " von " + form.attributeCount() + " Attributen gesetzt"; }

    @Override String ownNotice() {
        return "Oracle kopiert Preferences beim CREATE INDEX – Änderungen wirken erst nach Rebuild bzw. Neuanlage des Index.";
    }

    @Override String noun() { return "Preference"; }

    @Override boolean exists(CtxSession s, String name) throws Exception { return new CtxPreferenceDao(s).exists(name); }

    /** Aktuelle Werte (für den Lexer-Entwurf der Test-Werkbank). */
    Map<String, String> values() { return form.getValues(); }

    /** „Verwendet in“: MULTI_LEXER, die diesen Lexer als Sub-Lexer nutzen – solange er dort steht, lässt er sich nicht löschen. */
    private static JComponent usagePanel(List<String[]> usage) {
        Map<String, List<String>> byLexer = new LinkedHashMap<>();
        for (String[] u : usage) byLexer.computeIfAbsent(u[0], k -> new ArrayList<>()).add(u[1]);
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : byLexer.entrySet()) parts.add(e.getKey() + " (" + String.join(", ", e.getValue()) + ")");
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        p.setBorder(new EmptyBorder(14, 4, 4, 4));
        p.add(FLabel.caption("Verwendet als Sub-Lexer in"), BorderLayout.NORTH);
        p.add(FLabel.dim("<html>" + String.join(" · ", parts) + "<br>Solange er dort eingetragen ist, lässt er sich nicht löschen.</html>"),
                BorderLayout.CENTER);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }
}
