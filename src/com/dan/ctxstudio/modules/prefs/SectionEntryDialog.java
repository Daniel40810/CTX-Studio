package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.SectionEntry;
import com.dan.ctxstudio.model.SectionEntry.Kind;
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
 * Sections zu einer Section Group hinzufügen. Angeboten werden nur die Arten, die der Gruppentyp erlaubt.
 * Viele auf einmal: eine Zeile je Section, „TAG“ (Name wird abgeleitet) oder „NAME=TAG“; Spezial-Sections per Häkchen.
 */
class SectionEntryDialog extends FDialog {

    private final FComboBox<Kind> kind = new FComboBox<>();
    private final JTextArea lines = new JTextArea(8, 34);
    private final JLabel linesHint = FLabel.dim(" ");
    private final FCheckBox visible = new FCheckBox("sichtbar – Inhalt auch ohne WITHIN findbar");
    private final FComboBox<String> datatype = new FComboBox<>();
    private final JPanel options = new JPanel(new CardLayout());
    private final FCheckBox sentence = new FCheckBox("SENTENCE – Sätze (WITHIN SENTENCE)");
    private final FCheckBox paragraph = new FCheckBox("PARAGRAPH – Absätze (WITHIN PARAGRAPH)");
    private final JPanel cards = new JPanel(new CardLayout());
    private final JLabel info = FLabel.dim(" ");

    SectionEntryDialog(Window owner, String groupType, Set<Kind> allowed, Kind preset) {
        super(owner, "Sections hinzufügen");
        setLogo(FGlyph.PLUS);
        for (Kind k : allowed) kind.addItem(k);
        if (preset != null && allowed.contains(preset)) kind.setSelectedItem(preset);
        for (String t : SectionEntry.SDATA_TYPES) datatype.addItem(t);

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

        options.setOpaque(false);
        options.add(new JLabel(), "none");
        options.add(visible, "field");
        JPanel dt = new JPanel(new BorderLayout(8, 0));
        dt.setOpaque(false);
        dt.add(FLabel.text("Datentyp"), BorderLayout.WEST);
        dt.add(datatype, BorderLayout.CENTER);
        options.add(dt, "sdata");

        JPanel textCard = new JPanel(new BorderLayout(0, 6));
        textCard.setOpaque(false);
        textCard.add(linesHint, BorderLayout.NORTH);
        textCard.add(new FScrollPane(lines), BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout(12, 0));
        south.setOpaque(false);
        south.add(paste, BorderLayout.WEST);
        south.add(options, BorderLayout.CENTER);
        textCard.add(south, BorderLayout.SOUTH);

        sentence.addActionListener(e -> updateInfo());
        paragraph.addActionListener(e -> updateInfo());
        JPanel special = new Forms()
                .full(sentence)
                .full(paragraph)
                .full(FLabel.dim("<html>Spezial-Sections erkennt der Lexer selbst – ohne Tag.</html>"))
                .panel();
        JPanel specialTop = new JPanel(new BorderLayout());
        specialTop.setOpaque(false);
        specialTop.add(special, BorderLayout.NORTH);

        cards.setOpaque(false);
        cards.add(textCard, "text");
        cards.add(specialTop, "special");

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setOpaque(false);
        body.add(new Forms().add("Art", kind).full(FLabel.dim("Section Group vom Typ " + groupType)).panel(), BorderLayout.NORTH);
        body.add(cards, BorderLayout.CENTER);
        info.setBorder(new EmptyBorder(4, 0, 0, 0));
        body.add(info, BorderLayout.SOUTH);
        getBody().add(body);
        getBody().setPreferredSize(new Dimension(540, 380));
        kind.addActionListener(e -> switchKind());
        addOkCancel("Hinzufügen");
        switchKind();
    }

    private Kind selected() {
        Kind k = (Kind) kind.getSelectedItem();
        return k == null ? Kind.ZONE : k;
    }

    private void switchKind() {
        Kind k = selected();
        ((CardLayout) cards.getLayout()).show(cards, k == Kind.SPECIAL ? "special" : "text");
        ((CardLayout) options.getLayout()).show(options, k == Kind.FIELD ? "field" : k == Kind.SDATA ? "sdata" : "none");
        String hint;
        switch (k) {
            case STOP: hint = "Ein Tag je Zeile – dieser Tag wird nicht als Section indiziert."; break;
            case ATTR: hint = "Je Zeile element@attribut oder NAME=element@attribut."; break;
            case ZONE: hint = "Je Zeile TAG oder NAME=TAG – Zonen dürfen verschachtelt sein und sich wiederholen."; break;
            case FIELD: hint = "Je Zeile TAG oder NAME=TAG – Felder sind schneller, aber nicht verschachtelbar."; break;
            default: hint = "Je Zeile TAG oder NAME=TAG (Name wird sonst aus dem Tag abgeleitet).";
        }
        linesHint.setText(hint);
        updateInfo();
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

    private void updateInfo() {
        int n = getEntries().size();
        info.setText(n == 1 ? "1 Section erkannt" : n + " Sections erkannt");
    }

    /** Ergebnis: neue Sections, Duplikate innerhalb der Eingabe sind schon entfernt. */
    List<SectionEntry> getEntries() {
        Kind k = selected();
        Set<SectionEntry> out = new LinkedHashSet<>();
        if (k == Kind.SPECIAL) {
            if (sentence.isSelected()) out.add(SectionEntry.of(Kind.SPECIAL, "SENTENCE", null, false, null));
            if (paragraph.isSelected()) out.add(SectionEntry.of(Kind.SPECIAL, "PARAGRAPH", null, false, null));
            return new ArrayList<>(out);
        }
        String dt = k == Kind.SDATA ? (String) datatype.getSelectedItem() : null;
        for (String raw : lines.getText().split("[\\r\\n;]+")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            String name, tag;
            int eq = line.indexOf('=');
            if (k == Kind.STOP) {
                name = null;
                tag = line;
            } else if (eq > 0) {
                name = line.substring(0, eq).trim();
                tag = line.substring(eq + 1).trim();
            } else {
                tag = line;
                name = SectionEntry.deriveName(tag);
            }
            out.add(SectionEntry.of(k, name, tag, visible.isSelected(), dt));
        }
        return new ArrayList<>(out);
    }
}
