package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.SubLexerEntry;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.List;
import java.util.Locale;
import javax.swing.*;

/**
 * Einen Sub-Lexer hinzufügen oder bearbeiten: Sprache, Sub-Lexer (eigene Lexer, kein MULTI_LEXER),
 * Alternativwert für die Sprachspalte und Sprachabhängigkeit.
 */
class SubLexerDialog extends FDialog {

    private final FComboBox<String> language = new FComboBox<>();
    private final FComboBox<String> subLexer = new FComboBox<>();
    private final FTextField altValue = new FTextField("", 12);
    private final FCheckBox independent = new FCheckBox("sprachunabhängig – beliebiges Symbol statt einer Oracle-Sprache");
    private final JLabel hint = FLabel.dim(" ");
    private final boolean editing;

    /**
     * @param edit  bestehender Eintrag (Sprache bleibt fest) oder null für „Hinzufügen“
     */
    SubLexerDialog(Window owner, List<String> languages, List<String> candidates, SubLexerEntry edit, boolean defaultTaken) {
        super(owner, edit == null ? "Sub-Lexer hinzufügen" : "Sub-Lexer bearbeiten – " + edit.language);
        setLogo(edit == null ? FGlyph.PLUS : FGlyph.GEAR);
        this.editing = edit != null;
        if (!defaultTaken || editing) language.addItem(SubLexerEntry.DEFAULT);
        for (String l : languages) language.addItem(l);
        language.setEditable(true);
        for (String c : candidates) subLexer.addItem(c);
        altValue.setPlaceholder("z. B. de – Wert in der Sprachspalte");

        if (edit != null) {
            language.setSelectedItem(edit.language);
            language.setEnabled(false);
            subLexer.setSelectedItem(edit.subLexer);
            altValue.setText(edit.altValue == null ? "" : edit.altValue);
            independent.setSelected(!edit.languageDependent);
            independent.setEnabled(false);
        } else {
            language.setSelectedItem(defaultTaken ? "GERMAN" : SubLexerEntry.DEFAULT);
        }
        language.addActionListener(e -> updateHint());
        independent.addActionListener(e -> updateHint());

        getBody().add(new Forms()
                .add("Sprache", language)
                .add("Sub-Lexer", subLexer)
                .add("Alternativwert", altValue)
                .full(independent)
                .full(hint)
                .panel());
        getBody().setPreferredSize(new Dimension(500, 250));
        addOkCancel(edit == null ? "Hinzufügen" : "Übernehmen");
        updateHint();
    }

    private String languageText() {
        Object v = language.isEditable() && language.isEnabled() ? language.getEditor().getItem() : language.getSelectedItem();
        return v == null ? "" : v.toString().trim().toUpperCase(Locale.ROOT);
    }

    private void updateHint() {
        boolean def = SubLexerEntry.DEFAULT.equals(languageText());
        altValue.setEnabled(!def);
        String h;
        if (def) h = "DEFAULT greift, wenn die Sprachspalte leer ist oder keine Sprache passt – ohne Alternativwert.";
        else if (independent.isSelected()) h = "Sprachunabhängige Sub-Lexer funktionieren nur mit BASIC_SECTION_GROUP im Index.";
        else h = "Sprache als NLS-Name oder -Kürzel (z. B. GERMAN oder d). Der Alternativwert darf kein Sprachname sein, höchstens 30 Byte.";
        hint.setText("<html>" + h + "</html>");
        if (editing) independent.setEnabled(false);
    }

    SubLexerEntry getEntry() {
        String l = languageText();
        boolean def = SubLexerEntry.DEFAULT.equals(l);
        return new SubLexerEntry(l, def ? null : altValue.getText(), (String) subLexer.getSelectedItem(), !independent.isSelected());
    }
}
