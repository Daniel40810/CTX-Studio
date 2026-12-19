package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import javax.swing.*;

/**
 * Einträge dynamisch auf einen bestehenden Index übertragen (ALTER INDEX … PARAMETERS ('add …')) – für Stoppwörter
 * und Sections. Zeigt die Anweisungen vor dem Ausführen; Zeilen mit „--“ sind Hinweise und werden nicht ausgeführt.
 */
class AddToIndexDialog extends FDialog {

    private final FComboBox<String> index = new FComboBox<>();
    private final FRadioButton onlySelected = new FRadioButton();
    private final FRadioButton all = new FRadioButton();
    private final FCodeEditor preview = new FCodeEditor();
    private final List<String[]> indexes;
    private final BiFunction<String, Boolean, List<String>> statements;

    /**
     * @param indexes     Ziele als {Indexname, Anzeige}
     * @param statements  (Index, nur ausgewählte?) → Anweisungen samt „--“-Hinweisen
     */
    AddToIndexDialog(Window owner, String title, String note, List<String[]> indexes,
                     String selectedLabel, boolean selectedAvailable, String allLabel,
                     BiFunction<String, Boolean, List<String>> statements) {
        super(owner, title);
        setLogo(FGlyph.INDEX);
        this.indexes = indexes;
        this.statements = statements;
        for (String[] i : indexes) index.addItem(i[1]);
        onlySelected.setText(selectedLabel);
        all.setText(allLabel);
        onlySelected.addActionListener(e -> refresh());
        all.addActionListener(e -> refresh());
        ButtonGroup g = new ButtonGroup();
        g.add(onlySelected);
        g.add(all);
        onlySelected.setEnabled(selectedAvailable);
        (selectedAvailable ? onlySelected : all).setSelected(true);
        index.addActionListener(e -> refresh());
        preview.setEditable(false);

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setOpaque(false);
        body.add(new Forms()
                .add("Index", index)
                .full(onlySelected)
                .full(all)
                .full(FLabel.dim("<html>" + note + " Jede Anweisung landet im Protokoll und im Session-Script.</html>"))
                .panel(), BorderLayout.NORTH);
        body.add(preview.wrap(), BorderLayout.CENTER);
        getBody().add(body);
        getBody().setPreferredSize(new Dimension(640, 420));
        addOkCancel("Hinzufügen");
        refresh();
    }

    private List<String> lines() {
        String i = getIndex();
        return i == null ? new ArrayList<>() : statements.apply(i, onlySelected.isSelected());
    }

    private void refresh() {
        List<String> l = lines();
        int n = 0;
        StringBuilder b = new StringBuilder();
        for (String x : l) {
            if (x.startsWith("--")) b.append(x).append('\n');
            else { b.append(x).append(";\n"); n++; }
        }
        preview.setText("-- " + n + " Anweisung(en)\n" + b);
        preview.setCaretPosition(0);
    }

    String getIndex() {
        int i = index.getSelectedIndex();
        return i < 0 ? null : indexes.get(i)[0];
    }

    /** Auszuführende Anweisungen (ohne Hinweiszeilen). */
    List<String> getStatements() {
        List<String> l = new ArrayList<>();
        for (String x : lines()) if (!x.startsWith("--")) l.add(x);
        return l;
    }
}
