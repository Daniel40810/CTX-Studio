package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.PreferenceSpec;
import com.dan.ctxstudio.model.SubLexerEntry;
import com.dan.ctxstudio.templates.Template;
import com.dan.ctxstudio.templates.TemplateEntry;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.Function;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Vorlage anwenden: Präfix wählen, entstehende Namen samt Konflikten prüfen, Skript ansehen.
 * Angelegt wird erst nach „Anlegen“ – alles oder nichts.
 */
class TemplateApplyDialog extends FDialog {

    private final Template template;
    private final Function<String, Set<String>> existing;
    private final FTextField prefix = new FTextField("", 14);
    private final FRowTableModel model = new FRowTableModel("In der Vorlage", "Wird angelegt als", "Klasse · Objekt", "Status");
    private final FTable table = new FTable(model);
    private final FCodeEditor preview = new FCodeEditor();
    private final FCheckBox toWizard = new FCheckBox("Danach im Index-Wizard öffnen (passende Einträge vorgewählt)");
    private final JLabel info = FLabel.dim(" ");
    private FButton ok;

    /**
     * @param existing  eigene Namen je Namensraum (PREF, STOPLIST, SECTION_GROUP), Großschrift
     */
    TemplateApplyDialog(Window owner, Template template, String suggestedPrefix, Function<String, Set<String>> existing) {
        super(owner, "Vorlage anwenden – " + template.name);
        setLogo(FGlyph.PLAY);
        this.template = template;
        this.existing = existing;
        prefix.setText(suggestedPrefix);
        prefix.setPlaceholder("z. B. CD_");
        prefix.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refresh(); }
            @Override public void removeUpdate(DocumentEvent e) { refresh(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        toWizard.setSelected(true);
        preview.setEditable(false);
        int[] widths = {150, 170, 190, 150};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);

        JPanel left = new JPanel(new BorderLayout(0, 8));
        left.setOpaque(false);
        left.add(new Forms()
                .add("Präfix", prefix)
                .full(FLabel.dim("<html>Ersetzt " + TemplateEntry.PREFIX + " in allen Namen – auch in Verweisen auf Sub-Lexer derselben Vorlage.</html>"))
                .panel(), BorderLayout.NORTH);
        FScrollPane ts = table.wrap();
        ts.setPreferredSize(new Dimension(660, 170));
        left.add(ts, BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout(0, 4));
        south.setOpaque(false);
        south.add(toWizard, BorderLayout.NORTH);
        south.add(info, BorderLayout.SOUTH);
        left.add(south, BorderLayout.SOUTH);

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setOpaque(false);
        body.add(left, BorderLayout.NORTH);
        body.add(preview.wrap(), BorderLayout.CENTER);
        getBody().add(body);
        getBody().setPreferredSize(new Dimension(700, 620));
        ok = addOkCancel("Anlegen");
        refresh();
    }

    String getPrefix() {
        return prefix.getText().trim().toUpperCase(Locale.ROOT);
    }

    boolean openWizard() {
        return toWizard.isSelected();
    }

    private void refresh() {
        String p = getPrefix();
        List<Object[]> rows = new ArrayList<>();
        int conflicts = 0, invalid = 0;
        Map<String, Set<String>> seen = new HashMap<>();
        // Sub-Lexer-Verweise: entweder ein Lexer dieser Vorlage oder ein schon vorhandener eigener Lexer
        Set<String> available = new HashSet<>(existing.apply("PREF"));
        for (TemplateEntry e : template.entries) if ("LEXER".equals(e.prefClass) && !e.isMultiLexer()) available.add(e.resolve(p));
        for (TemplateEntry e : template.creationOrder()) {
            String n = e.resolve(p);
            String missing = null;
            if (e.isMultiLexer()) {
                for (SubLexerEntry s : e.subLexers) {
                    String r = s.subLexer.replace(TemplateEntry.PREFIX, p).toUpperCase(Locale.ROOT);
                    if (!available.contains(r)) { missing = r; break; }
                }
            }
            String status;
            if (!PreferenceSpec.isValidName(n) || n.startsWith("CTXS_TEST_")) { status = "ungültiger Name"; invalid++; }
            else if (missing != null) { status = "Sub-Lexer " + missing + " fehlt"; invalid++; }
            else if (existing.apply(e.namespace()).contains(n)) { status = "existiert schon"; conflicts++; }
            else if (!seen.computeIfAbsent(e.namespace(), k -> new HashSet<>()).add(n)) { status = "doppelt in der Vorlage"; invalid++; }
            else status = "frei";
            rows.add(new Object[]{e.name, n, e.prefClass + " · " + e.object, status});
        }
        model.setRows(rows);
        preview.setText(template.script(p));
        preview.setCaretPosition(0);
        boolean good = conflicts == 0 && invalid == 0;
        ok.setEnabled(good);
        if (good) {
            info.setForeground(FTheme.TEXT_MUTED);
            info.setText(rows.size() == 1 ? "1 Eintrag wird angelegt."
                    : rows.size() + " Einträge werden angelegt. Scheitert einer, werden die schon angelegten wieder entfernt.");
        } else {
            info.setForeground(FTheme.ERROR);
            info.setText((conflicts > 0 ? conflicts + " Name(n) gibt es schon" : "") + (conflicts > 0 && invalid > 0 ? " · " : "")
                    + (invalid > 0 ? invalid + " Eintrag/Einträge mit ungültigem Namen oder fehlendem Sub-Lexer" : "")
                    + " – siehe Status.");
        }
    }
}
