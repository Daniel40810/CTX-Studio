package com.dan.ctxstudio.ui;

import javax.swing.*;
import javax.swing.table.TableModel;

/** JTable mit F-Style-Preset und Auto-Sortierung. */
public class FTable extends JTable {

    public FTable() {
        super();
        init();
    }

    public FTable(TableModel m) {
        super(m);
        init();
    }

    private void init() {
        FTableStyler.standard().apply(this);
        setAutoCreateRowSorter(true);
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    }

    /** Selektierte Zeile im Model-Index oder -1. */
    public int getSelectedModelRow() {
        int v = getSelectedRow();
        return v < 0 ? -1 : convertRowIndexToModel(v);
    }

    public FScrollPane wrap() {
        return new FScrollPane(this);
    }
}
