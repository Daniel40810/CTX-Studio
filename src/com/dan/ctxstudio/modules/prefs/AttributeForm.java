package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.CtxObjectAttribute;
import com.dan.ctxstudio.model.CtxObjectAttribute.Kind;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Datengetriebener Attribut-Editor: baut je Attribut aus CTX_OBJECT_ATTRIBUTES eine Zeile.
 * BOOLEAN/LOV → Auswahl mit „Standard“-Eintrag, sonst Textfeld mit Standardwert als Platzhalter.
 * Leer bzw. „Standard“ heißt: Attribut nicht gesetzt.
 */
class AttributeForm extends JPanel implements Scrollable {

    private static final String DEFAULT_ITEM_PREFIX = "— Standard";

    private final Runnable onChange;
    private final List<Row> rows = new ArrayList<>();
    private final JPanel list = new JPanel();
    private final JPanel extra = new JPanel();
    private boolean editable;
    private boolean loading;
    private String filterText = "";
    private boolean onlySet;

    AttributeForm(Runnable onChange) {
        super(new BorderLayout());
        this.onChange = onChange;
        setOpaque(false);
        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        extra.setOpaque(false);
        extra.setLayout(new BoxLayout(extra, BoxLayout.Y_AXIS));
        JPanel stack = new JPanel(new BorderLayout());
        stack.setOpaque(false);
        stack.add(list, BorderLayout.NORTH);
        stack.add(extra, BorderLayout.CENTER);
        add(stack, BorderLayout.NORTH);
    }

    /**
     * Baut das Formular neu auf.
     *
     * @param values gesetzte Werte (Rohform aus der DB oder aus einer Kopie); unbekannte Attribute
     *               werden als „intern“ schreibgeschützt angezeigt und nicht übernommen
     */
    void setAttributes(List<CtxObjectAttribute> attrs, Map<String, String> values, boolean editable) {
        loading = true;
        this.editable = editable;
        rows.clear();
        list.removeAll();
        extra.removeAll();
        Set<String> known = new HashSet<>();
        if (attrs != null) {
            for (CtxObjectAttribute a : attrs) {
                known.add(a.name);
                Row r = new Row(a);
                r.setValue(a.normalize(values == null ? null : values.get(a.name)));
                rows.add(r);
                list.add(r.panel);
            }
        }
        List<String> internal = new ArrayList<>();
        if (values != null) {
            for (Map.Entry<String, String> e : values.entrySet()) {
                if (!known.contains(e.getKey())) internal.add(e.getKey() + " = " + e.getValue());
            }
        }
        if (!internal.isEmpty()) {
            JLabel cap = FLabel.caption("Interne Werte (von Oracle abgeleitet, nicht bearbeitbar)");
            cap.setBorder(new EmptyBorder(14, 4, 4, 0));
            extra.add(cap);
            for (String s : internal) {
                JLabel l = FLabel.dim(s);
                l.setFont(FTheme.mono(12f));
                l.setBorder(new EmptyBorder(2, 8, 2, 0));
                extra.add(l);
            }
        }
        if (rows.isEmpty() && attrs != null) {
            JLabel l = FLabel.dim("Dieses Objekt hat keine einstellbaren Attribute.");
            l.setBorder(new EmptyBorder(8, 4, 8, 4));
            list.add(l);
        }
        applyFilter();
        loading = false;
        revalidate();
        repaint();
    }

    /** Zusätzlicher Abschnitt unter den Attributen (z. B. Sub-Lexer eines MULTI_LEXER). */
    void addExtra(JComponent c) {
        extra.add(c);
        revalidate();
    }

    void clear(String message) {
        rows.clear();
        list.removeAll();
        extra.removeAll();
        if (message != null) {
            JLabel l = FLabel.dim(message);
            l.setBorder(new EmptyBorder(12, 6, 12, 6));
            list.add(l);
        }
        revalidate();
        repaint();
    }

    /** Gesetzte Werte in normalisierter Form (nur Attribute aus den Metadaten). */
    Map<String, String> getValues() {
        Map<String, String> m = new LinkedHashMap<>();
        for (Row r : rows) {
            String v = r.attr.normalize(r.getValue());
            if (v != null) m.put(r.attr.name, v);
        }
        return m;
    }

    /** Probleme als „ATTRIBUT: Meldung“. */
    List<String> problems() {
        List<String> p = new ArrayList<>();
        for (Row r : rows) {
            String msg = r.attr.validate(r.getValue());
            if (msg != null) p.add(r.attr.name + ": " + msg);
        }
        return p;
    }

    int setCount() {
        int n = 0;
        for (Row r : rows) if (r.attr.normalize(r.getValue()) != null) n++;
        return n;
    }

    int attributeCount() { return rows.size(); }

    void setFilter(String text, boolean onlySet) {
        this.filterText = text == null ? "" : text.trim().toUpperCase(Locale.ROOT);
        this.onlySet = onlySet;
        applyFilter();
    }

    private void applyFilter() {
        for (Row r : rows) {
            boolean set = r.attr.normalize(r.getValue()) != null;
            boolean match = filterText.isEmpty() || r.attr.name.contains(filterText)
                    || (r.attr.description != null && r.attr.description.toUpperCase(Locale.ROOT).contains(filterText));
            r.panel.setVisible(match && (!onlySet || set || r.attr.required));
        }
        list.revalidate();
        list.repaint();
    }

    private void changed(Row r) {
        r.refresh();
        if (!loading && onChange != null) onChange.run();
    }

    // ------------------------------------------------------------------ Zeile

    private final class Row {
        final CtxObjectAttribute attr;
        final JPanel panel = new JPanel(new GridBagLayout());
        final JLabel name = new JLabel();
        final JLabel info = FLabel.dim(" ");
        final FComboBox<String> combo;
        final FTextField field;
        final FButton reset = new FButton("", FGlyph.CLOSE, FButtonVariant.GHOST);

        Row(CtxObjectAttribute a) {
            this.attr = a;
            panel.setOpaque(false);
            panel.setBorder(new EmptyBorder(5, 4, 5, 4));
            name.setText(a.name + (a.required ? "  *" : ""));
            name.setFont(FTheme.FONT_MONO.deriveFont(Font.BOLD, 12.5f));
            name.setToolTipText(tooltip(a));
            info.setFont(FTheme.FONT_SMALL);
            if (a.kind() == Kind.BOOLEAN || a.kind() == Kind.LOV) {
                combo = new FComboBox<>();
                combo.addItem(DEFAULT_ITEM_PREFIX + (a.defaultValue == null || a.defaultValue.isEmpty() ? "" : " (" + a.defaultValue + ")") + " —");
                if (a.kind() == Kind.BOOLEAN) {
                    combo.addItem("TRUE");
                    combo.addItem("FALSE");
                } else {
                    for (String v : a.lov) combo.addItem(v);
                }
                combo.addActionListener(e -> changed(this));
                combo.setEnabled(editable);
                field = null;
            } else {
                field = new FTextField("", 18);
                field.setPlaceholder(a.hint());
                if (a.kind() == Kind.PROCEDURE) field.setFont(FTheme.mono(12.5f));
                field.getDocument().addDocumentListener(new DocumentListener() {
                    @Override public void insertUpdate(DocumentEvent e) { changed(Row.this); }
                    @Override public void removeUpdate(DocumentEvent e) { changed(Row.this); }
                    @Override public void changedUpdate(DocumentEvent e) { }
                });
                field.setEditable(editable);
                field.setEnabled(editable);
                combo = null;
            }
            reset.setToolTipText("Auf Standard zurücksetzen (Attribut nicht setzen)");
            reset.setPreferredSize(new Dimension(34, 30));
            reset.addActionListener(e -> setValue(null));
            reset.setVisible(editable);

            GridBagConstraints g = new GridBagConstraints();
            g.gridx = 0; g.gridy = 0; g.anchor = GridBagConstraints.WEST; g.insets = new Insets(0, 0, 0, 10);
            g.weightx = 0;
            // feste Namensspalte, damit alle Eingabefelder bündig stehen
            Dimension nd = new Dimension(195, 26);
            name.setPreferredSize(nd);
            name.setMinimumSize(nd);
            panel.add(name, g);
            g.gridx = 1; g.fill = GridBagConstraints.HORIZONTAL; g.weightx = 1; g.insets = new Insets(0, 0, 0, 6);
            panel.add(combo != null ? combo : field, g);
            g.gridx = 2; g.fill = GridBagConstraints.NONE; g.weightx = 0; g.insets = new Insets(0, 0, 0, 0);
            panel.add(reset, g);
            g.gridx = 1; g.gridy = 1; g.gridwidth = 2; g.fill = GridBagConstraints.HORIZONTAL; g.insets = new Insets(2, 2, 0, 0);
            // Beschreibung darf die Zeilenbreite nicht bestimmen (sonst fällt GridBag auf Mindestgrößen zurück)
            info.setPreferredSize(new Dimension(60, info.getPreferredSize().height));
            info.setMinimumSize(new Dimension(10, info.getPreferredSize().height));
            JComponent editor = combo != null ? combo : field;
            int eh = editor.getPreferredSize().height;
            editor.setPreferredSize(new Dimension(120, eh)); // füllt die Breite ohnehin, darf sie aber nicht vorgeben
            editor.setMinimumSize(new Dimension(90, eh));
            reset.setMinimumSize(reset.getPreferredSize());
            panel.add(info, g);
            panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, panel.getPreferredSize().height + 6));
        }

        String getValue() {
            if (combo != null) return combo.getSelectedIndex() <= 0 ? null : (String) combo.getSelectedItem();
            String t = field.getText();
            return t == null || t.trim().isEmpty() ? null : t.trim();
        }

        void setValue(String v) {
            if (combo != null) {
                if (v == null) combo.setSelectedIndex(0);
                else {
                    boolean found = false;
                    for (int i = 1; i < combo.getItemCount(); i++) {
                        if (combo.getItemAt(i).equalsIgnoreCase(v)) { combo.setSelectedIndex(i); found = true; break; }
                    }
                    if (!found) { combo.addItem(v); combo.setSelectedItem(v); }
                }
            } else {
                field.setText(v == null ? "" : v);
            }
            refresh();
        }

        void refresh() {
            boolean set = attr.normalize(getValue()) != null;
            name.setForeground(set ? FTheme.TEAL_LIGHT : FTheme.TEXT);
            String msg = editable ? attr.validate(getValue()) : null;
            if (msg != null) {
                info.setForeground(FTheme.ERROR);
                info.setText(msg);
            } else {
                info.setForeground(FTheme.TEXT_MUTED);
                String d = attr.description == null ? "" : attr.description;
                info.setText(combo != null ? (d.isEmpty() ? attr.hint() : d + "  ·  " + attr.hint()) : (d.isEmpty() ? " " : d));
            }
            if (field != null) field.setForeground(msg != null ? FTheme.ERROR : FTheme.TEXT);
            reset.setEnabled(editable && set);
        }
    }

    private static String tooltip(CtxObjectAttribute a) {
        StringBuilder b = new StringBuilder("<html><b>").append(a.object).append('.').append(a.name).append("</b><br>");
        if (a.description != null) b.append(esc(a.description)).append("<br>");
        b.append("Typ: ").append(a.datatype == null || a.datatype.isEmpty() ? "Dezimalzahl" : a.datatype);
        b.append("<br>").append(esc(a.hint()));
        if (!a.lov.isEmpty()) b.append("<br>Werte: ").append(esc(String.join(", ", a.lov)));
        return b.append("</html>").toString();
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // --------------------------------------------------------------- Scrollable

    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 24; }
    @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(24, r.height - 48); }
    @Override public boolean getScrollableTracksViewportWidth() { return true; }
    @Override public boolean getScrollableTracksViewportHeight() { return false; }
}
