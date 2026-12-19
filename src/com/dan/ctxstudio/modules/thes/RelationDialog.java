package com.dan.ctxstudio.modules.thes;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.ThesModel;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

/** Beziehung oder Übersetzung zu einem Begriff hinzufügen. Ein unbekannter Zielbegriff wird beim Speichern angelegt. */
class RelationDialog extends FDialog {

    static final String TRANSLATION = "TR";

    private static final String[][] TYPES = {
            {"BT", "BT – Oberbegriff"},
            {"NT", "NT – Unterbegriff"},
            {"RT", "RT – verwandter Begriff"},
            {"SYN", "SYN – Synonym"},
            {"BTG", "BTG – Oberbegriff, generisch"},
            {"NTG", "NTG – Unterbegriff, generisch"},
            {"BTP", "BTP – Oberbegriff, das Ganze"},
            {"NTP", "NTP – Unterbegriff, ein Teil"},
            {"BTI", "BTI – Oberbegriff, Klasse der Instanz"},
            {"NTI", "NTI – Unterbegriff, Instanz"},
            {TRANSLATION, "Übersetzung"}
    };

    private final ThesModel model;
    private final String key;
    private final FComboBox<String> type = new FComboBox<>();
    private final FComboBox<String> target = new FComboBox<>();
    private final FComboBox<String> language = new FComboBox<>();
    private final FTextField translation = new FTextField("", 22);
    private final JLabel hint = FLabel.dim(" ");

    RelationDialog(Window owner, ThesModel model, String key, List<String> languages, String presetTarget) {
        super(owner, "Beziehung hinzufügen – " + key);
        setLogo(FGlyph.THESAURUS);
        this.model = model;
        this.key = key;
        for (String[] t : TYPES) type.addItem(t[1]);
        target.setEditable(true);
        target.addItem("");
        for (String k : model.sortedKeys()) if (!k.equals(key)) target.addItem(k);
        target.setSelectedItem(presetTarget == null ? "" : presetTarget);
        language.setEditable(true);
        for (String l : languages) language.addItem(l);
        language.setSelectedItem("ENGLISH");
        translation.setPlaceholder("z. B. lighthouse");

        type.addActionListener(e -> update());
        target.addActionListener(e -> update());
        Component ed = target.getEditor().getEditorComponent();
        if (ed instanceof JTextComponent) {
            ((JTextComponent) ed).getDocument().addDocumentListener(new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { update(); }
                @Override public void removeUpdate(DocumentEvent e) { update(); }
                @Override public void changedUpdate(DocumentEvent e) { }
            });
        }

        getBody().add(new Forms()
                .add("Beziehung", type)
                .add("Begriff", target)
                .add("Sprache", language)
                .add("Übersetzung", translation)
                .full(hint)
                .panel());
        getBody().setPreferredSize(new Dimension(520, 230));
        addOkCancel("Hinzufügen");
        update();
    }

    String code() {
        return TYPES[Math.max(0, type.getSelectedIndex())][0];
    }

    String target() {
        Object v = target.getEditor().getItem();
        return v == null ? "" : v.toString().trim();
    }

    String language() {
        Object v = language.getEditor().getItem();
        return v == null ? "" : v.toString().trim().toUpperCase(Locale.ROOT);
    }

    String translation() {
        return translation.getText().trim();
    }

    private void update() {
        boolean tr = TRANSLATION.equals(code());
        target.setEnabled(!tr);
        language.setEnabled(tr);
        translation.setEnabled(tr);
        String h;
        if (tr) {
            h = "Übersetzungen nutzen die Operatoren TR und TRSYN, z. B. TR(" + key.toLowerCase(Locale.ROOT) + ", ENGLISH, " + model.name + ").";
        } else {
            String raw = target();
            String c = code();
            if (raw.isEmpty()) {
                h = "Vorhandenen Begriff wählen oder einen neuen eingeben.";
            } else {
                String t = model.resolve(raw);
                boolean isNew = t == null;
                if (isNew) t = model.normalize(raw);
                StringBuilder sb = new StringBuilder();
                if (t.equals(key)) sb.append("Ein Begriff kann nicht mit sich selbst verbunden werden.");
                else {
                    if (isNew) sb.append("„").append(t).append("“ gibt es noch nicht – CTX_THES legt den Begriff beim Speichern an. ");
                    if (c.startsWith("BT")) sb.append(t).append(" wird Oberbegriff von ").append(key).append("; dort erscheint ").append(key).append(" als N").append(c.substring(1)).append('.');
                    else if (c.startsWith("NT")) sb.append(t).append(" wird Unterbegriff von ").append(key).append("; dort erscheint ").append(key).append(" als B").append(c.substring(1)).append('.');
                    else if ("RT".equals(c)) sb.append("RT gilt in beide Richtungen.");
                    else if ("SYN".equals(c)) sb.append("SYN verbindet die Synonymringe beider Begriffe zu einem Ring.");
                    if (!t.equals(raw.trim()) && isNew) sb.append(" Gespeichert wird „").append(t).append("“ (Thesaurus ohne Groß-/Kleinschreibung).");
                }
                h = sb.toString();
            }
        }
        hint.setText("<html>" + TermCard.esc(h) + "</html>");
    }
}
