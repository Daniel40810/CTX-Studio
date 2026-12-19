package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.templates.TemplateEntry;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Einen Katalog-Eintrag als Vorlage speichern. Der Teil des Namens, der beim Anwenden ersetzt werden soll
 * (meist das Präfix wie „CD_“), wird zum Platzhalter {@value TemplateEntry#PREFIX}.
 */
class SaveTemplateDialog extends FDialog {

    private final FTextField name = new FTextField("", 28);
    private final JTextArea description = new JTextArea(3, 30);
    private final FTextField strip = new FTextField("", 10);
    private final FCheckBox withSubs = new FCheckBox("Sub-Lexer mitnehmen (als eigene Einträge, Verweise mit Platzhalter)");
    private final JLabel preview = FLabel.dim(" ");
    private final String entryName;
    private final List<String> subLexers;

    /**
     * @param subLexers eigene Sub-Lexer eines MULTI_LEXER, sonst leer
     */
    SaveTemplateDialog(Window owner, String entryName, String entryLabel, List<String> subLexers) {
        super(owner, "Als Vorlage speichern – " + entryName);
        setLogo(FGlyph.SAVE);
        this.entryName = entryName;
        this.subLexers = subLexers;
        name.setText(entryLabel);
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.setFont(FTheme.FONT);
        description.setBackground(new Color(0x0B0F14));
        description.setForeground(FTheme.TEXT);
        description.setCaretColor(FTheme.TEAL);
        description.setMargin(new Insets(6, 8, 6, 8));
        int us = entryName.indexOf('_');
        strip.setText(us > 0 && us < entryName.length() - 1 ? entryName.substring(0, us + 1) : "");
        strip.setPlaceholder("z. B. CD_");
        strip.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refresh(); }
            @Override public void removeUpdate(DocumentEvent e) { refresh(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        withSubs.setSelected(!subLexers.isEmpty());
        withSubs.setVisible(!subLexers.isEmpty());
        withSubs.addActionListener(e -> refresh());

        getBody().add(new Forms()
                .add("Vorlagenname", name)
                .add("Beschreibung", new FScrollPane(description))
                .add("Präfix ersetzen", strip)
                .full(withSubs)
                .full(preview)
                .panel());
        getBody().setPreferredSize(new Dimension(560, 330));
        addOkCancel("Speichern");
        refresh();
    }

    /** Name in der Vorlage: Präfix durch den Platzhalter ersetzt. */
    String templateName(String n) {
        String s = getStrip();
        return TemplateEntry.PREFIX + (!s.isEmpty() && n.toUpperCase(Locale.ROOT).startsWith(s) ? n.substring(s.length()) : n);
    }

    private String getStrip() {
        return strip.getText().trim().toUpperCase(Locale.ROOT);
    }

    private void refresh() {
        StringBuilder b = new StringBuilder("<html>Einträge: ").append(templateName(entryName));
        if (withSubs.isSelected()) for (String s : subLexers) b.append(" · ").append(templateName(s));
        preview.setText(b.append("</html>").toString());
    }

    String getTemplateName() { return name.getText().trim(); }

    String getDescription() { return description.getText().trim(); }

    boolean includeSubLexers() { return withSubs.isSelected() && !subLexers.isEmpty(); }
}
