package com.dan.ctxstudio.modules.classify;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.RuleIndex;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.List;
import javax.swing.*;

/** Namenstabelle der Kategorien eines Klassifikators festlegen: Tabelle, ID-Spalte, Namensspalte – oder keine. */
final class CategoryNamesDialog {

    private CategoryNamesDialog() { }

    static void show(Component parent, ClassifyTab.Host host) {
        RuleIndex ri = host.current();
        if (ri == null) return;
        StudioContext.get().run("Tabellen laden", () -> host.dao().tables(), tables -> open(parent, host, ri, tables));
    }

    private static void open(Component parent, ClassifyTab.Host host, RuleIndex ri, List<String> tables) {
        FDialog d = new FDialog(SwingUtilities.getWindowAncestor(parent), "Kategorienamen für " + ri.index);
        d.setLogo(FGlyph.TREE);
        FComboBox<String> table = new FComboBox<>();
        FComboBox<String> idCol = new FComboBox<>();
        FComboBox<String> nameCol = new FComboBox<>();
        FCheckBox none = new FCheckBox("Keine Namen – nur die Nummern zeigen");
        for (String t : tables) table.addItem(t);
        String[] cur = host.settings().names(ri.index);
        Runnable[] loadCols = new Runnable[1];
        loadCols[0] = () -> {
            String t = (String) table.getSelectedItem();
            if (t == null) return;
            StudioContext.get().run("Spalten von " + t, () -> host.dao().columns(t), cs -> {
                idCol.removeAllItems();
                nameCol.removeAllItems();
                for (String[] c : cs) {
                    if ("NUMBER".equals(c[1])) idCol.addItem(c[0]);
                    if (c[1] != null && c[1].contains("CHAR")) nameCol.addItem(c[0]);
                }
                if (cur != null && cur.length == 3 && cur[0].equals(t)) {
                    idCol.setSelectedItem(cur[1]);
                    nameCol.setSelectedItem(cur[2]);
                }
            });
        };
        table.addActionListener(e -> loadCols[0].run());
        if (cur != null && cur.length == 3) table.setSelectedItem(cur[0]);
        none.setSelected(cur != null && cur.length == 0);
        Runnable sync = () -> {
            table.setEnabled(!none.isSelected());
            idCol.setEnabled(!none.isSelected());
            nameCol.setEnabled(!none.isSelected());
        };
        none.addActionListener(e -> sync.run());
        sync.run();
        loadCols[0].run();

        Forms f = new Forms();
        f.caption("Woher kommen die Namen der Kategorien?");
        f.add("Tabelle", table);
        f.add("ID-Spalte", idCol);
        f.add("Namensspalte", nameCol);
        f.full(none);
        JPanel p = f.panel();
        p.setPreferredSize(new Dimension(440, p.getPreferredSize().height + 10));
        d.getBody().add(p);
        d.addOkCancel("Übernehmen");
        if (!d.showDialog()) return;
        if (none.isSelected()) {
            host.settings().setNames(ri.index, new String[0]);
        } else {
            String t = (String) table.getSelectedItem(), i = (String) idCol.getSelectedItem(), n = (String) nameCol.getSelectedItem();
            if (t == null || i == null || n == null) return;
            host.settings().setNames(ri.index, new String[]{t, i, n});
        }
        host.namesChanged();
    }
}
