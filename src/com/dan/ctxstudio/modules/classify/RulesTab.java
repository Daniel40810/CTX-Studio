package com.dan.ctxstudio.modules.classify;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.dal.CtxClassifyDao.RuleEdit;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.RuleIndex;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableRowSorter;

/**
 * Regeln eines Klassifikators als Entwurf: Zeilen anlegen, ändern, entfernen; „Speichern“ führt die Änderungen in
 * einer Transaktion aus, schreibt sie fest und synchronisiert den CTXRULE-Index. Fehler je Regel aus
 * CTX_USER_INDEX_ERRORS. SVM-Klassifikatoren sind nur lesbar (das Modell steckt binär in der Tabelle).
 */
final class RulesTab extends ClassifyTab {

    /** Zeile im Entwurf. */
    private static final class Row {
        String rowid;
        Object[] orig;
        Object[] cur;
        boolean isNew;
        boolean deleted;

        boolean changed(int i) { return isNew || !Objects.equals(orig[i], cur[i]); }

        boolean dirty() {
            if (isNew || deleted) return true;
            for (int i = 0; i < cur.length; i++) if (changed(i)) return true;
            return false;
        }
    }

    private final RulesModel model = new RulesModel();
    private final FTable table = new FTable(model);
    private final FTextField filter = new FTextField("", 14);
    private final FButton addBtn = new FButton("Neu", FGlyph.PLUS, FButtonVariant.GHOST);
    private final FButton removeBtn = new FButton("Entfernen", FGlyph.TRASH, FButtonVariant.GHOST);
    private final FButton saveBtn = new FButton("Speichern", FGlyph.SAVE, FButtonVariant.SUCCESS);
    private final FButton discardBtn = new FButton("Verwerfen", FGlyph.CLOSE, FButtonVariant.GHOST);
    private final FButton namesBtn = new FButton("Namen", FGlyph.TREE, FButtonVariant.GHOST);
    private final FButton queryBtn = new FButton("Abfrage", FGlyph.QUERY, FButtonVariant.GHOST);
    private final JLabel info = FLabel.dim(" ");
    private final JLabel detail = FLabel.dim(" ");

    private RuleIndex ri;
    /** Anzeigespalten: Index in ri.columns. */
    private final List<Integer> cols = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private Map<String, String> errors = new HashMap<>();
    private boolean loading;

    RulesTab(Host host) {
        super(host);
        filter.setPlaceholder("Regeln filtern (Text oder Kategorie)");
        filter.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void removeUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        addBtn.setToolTipText("Neue Zeile in der Regeltabelle (INSERT, mit „Speichern“)");
        removeBtn.setToolTipText("Markierte Regel entfernen (DELETE, mit „Speichern“) – noch einmal klicken holt sie zurück");
        saveBtn.setToolTipText("Änderungen in einer Transaktion ausführen, festschreiben und den CTXRULE-Index synchronisieren");
        discardBtn.setToolTipText("Alle ausstehenden Änderungen verwerfen");
        namesBtn.setToolTipText("Tabelle mit den Namen der Kategorien festlegen");
        queryBtn.setToolTipText("Markierte Regel als CONTAINS-Abfrage gegen die Dokumentquelle im Query-Labor öffnen");
        addBtn.addActionListener(e -> addRow());
        removeBtn.addActionListener(e -> toggleRemove());
        saveBtn.addActionListener(e -> save());
        discardBtn.addActionListener(e -> discard());
        namesBtn.addActionListener(e -> CategoryNamesDialog.show(this, host));
        queryBtn.addActionListener(e -> toQueryLab());

        FToolbar tb = new FToolbar();
        tb.add(addBtn);
        tb.add(removeBtn);
        tb.separator();
        tb.add(saveBtn);
        tb.add(discardBtn);
        JPanel row1 = new JPanel(new BorderLayout());
        row1.setOpaque(false);
        row1.add(tb, BorderLayout.WEST);
        JPanel row2 = new JPanel(new BorderLayout(8, 0));
        row2.setOpaque(false);
        row2.add(filter, BorderLayout.CENTER);
        JPanel side = new JPanel(new GridLayout(1, 2, 6, 0));
        side.setOpaque(false);
        side.add(namesBtn);
        side.add(queryBtn);
        row2.add(side, BorderLayout.EAST);
        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);
        top.add(row1, BorderLayout.NORTH);
        top.add(row2, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        table.setSurrendersFocusOnKeystroke(true);
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        table.setDefaultRenderer(Object.class, new CellRenderer());
        table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) updateDetail(); });
        add(table.wrap(), BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout(0, 4));
        south.setOpaque(false);
        south.setBorder(new EmptyBorder(2, 2, 0, 0));
        detail.setVerticalAlignment(SwingConstants.TOP);
        south.add(info, BorderLayout.NORTH);
        south.add(detail, BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);
        updateButtons();
    }

    boolean isDirty() {
        for (Row r : rows) if (r.dirty()) return true;
        return false;
    }

    @Override
    void classifierChanged() {
        ri = host.current();
        rows.clear();
        cols.clear();
        errors = new HashMap<>();
        if (ri != null) {
            // Kategorie, Regel, Konfidenz vorn, dann der Rest
            List<String> order = new ArrayList<>();
            if (ri.catColumn != null) order.add(ri.catColumn);
            order.add(ri.ruleColumn);
            if (ri.confColumn != null) order.add(ri.confColumn);
            for (RuleIndex.Column c : ri.columns) if (!order.contains(c.name)) order.add(c.name);
            for (String n : order) {
                for (int i = 0; i < ri.columns.size(); i++) if (ri.columns.get(i).name.equals(n)) cols.add(i);
            }
        }
        model.fireTableStructureChanged();
        sizeColumns();
        if (ri != null) load();
        else {
            info.setText("Kein Klassifikator gewählt.");
            detail.setText(" ");
        }
        updateButtons();
        host.scriptChanged(this);
    }

    private void sizeColumns() {
        if (ri == null) return;
        table.getColumnModel().getColumn(0).setPreferredWidth(84);
        table.getColumnModel().getColumn(0).setMaxWidth(100);
        for (int v = 1; v < table.getColumnCount(); v++) {
            RuleIndex.Column c = ri.columns.get(cols.get(v - 1));
            int w = c.name.equals(ri.ruleColumn) ? 420 : c.name.equals(ri.catColumn) ? 170 : c.isNumber() ? 90 : 160;
            table.getColumnModel().getColumn(v).setPreferredWidth(w);
        }
    }

    private void load() {
        if (loading) return;
        loading = true;
        RuleIndex target = ri;
        info.setText("Lade Regeln …");
        StudioContext.get().run("Regeln von " + ri.index + " laden", () -> new Object[]{host.dao().rules(ri), host.dao().ruleErrors(ri.index)}, r -> {
            loading = false;
            if (target != ri) return;
            @SuppressWarnings("unchecked") List<Object[]> data = (List<Object[]>) r[0];
            @SuppressWarnings("unchecked") Map<String, String> err = (Map<String, String>) r[1];
            errors = err;
            rows.clear();
            for (Object[] d : data) {
                Row row = new Row();
                row.rowid = (String) d[0];
                row.orig = Arrays.copyOfRange(d, 1, d.length);
                row.cur = row.orig.clone();
                rows.add(row);
            }
            model.fireTableDataChanged();
            applyFilter();
            updateInfo();
            updateButtons();
            host.scriptChanged(this);
            host.rulesChanged();
        }, e -> {
            loading = false;
            info.setText("Laden fehlgeschlagen – siehe Protokoll.");
            FDialogs.error(this, "Regeln laden", e);
        });
    }

    /** Kategorien, die in der Regeltabelle vorkommen. */
    Set<Long> categories() {
        Set<Long> s = new TreeSet<>();
        if (ri == null || ri.catColumn == null) return s;
        int ci = ri.columns.indexOf(ri.column(ri.catColumn));
        for (Row r : rows) {
            Object v = r.cur[ci];
            if (v instanceof Number && !r.deleted && ((Number) v).longValue() >= 0) s.add(((Number) v).longValue());
        }
        return s;
    }

    void namesChanged() {
        model.fireTableDataChanged();
        updateInfo();
    }

    private void updateInfo() {
        if (ri == null) return;
        long active = rows.stream().filter(r -> !r.deleted).count();
        int err = 0;
        for (Row r : rows) if (r.rowid != null && errors.containsKey(r.rowid)) err++;
        StringBuilder sb = new StringBuilder("<html>");
        if (ri.isSvm()) {
            sb.append("SVM-Klassifikator: das Modell steckt binär in ").append(ri.table).append('.').append(ri.ruleColumn)
                    .append(" – ändern nur über neues Training. ").append(categories().size()).append(" Kategorien");
            String m = host.settings().svmModel(ri.table);
            sb.append(m != null ? " · Mining-Modell " + m : "").append(" · das Modell gehört zum Index");
        } else {
            sb.append(active).append(" Regeln · ").append(categories().size()).append(" Kategorien");
            if (ri.confColumn == null) sb.append(" · keine Konfidenzspalte");
            if (err > 0) sb.append(" · <font color='#E04058'>").append(err).append(" mit Fehler</font>");
            int pend = 0;
            for (Row r : rows) if (r.dirty()) pend++;
            if (pend > 0) sb.append(" · <font color='#F0A030'>").append(pend).append(" ausstehend</font>");
        }
        info.setText(sb.append("</html>").toString());
    }

    private void updateDetail() {
        Row r = selectedRow();
        if (r == null || ri == null) {
            detail.setText(" ");
        } else if (r.rowid != null && errors.containsKey(r.rowid)) {
            detail.setText("<html><font color='#E04058'>Indexfehler:</font> " + esc(errors.get(r.rowid)) + "</html>");
        } else if (r.isNew) {
            detail.setText("Neue Regel – wird mit „Speichern“ eingefügt und indiziert.");
        } else {
            detail.setText(" ");
        }
        updateButtons();
    }

    private void updateButtons() {
        boolean editable = ri != null && !ri.isSvm() && ri.catColumn != null;
        boolean dirty = isDirty();
        addBtn.setEnabled(editable);
        removeBtn.setEnabled(editable && selectedRow() != null);
        saveBtn.setEnabled(editable && dirty);
        discardBtn.setEnabled(dirty);
        namesBtn.setEnabled(ri != null);
        queryBtn.setEnabled(ri != null && !ri.isSvm() && selectedRow() != null);
        Row r = selectedRow();
        removeBtn.setText(r != null && r.deleted ? "Zurückholen" : "Entfernen");
    }

    private Row selectedRow() {
        int m = table.getSelectedModelRow();
        return m < 0 || m >= rows.size() ? null : rows.get(m);
    }

    private void applyFilter() {
        @SuppressWarnings("unchecked") TableRowSorter<RulesModel> sorter = (TableRowSorter<RulesModel>) table.getRowSorter();
        String f = filter.getText().trim().toLowerCase(Locale.ROOT);
        if (sorter == null) return;
        if (f.isEmpty()) {
            sorter.setRowFilter(null);
            return;
        }
        sorter.setRowFilter(new RowFilter<RulesModel, Integer>() {
            @Override
            public boolean include(Entry<? extends RulesModel, ? extends Integer> e) {
                Row r = rows.get(e.getIdentifier());
                for (int v = 1; v < model.getColumnCount(); v++) {
                    Object o = model.display(r, v);
                    if (o != null && o.toString().toLowerCase(Locale.ROOT).contains(f)) return true;
                }
                return false;
            }
        });
    }

    // -------------------------------------------------------------- Bearbeiten

    private void addRow() {
        if (ri == null) return;
        Row r = new Row();
        r.isNew = true;
        r.orig = new Object[ri.columns.size()];
        r.cur = new Object[ri.columns.size()];
        Row sel = selectedRow();
        int ci = ri.columns.indexOf(ri.column(ri.catColumn));
        if (sel != null) r.cur[ci] = sel.cur[ci];
        if (ri.confColumn != null) r.cur[ri.columns.indexOf(ri.column(ri.confColumn))] = 100L;
        rows.add(r);
        model.fireTableDataChanged();
        filter.setText("");
        int v = table.convertRowIndexToView(rows.size() - 1);
        table.getSelectionModel().setSelectionInterval(v, v);
        table.scrollRectToVisible(table.getCellRect(v, 2, true));
        changed();
        SwingUtilities.invokeLater(() -> {
            int vv = table.convertRowIndexToView(rows.size() - 1);
            if (vv < 0) return;
            table.requestFocusInWindow();
            if (table.editCellAt(vv, 2)) {
                Component ed = table.getEditorComponent();
                if (ed != null) ed.requestFocusInWindow();
            }
        });
    }

    private void toggleRemove() {
        Row r = selectedRow();
        if (r == null) return;
        if (table.isEditing()) table.getCellEditor().cancelCellEditing();
        if (r.isNew) rows.remove(r); else r.deleted = !r.deleted;
        model.fireTableDataChanged();
        changed();
    }

    private void discard() {
        if (table.isEditing()) table.getCellEditor().cancelCellEditing();
        rows.removeIf(r -> r.isNew);
        for (Row r : rows) {
            r.deleted = false;
            r.cur = r.orig.clone();
        }
        model.fireTableDataChanged();
        changed();
    }

    private void changed() {
        updateInfo();
        updateButtons();
        updateDetail();
        host.scriptChanged(this);
    }

    /** Ausstehende Änderungen als DML. */
    private List<RuleEdit> edits() {
        List<RuleEdit> l = new ArrayList<>();
        if (ri == null) return l;
        for (Row r : rows) {
            if (r.deleted && !r.isNew) {
                l.add(new RuleEdit(RuleEdit.Kind.DELETE, r.rowid, null));
            } else if (r.isNew) {
                Map<String, Object> v = new LinkedHashMap<>();
                for (int i : cols) if (ri.columns.get(i).editable() && r.cur[i] != null) v.put(ri.columns.get(i).name, r.cur[i]);
                l.add(new RuleEdit(RuleEdit.Kind.INSERT, null, v));
            } else if (r.dirty()) {
                Map<String, Object> v = new LinkedHashMap<>();
                for (int i : cols) if (r.changed(i)) v.put(ri.columns.get(i).name, r.cur[i]);
                l.add(new RuleEdit(RuleEdit.Kind.UPDATE, r.rowid, v));
            }
        }
        return l;
    }

    private List<String> problems() {
        List<String> p = new ArrayList<>();
        int ci = ri.columns.indexOf(ri.column(ri.catColumn));
        int qi = ri.columns.indexOf(ri.column(ri.ruleColumn));
        int n = 0;
        for (Row r : rows) {
            n++;
            if (r.deleted || !r.dirty()) continue;
            if (r.cur[ci] == null) p.add("Zeile " + n + ": keine Kategorie");
            if (r.cur[qi] == null || r.cur[qi].toString().trim().isEmpty()) p.add("Zeile " + n + ": keine Regel");
        }
        return p;
    }

    private void save() {
        if (ri == null) return;
        if (table.isEditing()) table.getCellEditor().stopCellEditing();
        List<String> p = problems();
        if (!p.isEmpty()) {
            FDialogs.error(this, "Regeln speichern", String.join("\n", p));
            return;
        }
        List<RuleEdit> l = edits();
        if (l.isEmpty()) return;
        RuleIndex target = ri;
        StudioContext.get().run(l.size() + " Änderungen an " + ri.table + " speichern", () -> {
            host.dao().applyRules(target, l);
            return null;
        }, x -> host.reload(target.index, null));
    }

    private void toQueryLab() {
        Row r = selectedRow();
        CtxClassifyDao.Source s = host.defaultSource();
        if (r == null || ri == null) return;
        if (s == null) {
            FDialogs.info(this, "Im Query-Labor", "Es gibt keinen CONTEXT-Index als Dokumentquelle.");
            return;
        }
        Object q = r.cur[ri.columns.indexOf(ri.column(ri.ruleColumn))];
        if (q != null) host.openQuery(s.index, q.toString());
    }

    @Override
    String script() {
        if (ri == null) return "-- Kein Klassifikator gewählt.";
        StringBuilder sb = new StringBuilder();
        sb.append("-- ").append(ri.index).append(" (").append(ri.isSvm() ? "SVM_CLASSIFIER" : ri.classifier).append(") auf ")
                .append(ri.table).append('.').append(ri.ruleColumn).append('\n');
        List<RuleEdit> l = edits();
        if (l.isEmpty()) {
            sb.append("-- Keine ausstehenden Änderungen.\n\n");
            sb.append("-- Prüfen, welche Regeln einen Text treffen:\n").append(CtxClassifyDao.matchesScript(ri)).append('\n');
            return sb.toString();
        }
        for (RuleEdit e : l) sb.append(CtxClassifyDao.dml(ri, e)).append(";\n");
        sb.append("COMMIT;\n\n-- erst nach dem Sync sieht MATCHES die Änderungen\nBEGIN\n  ctx_ddl.sync_index(").append(com.dan.ctxstudio.dal.Jdbc.lit(ri.index))
                .append(");\nEND;\n/\n");
        return sb.toString();
    }

    @Override
    String hint() {
        int n = edits().size();
        return n == 0 ? "Keine ausstehenden Änderungen" : n + " Änderungen – „Speichern“ führt sie aus";
    }

    // -------------------------------------------------------------- Modell und Renderer

    private final class RulesModel extends AbstractTableModel {
        @Override public int getRowCount() { return ri == null ? 0 : rows.size(); }
        @Override public int getColumnCount() { return ri == null ? 0 : cols.size() + 1; }

        @Override
        public String getColumnName(int c) {
            if (c == 0) return "Status";
            RuleIndex.Column col = ri.columns.get(cols.get(c - 1));
            if (col.name.equals(ri.catColumn)) return "Kategorie (" + col.name + ")";
            if (col.name.equals(ri.confColumn)) return "Konfidenz (" + col.name + ")";
            if (col.name.equals(ri.ruleColumn)) return ri.isSvm() ? "Modell (" + col.name + ", Bytes)" : "Regel (" + col.name + ")";
            return col.name;
        }

        @Override
        public Class<?> getColumnClass(int c) {
            return Object.class;
        }

        @Override
        public Object getValueAt(int r, int c) {
            Row row = rows.get(r);
            if (c == 0) return status(row);
            return row.cur[cols.get(c - 1)];
        }

        Object display(Row row, int c) {
            if (c == 0) return status(row);
            RuleIndex.Column col = ri.columns.get(cols.get(c - 1));
            Object v = row.cur[cols.get(c - 1)];
            if (col.name.equals(ri.catColumn) && v instanceof Number) return catLabel(((Number) v).longValue());
            return v;
        }

        @Override
        public boolean isCellEditable(int r, int c) {
            if (c == 0 || ri.isSvm()) return false;
            Row row = rows.get(r);
            return !row.deleted && ri.columns.get(cols.get(c - 1)).editable();
        }

        @Override
        public void setValueAt(Object v, int r, int c) {
            Row row = rows.get(r);
            RuleIndex.Column col = ri.columns.get(cols.get(c - 1));
            Object val = parse(col, v);
            if (val == INVALID) {
                FDialogs.error(RulesTab.this, "Ungültiger Wert", col.name + " erwartet eine Zahl.");
                return;
            }
            row.cur[cols.get(c - 1)] = val;
            fireTableRowsUpdated(r, r);
            changed();
        }
    }

    private static final Object INVALID = new Object();

    private static Object parse(RuleIndex.Column col, Object v) {
        String s = v == null ? "" : v.toString().trim();
        if (col.isNumber()) {
            if (s.isEmpty()) return null;
            // „3 · Seenot“ aus der Anzeige
            int dot = s.indexOf(' ');
            if (dot > 0) s = s.substring(0, dot);
            try {
                BigDecimal b = new BigDecimal(s.replace(',', '.'));
                return b.stripTrailingZeros().scale() <= 0 ? (Object) b.longValueExact() : b;
            } catch (NumberFormatException | ArithmeticException e) {
                return INVALID;
            }
        }
        return s.isEmpty() ? null : v.toString();
    }

    private String status(Row r) {
        if (r.deleted) return "entfernt";
        if (r.isNew) return "neu";
        if (r.dirty()) return "geändert";
        if (r.rowid != null && errors.containsKey(r.rowid)) return "Fehler";
        return "";
    }

    private final class CellRenderer extends FTableStyler.StripeRenderer {
        CellRenderer() {
            FTableStyler.standard().super();
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            int m = t.convertRowIndexToModel(row);
            int c = t.convertColumnIndexToModel(col);
            Row r = rows.get(m);
            Object shown = model.display(r, c);
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, shown, sel, focus, row, col);
            l.setHorizontalAlignment(SwingConstants.LEFT);
            l.setToolTipText(null);
            if (c == 0) {
                String s = String.valueOf(shown);
                l.setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD));
                if (!sel) l.setForeground("Fehler".equals(s) || "entfernt".equals(s) ? FTheme.ERROR : "neu".equals(s) ? FTheme.TEAL_LIGHT : FTheme.WARN);
                if ("Fehler".equals(s)) l.setToolTipText(errors.get(r.rowid));
                return l;
            }
            RuleIndex.Column column = ri.columns.get(cols.get(c - 1));
            if (column.name.equals(ri.ruleColumn) && !ri.isSvm()) {
                l.setFont(FTheme.mono(12f));
                l.setToolTipText(shown == null ? null : shown.toString());
            } else {
                l.setFont(t.getFont());
            }
            if (column.isNumber() && !column.name.equals(ri.catColumn)) l.setHorizontalAlignment(SwingConstants.RIGHT);
            if (!sel) {
                if (r.deleted) l.setForeground(FTheme.TEXT_MUTED);
                else if (!r.isNew && r.changed(cols.get(c - 1))) l.setForeground(FTheme.WARN);
                else if (r.isNew) l.setForeground(FTheme.TEAL_LIGHT);
            }
            if (r.deleted) l.setText("<html><nobr><strike>" + esc(l.getText()) + "</strike></nobr></html>");
            return l;
        }
    }
}
