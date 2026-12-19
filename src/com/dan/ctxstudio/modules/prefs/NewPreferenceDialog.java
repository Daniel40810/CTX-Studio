package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.PreferenceSpec;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Neuer Katalog-Eintrag: Klasse → Objekt bzw. Typ (aus CTX_OBJECTS) → Name. */
class NewPreferenceDialog extends FDialog {

    private final FComboBox<String> prefClass = new FComboBox<>();
    private final FComboBox<String> object = new FComboBox<>();
    private final JLabel objectInfo = FLabel.dim(" ");
    private final FTextField name = new FTextField("", 24);
    private final JLabel nameInfo = FLabel.dim(" ");
    private final Map<String, List<String[]>> objectsByClass;
    private final java.util.function.Function<String, Set<String>> existing;
    private final FButton ok;

    /**
     * @param objects   {Klasse, Objekt, Beschreibung}
     * @param classes   Klassen in Anzeigereihenfolge
     * @param existing  vorhandene eigene Namen je Klasse (Großschrift) – Preferences und Stoplists haben getrennte Namensräume
     */
    NewPreferenceDialog(Window owner, List<String[]> objects, List<String> classes,
                        java.util.function.Function<String, Set<String>> existing, String initialClass) {
        super(owner, "Neu anlegen");
        setLogo(FGlyph.PLUS);
        this.existing = existing;
        objectsByClass = new LinkedHashMap<>();
        for (String[] o : objects) objectsByClass.computeIfAbsent(o[0], k -> new ArrayList<>()).add(o);
        for (String c : classes) if (objectsByClass.containsKey(c)) prefClass.addItem(c);
        getBody().add(new Forms()
                .add("Klasse", prefClass)
                .add("Objekt", object)
                .full(objectInfo)
                .add("Name", name)
                .full(nameInfo)
                .panel());
        getBody().setPreferredSize(new Dimension(520, 250));
        prefClass.addActionListener(e -> { fillObjects(); validateName(); });
        object.addActionListener(e -> describe());
        name.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { validateName(); }
            @Override public void removeUpdate(DocumentEvent e) { validateName(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        ok = addOkCancel("Anlegen");
        if (initialClass != null) prefClass.setSelectedItem(initialClass);
        fillObjects();
        validateName();
    }

    private static String example(String cls) {
        switch (cls) {
            case "DATASTORE": return "MEIN_DATASTORE";
            case "FILTER": return "MEIN_FILTER";
            case "LEXER": return "MEIN_LEXER_DE";
            case "WORDLIST": return "MEINE_WORTLISTE";
            case "STOPLIST": return "MEINE_STOPPWOERTER";
            case "SECTION_GROUP": return "MEINE_SECTIONS";
            case "STORAGE": return "MEIN_SPEICHER";
            default: return "MEIN_" + cls;
        }
    }

    private void fillObjects() {
        object.removeAllItems();
        String c = (String) prefClass.getSelectedItem();
        if (c == null) return;
        name.setPlaceholder("z. B. " + example(c));
        name.repaint();
        String preferred = null;
        for (String[] o : objectsByClass.get(c)) {
            object.addItem(o[1]);
            if (o[1].startsWith("BASIC_") && preferred == null) preferred = o[1];
            if (o[1].equals("DIRECT_DATASTORE") && preferred == null) preferred = o[1];
            if (o[1].equals("BASIC_STOPLIST") && preferred == null) preferred = o[1];
        }
        if (preferred != null) object.setSelectedItem(preferred);
        describe();
    }

    private void describe() {
        String c = (String) prefClass.getSelectedItem();
        String o = (String) object.getSelectedItem();
        String d = " ";
        if (c != null && o != null) {
            for (String[] x : objectsByClass.get(c)) if (x[1].equals(o)) d = x[2] == null ? " " : x[2];
        }
        objectInfo.setText(d);
    }

    private void validateName() {
        String n = name.getText().trim().toUpperCase(Locale.ROOT);
        String msg = null;
        if (n.isEmpty()) msg = "Bitte einen Namen eingeben.";
        else if (!PreferenceSpec.isValidName(n)) msg = "Nur Buchstaben, Ziffern, _ $ #; mit einem Buchstaben beginnen.";
        else if (n.startsWith("CTXS_TEST_")) msg = "Präfix CTXS_TEST_ ist für die Test-Werkbank reserviert.";
        else if (existing.apply(getPrefClass()).contains(n)) msg = "Diesen Namen gibt es in dieser Klasse schon.";
        nameInfo.setForeground(msg == null ? FTheme.TEXT_MUTED : FTheme.ERROR);
        nameInfo.setText(msg == null ? "Wird angelegt als " + n : msg);
        if (ok != null) ok.setEnabled(msg == null);
    }

    String getPrefClass() { return (String) prefClass.getSelectedItem(); }

    String getObject() { return (String) object.getSelectedItem(); }

    String getPrefName() { return name.getText().trim().toUpperCase(Locale.ROOT); }
}
