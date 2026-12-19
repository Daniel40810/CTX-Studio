package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxEntityDao;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.EntityDictionary;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;

/**
 * Benutzer-Wörterbuch einer Policy: Liste „Begriff → Typ“, aus Datei oder als Textzeilen; „In Oracle laden“
 * ersetzt das Wörterbuch als Ganzes (Löschen, Import, COMPILE) und schreibt die Studio-Kopie.
 */
final class DictionaryTab extends EntityTab {

    private final DictModel model = new DictModel();
    private final FTable table = new FTable(model);
    private final FButton addBtn = new FButton("Neu", FGlyph.PLUS, FButtonVariant.GHOST);
    private final FButton manyBtn = new FButton("Mehrere …", FGlyph.SCRIPT, FButtonVariant.GHOST);
    private final FButton removeBtn = new FButton("Entfernen", FGlyph.TRASH, FButtonVariant.GHOST);
    private final FButton openBtn = new FButton("Aus Datei", FGlyph.DOCUMENT, FButtonVariant.GHOST);
    private final FButton saveFileBtn = new FButton("Als Datei", FGlyph.EXPORT, FButtonVariant.GHOST);
    private final FButton loadBtn = new FButton("In Oracle laden", FGlyph.PLAY, FButtonVariant.PRIMARY);
    private final FButton dropBtn = new FButton("Löschen", FGlyph.TRASH, FButtonVariant.DANGER);
    private final JLabel state = FLabel.dim(" ");
    private final JLabel progress = FLabel.dim(" ");

    DictionaryTab(Host host) {
        super(host);
        addBtn.setToolTipText("Neuer Eintrag");
        manyBtn.setToolTipText("Viele auf einmal: eine Zeile je Eintrag, „Begriff;Typ“");
        removeBtn.setToolTipText("Markierte Einträge entfernen");
        openBtn.setToolTipText("Oracle-XML (IMPORT_DICTIONARY / ctxload) oder Textdatei „Begriff;Typ“ einlesen – ersetzt die Liste");
        saveFileBtn.setToolTipText("Liste als Oracle-XML speichern");
        loadBtn.setToolTipText("Das Wörterbuch in Oracle ersetzen: altes löschen, diese Liste laden, kompilieren");
        dropBtn.setToolTipText("Das Wörterbuch in Oracle löschen");
        addBtn.addActionListener(e -> addEntry());
        manyBtn.addActionListener(e -> addMany());
        removeBtn.addActionListener(e -> removeSelected());
        openBtn.addActionListener(e -> openFile());
        saveFileBtn.addActionListener(e -> saveFile());
        loadBtn.addActionListener(e -> loadIntoOracle());
        dropBtn.addActionListener(e -> dropInOracle());
        FToolbar tb = new FToolbar();
        tb.add(addBtn);
        tb.add(manyBtn);
        tb.add(removeBtn);
        tb.separator();
        tb.add(openBtn);
        tb.add(saveFileBtn);
        FToolbar tb2 = new FToolbar();
        tb2.add(loadBtn);
        tb2.add(dropBtn);
        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);
        JPanel r1 = new JPanel(new BorderLayout());
        r1.setOpaque(false);
        r1.add(tb, BorderLayout.WEST);
        JPanel r2 = new JPanel(new BorderLayout(8, 0));
        r2.setOpaque(false);
        r2.add(tb2, BorderLayout.WEST);
        r2.add(progress, BorderLayout.CENTER);
        top.add(r1, BorderLayout.NORTH);
        top.add(r2, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        table.setSurrendersFocusOnKeystroke(true);
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        table.getColumnModel().getColumn(0).setPreferredWidth(260);
        table.getColumnModel().getColumn(1).setPreferredWidth(160);
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        add(table.wrap(), BorderLayout.CENTER);
        state.setBorder(new EmptyBorder(2, 2, 0, 0));
        state.setVerticalAlignment(SwingConstants.TOP);
        add(state, BorderLayout.SOUTH);
        updateButtons();
    }

    @Override
    void policyChanged() {
        if (table.isEditing()) table.getCellEditor().cancelCellEditing();
        model.fireTableDataChanged();
        progress.setText(" ");
        updateState();
        updateButtons();
    }

    private EntityDictionary dict() { return host.dictionary(); }

    private boolean dirty() {
        EntityDictionary saved = host.loadedDictionary();
        return saved == null ? !dict().entries.isEmpty() : !saved.sameEntries(dict());
    }

    private void updateState() {
        if (host.current() == null) {
            state.setText("Keine Policy gewählt.");
            return;
        }
        EntityDictionary saved = host.loadedDictionary();
        StringBuilder b = new StringBuilder("<html>").append(dict().entries.size()).append(" Einträge, ").append(dict().types().size()).append(" Typen · ");
        if (saved == null) {
            b.append("<font color='#F0A030'>keine Studio-Kopie</font> – Oracle lässt das Wörterbuch nicht auslesen; ob eins geladen ist, zeigt der Reiter Test");
        } else {
            b.append("Studio-Kopie: ").append(saved.entries.size()).append(" Einträge").append(saved.importedAt == null ? "" : ", geladen " + saved.importedAt);
        }
        if (dirty()) b.append(" · <font color='#F0A030'>noch nicht in Oracle geladen</font>");
        List<String> p = dict().problems();
        if (!p.isEmpty()) b.append("<br><font color='#E04058'>").append(esc(p.get(0))).append(p.size() > 1 ? " (+" + (p.size() - 1) + ")" : "").append("</font>");
        b.append("<br><font color='#5C6B7A'>Kopie: ").append(esc(EntityDictionary.file(host.schema(), host.current().name).getPath())).append("</font>");
        state.setText(b.append("</html>").toString());
    }

    private void updateButtons() {
        boolean pol = host.current() != null;
        addBtn.setEnabled(pol);
        manyBtn.setEnabled(pol);
        removeBtn.setEnabled(pol && table.getSelectedRowCount() > 0);
        openBtn.setEnabled(pol);
        saveFileBtn.setEnabled(pol && !dict().entries.isEmpty());
        loadBtn.setEnabled(pol && dict().problems().isEmpty());
        dropBtn.setEnabled(pol);
    }

    private void changed() {
        model.fireTableDataChanged();
        updateState();
        updateButtons();
        host.scriptChanged(this);
    }

    private void addEntry() {
        dict().entries.add(new EntityDictionary.Entry("", ""));
        changed();
        int v = table.convertRowIndexToView(dict().entries.size() - 1);
        if (v < 0) return;
        table.getSelectionModel().setSelectionInterval(v, v);
        table.scrollRectToVisible(table.getCellRect(v, 0, true));
        SwingUtilities.invokeLater(() -> {
            table.requestFocusInWindow();
            if (table.editCellAt(v, 0)) {
                Component ed = table.getEditorComponent();
                if (ed != null) ed.requestFocusInWindow();
            }
        });
    }

    private void addMany() {
        JTextArea area = new JTextArea(12, 44);
        area.setFont(FTheme.mono(12f));
        area.setForeground(FTheme.TEXT);
        area.setBackground(FTheme.PANEL);
        area.setCaretColor(FTheme.TEAL_LIGHT);
        area.setBorder(new EmptyBorder(6, 8, 6, 8));
        FDialog d = new FDialog(SwingUtilities.getWindowAncestor(this), "Mehrere Einträge");
        d.setLogo(FGlyph.SCRIPT);
        Forms f = new Forms();
        f.caption("Eine Zeile je Eintrag: Begriff;Typ – mehrere Typen für einen Begriff als eigene Zeilen");
        f.full(new FScrollPane(area));
        d.getBody().add(f.panel());
        d.addOkCancel("Übernehmen");
        if (!d.showDialog()) return;
        List<String> warn = new ArrayList<>();
        try {
            EntityDictionary add = EntityDictionary.parse(area.getText(), warn);
            dict().entries.addAll(add.entries);
        } catch (Exception ex) {
            FDialogs.error(this, "Mehrere Einträge", ex);
            return;
        }
        changed();
        if (!warn.isEmpty()) FDialogs.info(this, "Mehrere Einträge", String.join("\n", warn.subList(0, Math.min(12, warn.size()))));
    }

    private void removeSelected() {
        if (table.isEditing()) table.getCellEditor().cancelCellEditing();
        int[] rows = table.getSelectedRows();
        List<Integer> m = new ArrayList<>();
        for (int r : rows) m.add(table.convertRowIndexToModel(r));
        m.sort(Collections.reverseOrder());
        for (int i : m) dict().entries.remove(i);
        changed();
    }

    private void openFile() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Wörterbuch einlesen");
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File f = fc.getSelectedFile();
        try {
            byte[] b = Files.readAllBytes(f.toPath());
            List<String> warn = new ArrayList<>();
            EntityDictionary d = EntityDictionary.parse(new String(b, StandardCharsets.UTF_8), warn);
            if (!dict().entries.isEmpty() && !FDialogs.confirm(this, "Wörterbuch einlesen", "Die Liste (" + dict().entries.size()
                    + " Einträge) wird durch " + d.entries.size() + " Einträge aus " + f.getName() + " ersetzt.", "Ersetzen", false)) return;
            dict().entries.clear();
            dict().entries.addAll(d.entries);
            changed();
            progress.setText(d.entries.size() + " Einträge aus " + f.getName() + (warn.isEmpty() ? "" : " · " + warn.size() + " Zeilen übergangen"));
        } catch (Exception ex) {
            FDialogs.error(this, "Wörterbuch einlesen", ex);
        }
    }

    private void saveFile() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Wörterbuch speichern");
        fc.setSelectedFile(new File(host.current().name.toLowerCase(Locale.ROOT) + "_woerterbuch.xml"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            Files.write(fc.getSelectedFile().toPath(), dict().toXml().getBytes(StandardCharsets.UTF_8));
            progress.setText("Gespeichert: " + fc.getSelectedFile().getName());
        } catch (IOException ex) {
            FDialogs.error(this, "Wörterbuch speichern", ex);
        }
    }

    private void loadIntoOracle() {
        if (table.isEditing()) table.getCellEditor().stopCellEditing();
        List<String> p = dict().problems();
        if (!p.isEmpty()) {
            FDialogs.error(this, "In Oracle laden", String.join("\n", p.subList(0, Math.min(12, p.size()))));
            return;
        }
        String pol = host.current().name;
        if (!FDialogs.confirm(this, "Wörterbuch in Oracle laden", "Das Wörterbuch der Policy " + pol + " wird ersetzt: das bisherige "
                + "wird gelöscht, dann werden " + dict().entries.size() + " Einträge geladen und die Policy kompiliert.", "Laden", false)) return;
        EntityDictionary d = dict().copy();
        progress.setText("lädt …");
        StudioContext.get().run("Wörterbuch von " + pol + " laden", () -> host.dao().replaceDictionary(pol, d,
                s -> SwingUtilities.invokeLater(() -> progress.setText(s + " …"))), check -> {
            d.importedAt = new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date());
            saveCopy(pol, d);
            host.dictionaryLoaded(d);
            progress.setText(loadedText(d, check));
            progress.setToolTipText(check == null || check.missing.isEmpty() ? null
                    : "<html>Nicht wiedergefunden:<br>" + esc(String.join("\n", check.missing.subList(0, Math.min(20, check.missing.size()))))
                            .replace("\n", "<br>") + "</html>");
            changed();
        }, err -> {
            progress.setText("<html><font color='#E04058'>Fehlgeschlagen</font> – ein halb geladenes Wörterbuch wurde wieder entfernt</html>");
            FDialogs.error(this, "Wörterbuch laden", err);
        });
    }

    /** Statuszeile nach dem Laden, mit der Probe aus {@link CtxEntityDao#verifyDictionary}. */
    static String loadedText(EntityDictionary d, CtxEntityDao.DictCheck check) {
        String head = "<html><font color='#2ECC8F'>Geladen</font> – " + d.entries.size() + " Einträge, Policy kompiliert";
        if (check == null) return head + "</html>";
        if (check.complete()) return head + " · Probe: alle " + check.expected + " wiedergefunden</html>";
        return head + " · <font color='#F0A030'>Probe: " + check.found + " von " + check.expected + " wiedergefunden</font>"
                + " (fehlt: " + esc(check.missing.get(0)) + (check.missing.size() > 1 ? " …" : "") + ")</html>";
    }

    private void dropInOracle() {
        String pol = host.current().name;
        if (!FDialogs.confirm(this, "Wörterbuch löschen", "Das Wörterbuch der Policy " + pol + " wird in Oracle gelöscht und die Policy kompiliert. "
                + "Die Liste hier bleibt stehen und lässt sich wieder laden.", "Löschen", true)) return;
        StudioContext.get().run("Wörterbuch von " + pol + " löschen", () -> {
            host.dao().dropDictionary(pol);
            host.dao().compile(pol);
            return null;
        }, x -> {
            EntityDictionary empty = new EntityDictionary();
            empty.importedAt = new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date());
            saveCopy(pol, empty);
            host.dictionaryLoaded(empty);
            progress.setText("<html><font color='#2ECC8F'>Gelöscht</font> – Policy kompiliert</html>");
            changed();
        });
    }

    private void saveCopy(String policy, EntityDictionary d) {
        try {
            d.save(EntityDictionary.file(host.schema(), policy));
        } catch (IOException e) {
            FDialogs.error(this, "Studio-Kopie", "Die Kopie ließ sich nicht schreiben: " + e.getMessage());
        }
    }

    @Override
    String script() {
        if (host.current() == null) return "-- Keine Policy gewählt.";
        return CtxEntityDao.dictionaryScript(host.current().name, dict());
    }

    @Override
    String hint() {
        return dirty() ? "Liste noch nicht in Oracle geladen" : "IMPORT_DICTIONARY";
    }

    // -------------------------------------------------------------- Tabelle

    private final class DictModel extends AbstractTableModel {
        @Override public int getRowCount() { return host.current() == null ? 0 : dict().entries.size(); }
        @Override public int getColumnCount() { return 2; }
        @Override public String getColumnName(int c) { return c == 0 ? "Begriff" : "Typ"; }
        @Override public boolean isCellEditable(int r, int c) { return true; }

        @Override
        public Object getValueAt(int r, int c) {
            EntityDictionary.Entry e = dict().entries.get(r);
            return c == 0 ? e.value : e.type;
        }

        @Override
        public void setValueAt(Object v, int r, int c) {
            EntityDictionary.Entry e = dict().entries.get(r);
            String s = v == null ? "" : v.toString().trim();
            if (c == 0) e.value = s; else e.type = s;
            fireTableRowsUpdated(r, r);
            updateState();
            updateButtons();
            host.scriptChanged(DictionaryTab.this);
        }
    }
}
