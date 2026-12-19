package com.dan.ctxstudio.ui;

import java.util.ArrayList;
import java.util.List;
import javax.swing.table.AbstractTableModel;

/** Einfaches, nicht editierbares Tabellenmodell aus Object[]-Zeilen. */
public class FRowTableModel extends AbstractTableModel {

    private String[] columns;
    private Class<?>[] types;
    private final List<Object[]> rows = new ArrayList<>();

    public FRowTableModel(String... columns) {
        this.columns = columns;
    }

    public FRowTableModel types(Class<?>... types) {
        this.types = types;
        return this;
    }

    public void setColumns(String... columns) {
        this.columns = columns;
        this.types = null;
        rows.clear();
        fireTableStructureChanged();
    }

    public void setRows(List<Object[]> data) {
        rows.clear();
        rows.addAll(data);
        fireTableDataChanged();
    }

    public void clear() {
        rows.clear();
        fireTableDataChanged();
    }

    public Object[] getRow(int i) { return rows.get(i); }

    /** Ändert einen Wert, ohne die Zeilen neu zu setzen (Auswahl und Sortierung bleiben). */
    public void setValue(int r, int c, Object v) {
        Object[] row = rows.get(r);
        if (c >= row.length) return;
        row[c] = v;
        fireTableCellUpdated(r, c);
    }

    @Override public int getRowCount() { return rows.size(); }
    @Override public int getColumnCount() { return columns.length; }
    @Override public String getColumnName(int c) { return columns[c]; }
    @Override public Object getValueAt(int r, int c) { Object[] row = rows.get(r); return c < row.length ? row[c] : null; }

    @Override
    public Class<?> getColumnClass(int c) {
        return types != null && c < types.length ? types[c] : Object.class;
    }
}
