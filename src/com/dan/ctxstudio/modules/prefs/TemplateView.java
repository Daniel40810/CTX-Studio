package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.templates.Template;
import com.dan.ctxstudio.templates.TemplateEntry;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Anzeige einer Vorlage im Editor-Bereich: Beschreibung, Einträge mit Inhalt und die Aktionen
 * Anwenden, Umbenennen, Löschen, Ordner öffnen und Werksvorlagen wiederherstellen.
 */
class TemplateView extends JPanel {

    interface Actions {
        void apply(Template t);
        void rename(Template t);
        void delete(Template t);
        void openFolder();
        void restoreBuiltins();
    }

    private final FButton applyBtn = new FButton("Anwenden …", FGlyph.PLAY, FButtonVariant.PRIMARY);
    private final FButton renameBtn = new FButton("", FGlyph.GEAR, FButtonVariant.GHOST);
    private final FButton deleteBtn = new FButton("", FGlyph.TRASH, FButtonVariant.GHOST);
    private final FButton folderBtn = new FButton("Ordner", FGlyph.EXPORT, FButtonVariant.GHOST);
    private final FButton restoreBtn = new FButton("Werksvorlagen …", FGlyph.REFRESH, FButtonVariant.GHOST);
    private final JLabel description = FLabel.dim(" ");
    private final FRowTableModel model = new FRowTableModel("Name in der Vorlage", "Klasse", "Objekt", "Inhalt");
    private final FTable table = new FTable(model);
    private final JLabel file = FLabel.dim(" ");
    private Template current;

    TemplateView(Actions actions) {
        super(new BorderLayout(0, 8));
        setOpaque(false);
        applyBtn.setToolTipText("Alle Einträge mit einem Präfix anlegen – auf Wunsch danach direkt in den Index-Wizard");
        renameBtn.setToolTipText("Vorlage umbenennen");
        deleteBtn.setToolTipText("Vorlagendatei löschen");
        folderBtn.setToolTipText("Vorlagenordner im Dateimanager öffnen");
        restoreBtn.setToolTipText("Werksvorlagen neu schreiben – eigene Vorlagen bleiben unberührt");
        applyBtn.addActionListener(e -> { if (current != null) actions.apply(current); });
        renameBtn.addActionListener(e -> { if (current != null) actions.rename(current); });
        deleteBtn.addActionListener(e -> { if (current != null) actions.delete(current); });
        folderBtn.addActionListener(e -> actions.openFolder());
        restoreBtn.addActionListener(e -> actions.restoreBuiltins());
        FToolbar tb = new FToolbar();
        tb.add(applyBtn);
        tb.add(renameBtn);
        tb.add(deleteBtn);
        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);
        top.add(tb, BorderLayout.NORTH);
        description.setBorder(new EmptyBorder(0, 2, 0, 0));
        top.add(description, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        int[] widths = {150, 80, 130, 240};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        add(table.wrap(), BorderLayout.CENTER);
        file.setBorder(new EmptyBorder(2, 2, 0, 0));
        FToolbar foot = new FToolbar();
        foot.add(folderBtn);
        foot.add(restoreBtn);
        JPanel south = new JPanel(new BorderLayout(8, 0));
        south.setOpaque(false);
        south.add(file, BorderLayout.CENTER);
        south.add(foot, BorderLayout.EAST);
        add(south, BorderLayout.SOUTH);
    }

    void show(Template t) {
        current = t;
        description.setText("<html>" + esc(t.description == null || t.description.isEmpty() ? "Keine Beschreibung." : t.description) + "</html>");
        List<Object[]> rows = new ArrayList<>();
        for (TemplateEntry e : t.creationOrder()) rows.add(new Object[]{e.name, e.prefClass, e.object, e.summary()});
        model.setRows(rows);
        file.setText(t.file == null ? " " : t.file.getAbsolutePath());
        file.setToolTipText(t.file == null ? null : t.file.getAbsolutePath());
    }

    void setConnected(boolean connected) {
        applyBtn.setEnabled(connected);
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
