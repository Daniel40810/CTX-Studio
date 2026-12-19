package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.StopEntry;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Einträge zu einer Stoplist hinzufügen: viele Wörter oder Themen auf einmal (eine Zeile je Eintrag,
 * auch aus der Zwischenablage) oder eine Stopclass mit optionalem Muster.
 */
class StopEntryDialog extends FDialog {

    private final boolean multi;
    private static final String WORDS = "Stoppwörter", CLASS = "Stopclass", THEMES = "Stopthemen";
    private final FComboBox<String> kind = new FComboBox<>();
    private final JTextArea lines = new JTextArea(9, 34);
    private final FComboBox<String> language = new FComboBox<>();
    private final FTextField className = new FTextField("", 20);
    private final FTextField pattern = new FTextField("", 20);
    private final JLabel info = FLabel.dim(" ");
    private final JPanel cards = new JPanel(new CardLayout());
    private final JPanel languageRow;

    StopEntryDialog(Window owner, boolean multi, List<String> languages, StopEntry.Type preset) {
        super(owner, "Einträge hinzufügen");
        setLogo(FGlyph.PLUS);
        this.multi = multi;
        kind.addItem(WORDS);
        kind.addItem(CLASS);
        if (!multi) kind.addItem(THEMES);
        for (String s : languages) language.addItem(s);
        language.setEditable(true);
        language.setSelectedItem("GERMAN");

        lines.setFont(FTheme.mono(13f));
        lines.setBackground(new Color(0x0B0F14));
        lines.setForeground(FTheme.TEXT);
        lines.setCaretColor(FTheme.TEAL);
        lines.setMargin(new Insets(6, 8, 6, 8));
        lines.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { updateInfo(); }
            @Override public void removeUpdate(DocumentEvent e) { updateInfo(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        FButton paste = new FButton("Aus Zwischenablage", FGlyph.EXPORT, FButtonVariant.GHOST);
        paste.addActionListener(e -> pasteClipboard());
        JPanel textCard = new JPanel(new BorderLayout(0, 6));
        textCard.setOpaque(false);
        textCard.add(FLabel.dim("Ein Eintrag je Zeile (auch durch Komma, Semikolon oder Tab getrennt)."), BorderLayout.NORTH);
        textCard.add(new FScrollPane(lines), BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout(8, 0));
        south.setOpaque(false);
        south.add(paste, BorderLayout.WEST);
        languageRow = new JPanel(new BorderLayout(8, 0));
        languageRow.setOpaque(false);
        languageRow.add(FLabel.text("Sprache"), BorderLayout.WEST);
        languageRow.add(language, BorderLayout.CENTER);
        languageRow.setVisible(multi);
        south.add(languageRow, BorderLayout.CENTER);
        textCard.add(south, BorderLayout.SOUTH);

        className.setPlaceholder("z. B. NUMBERS oder eigener Name");
        pattern.setPlaceholder("optional: regulärer Ausdruck, z. B. [0-9]+");
        JPanel classCard = new Forms()
                .add("Klasse", className)
                .add("Muster", pattern)
                .full(FLabel.dim("<html>NUMBERS ist vordefiniert (ohne Muster). Eigene Klassen brauchen ein Muster.</html>"))
                .panel();
        cards.setOpaque(false);
        cards.add(textCard, "text");
        JPanel classTop = new JPanel(new BorderLayout());
        classTop.setOpaque(false);
        classTop.add(classCard, BorderLayout.NORTH);
        cards.add(classTop, "class");

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setOpaque(false);
        body.add(new Forms().add("Art", kind).panel(), BorderLayout.NORTH);
        body.add(cards, BorderLayout.CENTER);
        info.setBorder(new EmptyBorder(4, 0, 0, 0));
        body.add(info, BorderLayout.SOUTH);
        getBody().add(body);
        getBody().setPreferredSize(new Dimension(500, 360));
        kind.addActionListener(e -> switchKind());
        if (preset == StopEntry.Type.CLASS) kind.setSelectedItem(CLASS);
        else if (preset == StopEntry.Type.THEME && !multi) kind.setSelectedItem(THEMES);
        addOkCancel("Hinzufügen");
        switchKind();
    }

    private void switchKind() {
        StopEntry.Type t = selectedType();
        ((CardLayout) cards.getLayout()).show(cards, t == StopEntry.Type.CLASS ? "class" : "text");
        languageRow.setVisible(multi && t == StopEntry.Type.WORD);
        updateInfo();
    }

    /** Text im Sprachfeld – auch ohne Enter (die F-Buttons nehmen keinen Fokus, das Feld übernimmt sonst nicht). */
    private String languageText() {
        Object v = language.getEditor().getItem();
        String s = v == null ? "" : v.toString().trim().toUpperCase(Locale.ROOT);
        return s.isEmpty() ? "ALL" : s;
    }

    private StopEntry.Type selectedType() {
        Object k = kind.getSelectedItem();
        return CLASS.equals(k) ? StopEntry.Type.CLASS : THEMES.equals(k) ? StopEntry.Type.THEME : StopEntry.Type.WORD;
    }

    private void pasteClipboard() {
        try {
            Object s = Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
            if (s != null) {
                String cur = lines.getText();
                lines.setText(cur.isEmpty() || cur.endsWith("\n") ? cur + s : cur + "\n" + s);
            }
        } catch (Exception ex) {
            info.setText("Zwischenablage enthält keinen Text.");
        }
    }

    private List<String> tokens() {
        Set<String> seen = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        for (String p : lines.getText().split("[\\r\\n,;\\t]+")) {
            String t = p.trim();
            if (!t.isEmpty() && seen.add(t.toUpperCase(Locale.ROOT))) out.add(t);
        }
        return out;
    }

    private void updateInfo() {
        StopEntry.Type t = selectedType();
        if (t == StopEntry.Type.CLASS) info.setText(" ");
        else info.setText(tokens().size() + " Einträge erkannt");
    }

    /** Ergebnis: neue Einträge (Duplikate innerhalb der Eingabe sind schon entfernt). */
    List<StopEntry> getEntries() {
        List<StopEntry> l = new ArrayList<>();
        StopEntry.Type t = selectedType();
        if (t == StopEntry.Type.CLASS) {
            String n = className.getText().trim().toUpperCase(Locale.ROOT);
            if (!n.isEmpty()) l.add(new StopEntry(StopEntry.Type.CLASS, n, null, pattern.getText()));
            return l;
        }
        String lang = multi && t == StopEntry.Type.WORD ? languageText() : null;
        for (String s : tokens()) l.add(new StopEntry(t, s, lang, null));
        return l;
    }
}
