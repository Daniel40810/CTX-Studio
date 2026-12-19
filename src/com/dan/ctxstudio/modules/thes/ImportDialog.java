package com.dan.ctxstudio.modules.thes;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.dal.CtxThesDao;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.ThesModel;
import com.dan.ctxstudio.model.ThesOp;
import com.dan.ctxstudio.model.ThesScript;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Vorschau und Ziel für Import (aus Datei) und Kopie (aus dem geladenen Thesaurus): Kennzahlen, Auffälligkeiten
 * mit Zeilennummer, die erzeugten CTX_THES-Aufrufe; Ziel ist ein neuer Thesaurus oder – nur beim Import –
 * das Ersetzen eines vorhandenen über einen temporären Namen.
 */
class ImportDialog extends FDialog {

    private final ThesModel model;
    private final FRadioButton asNew = new FRadioButton("Neuer Thesaurus");
    private final FRadioButton asReplace = new FRadioButton("Vorhandenen ersetzen");
    private final FTextField name = new FTextField("", 22);
    private final FComboBox<String> existing = new FComboBox<>();
    private final FCheckBox caseSensitive = new FCheckBox("Groß-/Kleinschreibung unterscheiden");
    private final JLabel hint = FLabel.dim(" ");
    private final FCodeEditor script = new FCodeEditor();
    private final JLabel stats = FLabel.text(" ");
    private ThesModel upper;

    /**
     * @param source    Beschreibung der Quelle (Datei mit Kodierung oder Thesaurus)
     * @param warnings  Auffälligkeiten aus dem Parser
     * @param names     vorhandene Thesauri (für „Ersetzen“; leer = nur neu)
     */
    ImportDialog(Window owner, String title, String okText, String source, ThesModel model, List<String> warnings,
                 List<String> names, String suggestedName, boolean suggestedCase) {
        super(owner, title);
        setLogo(FGlyph.THESAURUS);
        this.model = model;
        name.setText(suggestedName);
        caseSensitive.setSelected(suggestedCase);
        caseSensitive.setOpaque(false);
        asNew.setOpaque(false);
        asReplace.setOpaque(false);
        ButtonGroup bg = new ButtonGroup();
        bg.add(asNew);
        bg.add(asReplace);
        asNew.setSelected(true);
        for (String n : names) existing.addItem(n);
        boolean canReplace = !names.isEmpty();
        asReplace.setEnabled(canReplace);
        existing.setEnabled(false);
        asNew.addActionListener(e -> update());
        asReplace.addActionListener(e -> update());
        existing.addActionListener(e -> update());
        caseSensitive.addActionListener(e -> update());
        name.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { update(); }
            @Override public void removeUpdate(DocumentEvent e) { update(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });

        JPanel top = new Forms()
                .add("Quelle", FLabel.dim(source))
                .add("Inhalt", stats)
                .panel();

        JTextArea warn = new JTextArea();
        warn.setEditable(false);
        warn.setLineWrap(true);
        warn.setWrapStyleWord(true);
        warn.setFont(FTheme.FONT);
        warn.setBackground(FTheme.PANEL);
        warn.setForeground(warnings.isEmpty() ? FTheme.OK : FTheme.WARN);
        warn.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        warn.setText(warnings.isEmpty() ? "Keine Auffälligkeiten." : String.join("\n", warnings));
        warn.setCaretPosition(0);
        script.setEditable(false);
        JTabbedPane tabs = FTabbedPaneUI.create();
        tabs.addTab("Prüfung (" + warnings.size() + ")", new FScrollPane(warn));
        tabs.addTab("Aufrufe", script.wrap());

        Forms target = new Forms().caption("Ziel").add("", asNew).add("Name", name);
        if (canReplace) target.add("", asReplace).add("Thesaurus", existing);
        target.full(caseSensitive).full(hint);

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setOpaque(false);
        body.add(top, BorderLayout.NORTH);
        body.add(tabs, BorderLayout.CENTER);
        body.add(target.panel(), BorderLayout.SOUTH);
        getBody().add(body);
        getBody().setPreferredSize(new Dimension(720, 560));
        addOkCancel(okText);
        update();
    }

    boolean isReplace() { return asReplace.isSelected(); }

    String targetName() {
        if (isReplace()) {
            Object o = existing.getSelectedItem();
            return o == null ? "" : o.toString();
        }
        return name.getText().trim().toUpperCase(Locale.ROOT);
    }

    boolean caseSensitive() { return caseSensitive.isSelected(); }

    /** Das Modell so, wie es angelegt wird (ohne Groß-/Kleinschreibung in Großbuchstaben). */
    ThesModel effectiveModel() {
        if (caseSensitive.isSelected()) return model;
        if (upper == null) upper = model.upperCaseCopy();
        return upper;
    }

    private void update() {
        boolean rep = asReplace.isSelected();
        name.setEnabled(!rep);
        existing.setEnabled(rep);
        ThesModel m = effectiveModel();
        List<ThesOp> ops = ThesScript.ops(m);
        String t = targetName();
        String shown = rep ? CtxThesDao.TEMP_THESAURUS : t.isEmpty() ? "NAME" : t;
        stats.setText("<html><body style='width:560px'>" + TermCard.esc(ThesScript.summary(m)
                + (m.size() != model.size() ? " – " + (model.size() - m.size()) + " Begriffe fallen in Großbuchstaben zusammen" : "")) + "</body></html>");
        script.setText(CtxThesDao.script(shown, caseSensitive.isSelected(), ops, 400));
        script.setCaretPosition(0);
        StringBuilder h = new StringBuilder();
        h.append(ops.size()).append(" CTX_THES-Aufrufe. ");
        if (rep) {
            h.append("Aufbau unter ").append(CtxThesDao.TEMP_THESAURUS).append(", danach wird ").append(t)
                    .append(" gelöscht und die Kopie umbenannt – scheitert der Aufbau, bleibt ").append(t).append(" unverändert.");
        } else {
            h.append("Scheitert ein Aufruf, wird der neue Thesaurus wieder entfernt.");
        }
        if (!caseSensitive.isSelected()) h.append(" Ohne Unterscheidung speichert Oracle alles in Großbuchstaben.");
        hint.setText("<html>" + TermCard.esc(h.toString()) + "</html>");
    }
}
