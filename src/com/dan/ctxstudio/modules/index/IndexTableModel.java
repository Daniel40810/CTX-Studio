package com.dan.ctxstudio.modules.index;

import com.dan.ctxstudio.model.CtxIndexInfo;
import java.util.ArrayList;
import java.util.List;
import javax.swing.table.AbstractTableModel;

/** Tabellenmodell der Oracle-Text-Indizes. */
public class IndexTableModel extends AbstractTableModel {

    static final String[] COLS = {"Index", "Typ", "Tabelle.Spalte", "Status", "Dokumente", "Pending", "Fehler", "Sync"};
    private final List<CtxIndexInfo> data = new ArrayList<>();

    public void setData(List<CtxIndexInfo> l) {
        data.clear();
        data.addAll(l);
        fireTableDataChanged();
    }

    public CtxIndexInfo get(int row) { return data.get(row); }

    public List<CtxIndexInfo> all() { return data; }

    public long maxPending() {
        long m = 1;
        for (CtxIndexInfo i : data) m = Math.max(m, i.pending);
        return m;
    }

    @Override public int getRowCount() { return data.size(); }
    @Override public int getColumnCount() { return COLS.length; }
    @Override public String getColumnName(int c) { return COLS[c]; }

    @Override
    public Class<?> getColumnClass(int c) {
        return c == 4 || c == 5 || c == 6 ? Long.class : String.class;
    }

    @Override
    public Object getValueAt(int r, int c) {
        CtxIndexInfo i = data.get(r);
        switch (c) {
            case 0: return i.name;
            case 1: return i.policy ? "POLICY" : i.type.name();
            case 2: return i.policy ? "–" : i.table + "." + i.column;
            case 3: return i.displayStatus();
            case 4: return i.docCount;
            case 5: return i.pending;
            case 6: return i.errors;
            default: return i.syncDisplay();
        }
    }
}
