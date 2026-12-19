package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.EntityDraft;
import com.dan.ctxstudio.model.EntityDraft.Item;
import com.dan.ctxstudio.model.StopEntity;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;

/**
 * Stopp-Entitäten einer Extraktions-Policy als Entwurf: Name (Groß-/Kleinschreibung zählt), Typ (egal) oder beides;
 * ohne Namen wird der ganze Typ unterdrückt. Viele lassen sich auf einmal eintragen.
 */
final class StopEntitiesTab extends EntityTab {

    private final StopModel model = new StopModel();
    private final FTable table = new FTable(model);
    private final FButton addBtn = new FButton("Neu", FGlyph.PLUS, FButtonVariant.GHOST);
    private final FButton manyBtn = new FButton("Mehrere …", FGlyph.SCRIPT, FButtonVariant.GHOST);
    private final FButton removeBtn = new FButton("Entfernen", FGlyph.TRASH, FButtonVariant.GHOST);
    private final JLabel info = FLabel.dim(" ");

    StopEntitiesTab(Host host) {
        super(host);
        addBtn.setToolTipText("Neue Stopp-Entität – Name und/oder Typ direkt in der Zelle eintragen");
        manyBtn.setToolTipText("Viele auf einmal: eine Zeile je Eintrag, „Name;Typ;Kommentar“");
        removeBtn.setToolTipText("Markierte entfernen – noch einmal klicken holt sie zurück");
        addBtn.addActionListener(e -> add(new StopEntity(), true));
        manyBtn.addActionListener(e -> addMany());
        removeBtn.addActionListener(e -> toggleRemove());
        FToolbar tb = new FToolbar();
        tb.add(addBtn);
        tb.add(manyBtn);
        tb.add(removeBtn);
        JPanel top = new JPanel(new BorderLayout(0, 4));
        top.setOpaque(false);
        JPanel r1 = new JPanel(new BorderLayout());
        r1.setOpaque(false);
        r1.add(tb, BorderLayout.WEST);
        top.add(r1, BorderLayout.NORTH);
        top.add(FLabel.dim("<html>Name: Groß-/Kleinschreibung zählt · Typ: egal · ohne Name = ganzer Typ · wirksam nach dem Speichern</html>"), BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        table.setSurrendersFocusOnKeystroke(true);
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        table.setDefaultRenderer(Object.class, new CellRenderer());
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        int[] w = {110, 220, 160, 300};
        for (int i = 0; i < w.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(w[i]);
        table.getColumnModel().getColumn(0).setMaxWidth(130);
        add(table.wrap(), BorderLayout.CENTER);
        info.setBorder(new EmptyBorder(2, 2, 0, 0));
        add(info, BorderLayout.SOUTH);
        updateButtons();
    }

    @Override
    void policyChanged() { draftReset(); }

    @Override
    void draftReset() {
        if (table.isEditing()) table.getCellEditor().cancelCellEditing();
        model.fireTableDataChanged();
        updateInfo();
        updateButtons();
    }

    private void updateInfo() {
        if (host.current() == null) {
            info.setText("Keine Policy gewählt.");
            return;
        }
        List<Item<StopEntity>> l = host.draft().stops;
        long active = l.stream().filter(i -> !i.deleted).count();
        long pend = l.stream().filter(i -> i.isNew() ? !i.deleted : (i.deleted || EntityDraft.stopChanged(i))).count();
        long notCompiled = l.stream().filter(i -> i.orig != null && i.orig.status != null && !"compiled".equals(i.orig.status)).count();
        info.setText("<html>" + active + " Stopp-Entitäten" + (pend > 0 ? " · <font color='#F0A030'>" + pend + " ausstehend</font>" : "")
                + (notCompiled > 0 ? " · <font color='#F0A030'>" + notCompiled + " nicht kompiliert</font>" : "") + "</html>");
    }

    private Item<StopEntity> selected() {
        int m = table.getSelectedModelRow();
        List<Item<StopEntity>> l = host.draft().stops;
        return m < 0 || m >= l.size() ? null : l.get(m);
    }

    private void updateButtons() {
        boolean pol = host.current() != null;
        Item<StopEntity> s = selected();
        addBtn.setEnabled(pol);
        manyBtn.setEnabled(pol);
        removeBtn.setEnabled(pol && s != null);
        removeBtn.setText(s != null && s.deleted ? "Zurückholen" : "Entfernen");
    }

    private void add(StopEntity s, boolean edit) {
        if (host.current() == null) return;
        Item<StopEntity> it = host.draft().addStop(s);
        model.fireTableDataChanged();
        changed();
        int v = table.convertRowIndexToView(host.draft().stops.indexOf(it));
        if (v >= 0 && edit) {
            table.getSelectionModel().setSelectionInterval(v, v);
            table.scrollRectToVisible(table.getCellRect(v, 1, true));
            SwingUtilities.invokeLater(() -> {
                table.requestFocusInWindow();
                if (table.editCellAt(v, 1)) {
                    Component ed = table.getEditorComponent();
                    if (ed != null) ed.requestFocusInWindow();
                }
            });
        }
    }

    private void addMany() {
        JTextArea area = new JTextArea(12, 44);
        area.setFont(FTheme.mono(12f));
        area.setForeground(FTheme.TEXT);
        area.setBackground(FTheme.PANEL);
        area.setCaretColor(FTheme.TEAL_LIGHT);
        area.setBorder(new EmptyBorder(6, 8, 6, 8));
        FDialog d = new FDialog(SwingUtilities.getWindowAncestor(this), "Mehrere Stopp-Entitäten");
        d.setLogo(FGlyph.SCRIPT);
        Forms f = new Forms();
        f.caption("Eine Zeile je Eintrag: Name;Typ;Kommentar – Name leer heißt ganzer Typ, z. B. „;day“");
        f.full(new FScrollPane(area));
        d.getBody().add(f.panel());
        d.addOkCancel("Übernehmen");
        if (!d.showDialog()) return;
        int n = 0, skipped = 0;
        for (String line : area.getText().split("\\r?\\n")) {
            if (line.trim().isEmpty()) continue;
            String[] p = line.split(";", 3);
            StopEntity s = new StopEntity(p[0], p.length > 1 ? p[1] : null, p.length > 2 ? p[2] : null);
            if (s.problem() != null) {
                skipped++;
                continue;
            }
            host.draft().addStop(s);
            n++;
        }
        model.fireTableDataChanged();
        changed();
        if (skipped > 0) FDialogs.info(this, "Mehrere Stopp-Entitäten", n + " übernommen, " + skipped + " Zeilen ohne Name und Typ übergangen.");
    }

    private void toggleRemove() {
        Item<StopEntity> s = selected();
        if (s == null) return;
        if (table.isEditing()) table.getCellEditor().cancelCellEditing();
        if (s.isNew()) host.draft().stops.remove(s);
        else s.deleted = !s.deleted;
        model.fireTableDataChanged();
        changed();
    }

    private void changed() {
        updateInfo();
        updateButtons();
        host.draftChanged();
    }

    @Override
    String script() {
        if (host.current() == null) return "-- Keine Policy gewählt.";
        return TextAnalysisModule.draftScript(host.current().name, host.draft());
    }

    @Override
    String hint() {
        int n = host.draft().pending();
        return n == 0 ? "Keine ausstehenden Änderungen" : n + " Änderungen – „Speichern“ prüft und führt sie aus";
    }

    // -------------------------------------------------------------- Tabelle

    private final class StopModel extends AbstractTableModel {
        private final String[] cols = {"Status", "Name", "Typ", "Kommentar"};

        @Override public int getRowCount() { return host.draft().stops.size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int c) { return cols[c]; }

        @Override
        public Object getValueAt(int row, int c) {
            Item<StopEntity> i = host.draft().stops.get(row);
            switch (c) {
                case 0: return status(i);
                case 1: return i.cur.name;
                case 2: return i.cur.type;
                default: return i.cur.comments;
            }
        }

        @Override
        public boolean isCellEditable(int row, int c) {
            return c > 0 && !host.draft().stops.get(row).deleted;
        }

        @Override
        public void setValueAt(Object v, int row, int c) {
            Item<StopEntity> i = host.draft().stops.get(row);
            String s = v == null ? null : v.toString();
            if (c == 1) i.cur.name = StopEntity.blankToNull(s);
            else if (c == 2) i.cur.type = StopEntity.blankToNull(s);
            else i.cur.comments = StopEntity.blankToNull(s);
            fireTableRowsUpdated(row, row);
            changed();
        }
    }

    private String status(Item<StopEntity> i) {
        if (i.deleted) return "entfernt";
        if (i.cur.problem() != null) return "unvollständig";
        if (i.isNew()) return "neu";
        if (EntityDraft.stopChanged(i)) return "geändert";
        return statusLabel(i.orig.status);
    }

    private final class CellRenderer extends FTableStyler.StripeRenderer {
        CellRenderer() {
            FTableStyler.standard().super();
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            int m = t.convertRowIndexToModel(row);
            int c = t.convertColumnIndexToModel(col);
            Item<StopEntity> i = host.draft().stops.get(m);
            Object shown = value;
            if (c == 1 && value == null && !i.deleted) shown = i.cur.type == null ? "" : "(ganzer Typ)";
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, shown, sel, focus, row, col);
            l.setFont(c == 0 ? FTheme.FONT_SMALL.deriveFont(Font.BOLD) : t.getFont());
            if (!sel) {
                String s = status(i);
                if (c == 0) l.setForeground("entfernt".equals(s) || "unvollständig".equals(s) ? FTheme.ERROR : "neu".equals(s) ? FTheme.TEAL_LIGHT : FTheme.WARN);
                else if (i.deleted) l.setForeground(FTheme.TEXT_MUTED);
                else if (c == 1 && value == null) l.setForeground(FTheme.TEXT_MUTED);
                else if (i.isNew()) l.setForeground(FTheme.TEAL_LIGHT);
                else if (EntityDraft.stopChanged(i)) l.setForeground(FTheme.WARN);
            }
            if (i.deleted && c > 0) l.setText("<html><nobr><strike>" + esc(l.getText()) + "</strike></nobr></html>");
            return l;
        }
    }
}
