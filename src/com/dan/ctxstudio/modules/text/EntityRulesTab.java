package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.EntityDraft;
import com.dan.ctxstudio.model.EntityDraft.Item;
import com.dan.ctxstudio.model.EntityRule;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableRowSorter;

/**
 * Regeln einer Extraktions-Policy als Entwurf: Tabelle oben, Formular für die markierte Regel unten (Ausdruck,
 * Typ, Sprache, Kommentar) mit Prüfung und Rohansicht der Regel-XML. Gespeichert wird über die Kopfzeile des Moduls.
 */
final class EntityRulesTab extends EntityTab {

    // ✓ ✖ ⚠ fehlen in der Oberflächenschrift (erscheinen als Kästchen) – Windows-Symbolschrift dafür
    private static final String SYM_OK = "<font face='Segoe UI Symbol'>✓</font>";
    private static final String SYM_ERR = "<font face='Segoe UI Symbol'>✖</font>";
    private static final String SYM_WARN = "<font face='Segoe UI Symbol'>⚠</font>";

    /** Muster für die Syntaxhilfe: {Titel, Ausdruck, Typ, Erklärung}. */
    private static final String[][] PATTERNS = {
        {"Schiffsname", "((Kutter|Faehre|MS|Seenotkreuzer) [A-Z][a-z]+)", "schiffsname", "Schiffsart und ein großgeschriebenes Wort"},
        {"Entfernung in Seemeilen", "([0-9]+ (Seemeilen|sm))", "entfernung", "Zahl und Einheit"},
        {"Datum TT.MM.JJJJ", "([0-9]{1,2}\\.[0-9]{1,2}\\.[0-9]{4})", "datum", "Ziffern mit Punkten ohne Leerzeichen – an der Datenbank geprüft"},
        {"Funkrufzeichen", "(D[A-Z]{3})", "rufzeichen", "deutsches Rufzeichen: D und drei Buchstaben"},
        {"Windstärke", "(Bft [0-9]{1,2}|[0-9]{1,2} Beaufort)", "windstaerke", "Alternativen mit |"},
        {"E-Mail-Adresse", "(\\w+@\\w+\\.\\w+)", "email", "\\w steht für Buchstabe, Ziffer oder _"},
        {"Ziel nach „nach“", "nach ([A-Z][a-z]+)", "ziel", "nur die Klammergruppe wird zum Treffer – „nach“ selbst nicht"},
        {"Eingebetteter Typ", "(Hafen \\c(city))", "hafen", "\\c(typ) setzt einen Entitätstyp ein (laut Oracle-Doku; city stammt aus Oracles Wörterbuch)"},
    };

    private final RulesModel model = new RulesModel();
    private final FTable table = new FTable(model);
    private final FTextField filter = new FTextField("", 14);
    private final FButton addBtn = new FButton("Neu", FGlyph.PLUS, FButtonVariant.GHOST);
    private final FButton dupBtn = new FButton("Duplizieren", FGlyph.EXPORT, FButtonVariant.GHOST);
    private final FButton removeBtn = new FButton("Entfernen", FGlyph.TRASH, FButtonVariant.GHOST);
    private final FButton patternBtn = new FButton("Muster", FGlyph.SCRIPT, FButtonVariant.GHOST);

    private final JLabel idLabel = FLabel.title("–");
    private final FTextField expression = new FTextField("", 30);
    private final FComboBox<String> type = new FComboBox<>();
    private final FComboBox<String> language = new FComboBox<>(new String[]{"all", "english", "german"});
    private final FTextField comments = new FTextField("", 20);
    private final JLabel check = FLabel.dim(" ");
    private final JTextArea xml = new JTextArea(3, 30);
    private final FButton fromXml = new FButton("Aus XML übernehmen", FGlyph.CHECK, FButtonVariant.GHOST);
    private final JLabel info = FLabel.dim(" ");
    private final JPanel form = new JPanel(new BorderLayout(0, 6));

    private Item<EntityRule> editing;
    private boolean binding;
    /** Regel, die beim letzten Speichern als fehlerhaft gemeldet wurde. */
    private Integer brokenRule;
    private String brokenText;

    EntityRulesTab(Host host) {
        super(host);
        filter.setPlaceholder("Regeln filtern (Ausdruck, Typ, Kommentar)");
        filter.getDocument().addDocumentListener(listener(this::applyFilter));
        addBtn.setToolTipText("Neue Regel (nächste freie ID)");
        dupBtn.setToolTipText("Markierte Regel als neue Regel kopieren");
        removeBtn.setToolTipText("Markierte Regel entfernen – noch einmal klicken holt sie zurück");
        patternBtn.setToolTipText("Beispiele und Regeln zur Syntax");
        addBtn.addActionListener(e -> addRule(null));
        dupBtn.addActionListener(e -> { if (editing != null) addRule(editing.cur); });
        removeBtn.addActionListener(e -> toggleRemove());
        patternBtn.addActionListener(e -> patternMenu().show(patternBtn, 0, patternBtn.getHeight()));

        FToolbar tb = new FToolbar();
        tb.add(addBtn);
        tb.add(dupBtn);
        tb.add(removeBtn);
        tb.separator();
        tb.add(patternBtn);
        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);
        JPanel r1 = new JPanel(new BorderLayout());
        r1.setOpaque(false);
        r1.add(tb, BorderLayout.WEST);
        top.add(r1, BorderLayout.NORTH);
        top.add(filter, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        table.setDefaultRenderer(Object.class, new CellRenderer());
        table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) bind(); });
        sizeColumns();

        expression.setFont(FTheme.mono(13f));
        expression.setPlaceholder("POSIX-Ausdruck mit Klammergruppe, z. B. ([0-9]+ Seemeilen)");
        type.setEditable(true);
        language.setEditable(true);
        type.setToolTipText("Entitätstyp – Oracle speichert ihn klein; \\c(typ) im Ausdruck verweist auf einen Typ");
        language.setToolTipText("all = immer; sonst greift die Regel nur, wenn EXTRACT mit dieser Sprache läuft");
        comments.setPlaceholder("Kommentar (optional)");
        expression.getDocument().addDocumentListener(listener(this::formEdited));
        comments.getDocument().addDocumentListener(listener(this::formEdited));
        Component te = type.getEditor().getEditorComponent();
        if (te instanceof JTextField) ((JTextField) te).getDocument().addDocumentListener(listener(this::formEdited));
        type.addActionListener(e -> formEdited());
        Component le = language.getEditor().getEditorComponent();
        if (le instanceof JTextField) ((JTextField) le).getDocument().addDocumentListener(listener(this::formEdited));
        language.addActionListener(e -> formEdited());
        xml.setFont(FTheme.mono(12f));
        xml.setForeground(FTheme.TEXT);
        xml.setBackground(FTheme.PANEL);
        xml.setCaretColor(FTheme.TEAL_LIGHT);
        xml.setLineWrap(true);
        xml.setBorder(new EmptyBorder(6, 8, 6, 8));
        fromXml.setToolTipText("Die Rohansicht einlesen und ins Formular übernehmen");
        fromXml.addActionListener(e -> applyXml());
        expression.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                if (editing != null) showCheck(editing.cur);
            }
        });

        JPanel f = new JPanel();
        f.setOpaque(false);
        f.setLayout(new BoxLayout(f, BoxLayout.Y_AXIS));
        JPanel head = new JPanel(new BorderLayout(8, 0));
        head.setOpaque(false);
        head.add(idLabel, BorderLayout.WEST);
        JPanel tl = new JPanel(new GridLayout(1, 2, 8, 0));
        tl.setOpaque(false);
        tl.add(labeled("Typ", 30, type));
        tl.add(labeled("Sprache", 52, language));
        head.add(tl, BorderLayout.CENTER);
        // Prüfung direkt unter dem Ausdruck – im kleinen Fenster bleibt sie so sichtbar, das XML darunter nicht immer
        check.setVerticalAlignment(SwingConstants.TOP);
        check.setBorder(new EmptyBorder(0, 74, 0, 0));
        for (JComponent c : new JComponent[]{head, labeled("Ausdruck", 66, expression), check, labeled("Kommentar", 66, comments)}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            if (c != check) c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
            f.add(c);
            f.add(Box.createVerticalStrut(6));
        }
        form.setOpaque(false);
        form.setBorder(new EmptyBorder(8, 0, 0, 0));
        form.add(f, BorderLayout.NORTH);
        JPanel xmlCard = new JPanel(new BorderLayout(0, 4));
        xmlCard.setOpaque(false);
        JPanel xh = new JPanel(new BorderLayout());
        xh.setOpaque(false);
        xh.add(FLabel.dim("Regel-XML (so geht sie an ADD_EXTRACT_RULE)"), BorderLayout.WEST);
        xh.add(fromXml, BorderLayout.EAST);
        xmlCard.add(xh, BorderLayout.NORTH);
        xmlCard.add(new FScrollPane(xml), BorderLayout.CENTER);
        form.add(xmlCard, BorderLayout.CENTER);

        form.setMinimumSize(new Dimension(100, 120));
        JComponent tableWrap = table.wrap();
        tableWrap.setMinimumSize(new Dimension(100, 90));
        FSplitPane split = new FSplitPane(JSplitPane.VERTICAL_SPLIT, tableWrap, form);
        split.setResizeWeight(0.5);
        check.setText("<html><div style='width:400px'>" + SYM_OK + " 1 Klammergruppe</div></html>");
        split.setInitialTrailingSize(f.getPreferredSize().height + 8 + 30, 90);
        check.setText(" ");
        add(split, BorderLayout.CENTER);
        add(info, BorderLayout.SOUTH);
        bind();
    }

    private static DocumentListener listener(Runnable r) {
        return new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { r.run(); }
            @Override public void removeUpdate(DocumentEvent e) { r.run(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        };
    }

    private void sizeColumns() {
        int[] w = {96, 40, 120, 64, 340, 160};
        for (int i = 0; i < w.length && i < table.getColumnCount(); i++) table.getColumnModel().getColumn(i).setPreferredWidth(w[i]);
        table.getColumnModel().getColumn(0).setMaxWidth(120);
        table.getColumnModel().getColumn(1).setMaxWidth(56);
    }

    // -------------------------------------------------------------- Laden

    @Override
    void policyChanged() {
        brokenRule = null;
        brokenText = null;
        draftReset();
    }

    @Override
    void draftReset() {
        model.fireTableDataChanged();
        refreshTypes();
        applyFilter();
        if (table.getRowCount() > 0) table.getSelectionModel().setSelectionInterval(0, 0);
        else bind();
        updateInfo();
    }

    /** Nach einem gescheiterten Speichern: die schuldige Regel markieren. */
    void markBroken(Integer ruleId, String message) {
        brokenRule = ruleId;
        brokenText = message;
        model.fireTableDataChanged();
        if (ruleId != null) {
            List<Item<EntityRule>> rows = host.draft().rules;
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).cur.id == ruleId) {
                    int v = table.convertRowIndexToView(i);
                    if (v >= 0) {
                        table.getSelectionModel().setSelectionInterval(v, v);
                        table.scrollRectToVisible(table.getCellRect(v, 0, true));
                    }
                }
            }
        }
        bind();
    }

    private void refreshTypes() {
        Object keep = type.getEditor().getItem();
        binding = true;
        type.removeAllItems();
        for (String t : host.knownTypes()) type.addItem(t);
        type.getEditor().setItem(keep);
        binding = false;
    }

    private void updateInfo() {
        EntityDraft d = host.draft();
        if (host.current() == null) {
            info.setText("Keine Policy gewählt.");
            return;
        }
        long active = d.rules.stream().filter(i -> !i.deleted).count();
        int pending = 0;
        for (Item<EntityRule> i : d.rules) if (i.isNew() ? !i.deleted : (i.deleted || EntityDraft.changed(i))) pending++;
        StringBuilder b = new StringBuilder("<html>").append(active).append(active == 1 ? " Regel" : " Regeln");
        if (pending > 0) b.append(" · <font color='#F0A030'>").append(pending).append(" ausstehend</font>");
        long notCompiled = d.rules.stream().filter(i -> i.orig != null && i.orig.status != null && !"compiled".equals(i.orig.status)).count();
        if (notCompiled > 0) b.append(" · <font color='#F0A030'>").append(notCompiled).append(" nicht kompiliert – „Kompilieren“</font>");
        if (brokenRule != null) b.append(" · <font color='#E04058'>Regel ").append(brokenRule).append(" lädt nicht</font>");
        info.setText(b.append("</html>").toString());
    }

    private Item<EntityRule> selected() {
        int m = table.getSelectedModelRow();
        List<Item<EntityRule>> rows = host.draft().rules;
        return m < 0 || m >= rows.size() ? null : rows.get(m);
    }

    private void applyFilter() {
        @SuppressWarnings("unchecked") TableRowSorter<RulesModel> sorter = (TableRowSorter<RulesModel>) table.getRowSorter();
        if (sorter == null) return;
        String f = filter.getText().trim().toLowerCase(Locale.ROOT);
        if (f.isEmpty()) {
            sorter.setRowFilter(null);
            return;
        }
        sorter.setRowFilter(new RowFilter<RulesModel, Integer>() {
            @Override
            public boolean include(Entry<? extends RulesModel, ? extends Integer> e) {
                EntityRule r = host.draft().rules.get(e.getIdentifier()).cur;
                return (r.expression + " " + r.type + " " + r.comments + " " + r.id).toLowerCase(Locale.ROOT).contains(f);
            }
        });
    }

    // -------------------------------------------------------------- Formular

    private void bind() {
        editing = selected();
        binding = true;
        boolean on = editing != null && !editing.deleted && host.current() != null;
        for (JComponent c : new JComponent[]{expression, type, language, comments, xml, fromXml}) c.setEnabled(on);
        if (editing == null) {
            idLabel.setText(host.current() == null ? "–" : "Keine Regel gewählt");
            expression.setText("");
            type.getEditor().setItem("");
            language.setSelectedItem("all");
            comments.setText("");
            xml.setText("");
            check.setText(" ");
        } else {
            EntityRule r = editing.cur;
            idLabel.setText("Regel " + r.id + (editing.isNew() ? " (neu)" : "") + (editing.deleted ? " – entfernt" : ""));
            expression.setText(r.expression);
            expression.setCaretPosition(0);
            type.getEditor().setItem(r.type);
            language.getEditor().setItem(r.lang());
            comments.setText(r.comments);
            xml.setText(r.toPrettyXml());
            showCheck(r);
        }
        binding = false;
        updateButtons();
    }

    private void formEdited() {
        if (binding || editing == null || editing.deleted) return;
        EntityRule r = editing.cur;
        r.expression = expression.getText();
        Object t = type.getEditor().getItem();
        r.type = t == null ? "" : t.toString().trim();
        Object l = language.getEditor().getItem();
        r.language = l == null || l.toString().trim().isEmpty() ? "all" : l.toString().trim();
        r.comments = comments.getText();
        binding = true;
        xml.setText(r.toPrettyXml());
        binding = false;
        showCheck(r);
        int m = host.draft().rules.indexOf(editing);
        if (m >= 0) model.fireTableRowsUpdated(m, m);
        updateInfo();
        host.draftChanged();
    }

    private void applyXml() {
        if (editing == null) return;
        try {
            EntityRule r = EntityRule.fromXml(xml.getText(), editing.cur.id);
            editing.cur = r;
            bind();
            formEdited();
        } catch (IllegalArgumentException ex) {
            check.setText("<html><font color='#E04058'>XML nicht lesbar:</font> " + esc(ex.getMessage()) + "</html>");
        }
    }

    private void showCheck(EntityRule r) {
        // Swing rechnet CSS-px mal 1,3 – deshalb geteilt, damit der Text in die Breite des Ausdrucksfelds passt
        int width = (expression.getWidth() > 100 ? expression.getWidth() - 8 : 380) * 10 / 13;
        StringBuilder b = new StringBuilder("<html><div style='width:" + width + "px'>");
        if (brokenRule != null && brokenRule == r.id && brokenText != null) {
            b.append("<font color='#E04058'>Oracle: ").append(esc(brokenText)).append("</font><br>");
        }
        boolean active = editing != null && (editing.isNew() || EntityDraft.changed(editing));
        List<String> problems = r.problems();
        List<String> warnings = r.warnings();
        for (String p : problems) b.append("<font color='").append(active ? "#E04058" : "#F0A030").append("'>").append(SYM_ERR).append(' ').append(esc(p)).append("</font><br>");
        for (String w : warnings) b.append("<font color='#F0A030'>").append(SYM_WARN).append(' ').append(esc(w)).append("</font><br>");
        if (problems.isEmpty() && warnings.isEmpty()) {
            b.append("<font color='#2ECC8F'>").append(SYM_OK).append("</font> <font color='#8A9AAA'>").append(EntityRule.groups(r.expression)).append(" Klammergruppe(n) – Treffer ist die erste</font>");
        }
        check.setText(b.append("</div></html>").toString());
    }

    private void updateButtons() {
        boolean pol = host.current() != null;
        Item<EntityRule> s = selected();
        addBtn.setEnabled(pol);
        dupBtn.setEnabled(pol && s != null);
        removeBtn.setEnabled(pol && s != null);
        patternBtn.setEnabled(pol);
        removeBtn.setText(s != null && s.deleted ? "Zurückholen" : "Entfernen");
    }

    // -------------------------------------------------------------- Bearbeiten

    private void addRule(EntityRule template) {
        if (host.current() == null) return;
        EntityRule r = template == null ? new EntityRule() : template.copy();
        r.id = host.draft().nextRuleId();
        r.status = null;
        if (template == null) {
            r.expression = "()";
            r.type = "";
        }
        Item<EntityRule> it = host.draft().addRule(r);
        model.fireTableDataChanged();
        filter.setText("");
        int v = table.convertRowIndexToView(host.draft().rules.indexOf(it));
        if (v >= 0) {
            table.getSelectionModel().setSelectionInterval(v, v);
            table.scrollRectToVisible(table.getCellRect(v, 0, true));
        }
        host.draftChanged();
        updateInfo();
        SwingUtilities.invokeLater(() -> {
            expression.requestFocusInWindow();
            if ("()".equals(expression.getText())) expression.setCaretPosition(1);
        });
    }

    private void toggleRemove() {
        Item<EntityRule> s = selected();
        if (s == null) return;
        if (s.isNew()) host.draft().rules.remove(s);
        else s.deleted = !s.deleted;
        model.fireTableDataChanged();
        bind();
        updateInfo();
        host.draftChanged();
    }

    /** Muster an der Schreibmarke einsetzen bzw. als neue Regel anlegen. */
    private JPopupMenu patternMenu() {
        JPopupMenu m = new JPopupMenu();
        for (String[] p : PATTERNS) {
            JMenuItem it = new JMenuItem("<html><b>" + esc(p[0]) + "</b>&nbsp;&nbsp;<code>" + esc(p[1]) + "</code><br><font color='#8A9AAA'>"
                    + esc(p[3]) + "</font></html>");
            it.addActionListener(e -> {
                EntityRule r = new EntityRule();
                r.expression = p[1];
                r.type = p[2];
                r.comments = p[0];
                addRule(r);
            });
            m.add(it);
        }
        m.addSeparator();
        JMenuItem help = new JMenuItem("<html><b>Was Oracle 21c verlangt</b> (an der Datenbank geprüft)</html>");
        help.addActionListener(e -> FDialogs.info(this, "Syntax der Extraktionsregeln",
                "• Der Treffer ist die erste Klammergruppe ( … ). Ohne Gruppe findet die Regel nie etwas.\n"
                + "• POSIX-Ausdrücke mit {m,n}, |, [ ], \\w; Groß-/Kleinschreibung zählt.\n"
                + "• Muster greifen auf ganze Wörter und nicht über Satzgrenzen: „4 Mai 2025“ wird gefunden, „3. Mai 2025“ nicht – "
                + "der Punkt beendet für die englische Satzerkennung den Satz.\n"
                + "• Umlaute in Zeichenklassen [ … ] verschieben gelegentlich Treffer; Alternativen (ä|ae) sind sicherer.\n"
                + "• \\c(typ) setzt einen anderen Entitätstyp ein, z. B. (Hafen \\c(city)).\n"
                + "• language=\"german\" lässt eine Regel nur greifen, wenn EXTRACT mit dieser Sprache läuft (all = immer).\n"
                + "• Seit 21c gibt es kein refid mehr, und eigene Typen brauchen kein „x“ davor; Oracle speichert Typen klein.\n"
                + "• Ein falscher Ausdruck wird von Oracle angenommen und legt danach die ganze Policy lahm (DRG-13735). "
                + "Das Studio prüft deshalb jeden Entwurf zuerst in einer temporären Policy."));
        m.add(help);
        return m;
    }

    @Override
    String script() {
        if (host.current() == null) return "-- Keine Policy gewählt.";
        return TextAnalysisModule.draftScript(host.current().name, host.draft());
    }

    @Override
    String hint() {
        int n = host.draft().pending();
        return n == 0 ? "Keine ausstehenden Änderungen" : n + " Änderungen – „Speichern“ prüft und führt sie aus";
    }

    // -------------------------------------------------------------- Tabelle

    private final class RulesModel extends AbstractTableModel {
        private final String[] cols = {"Status", "ID", "Typ", "Sprache", "Ausdruck", "Kommentar"};

        @Override public int getRowCount() { return host.draft().rules.size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int c) { return cols[c]; }

        @Override
        public Class<?> getColumnClass(int c) { return c == 1 ? Integer.class : Object.class; }

        @Override
        public Object getValueAt(int row, int c) {
            Item<EntityRule> i = host.draft().rules.get(row);
            EntityRule r = i.cur;
            switch (c) {
                case 0: return status(i);
                case 1: return r.id;
                case 2: return r.type;
                case 3: return r.lang();
                case 4: return r.expression;
                default: return r.comments;
            }
        }
    }

    private String status(Item<EntityRule> i) {
        if (i.deleted) return "entfernt";
        if (i.isNew()) return "neu";
        if (EntityDraft.changed(i)) return "geändert";
        if (brokenRule != null && brokenRule == i.cur.id) return "Fehler";
        return statusLabel(i.orig.status);
    }

    private final class CellRenderer extends FTableStyler.StripeRenderer {
        CellRenderer() {
            FTableStyler.standard().super();
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, value, sel, focus, row, col);
            int m = t.convertRowIndexToModel(row);
            int c = t.convertColumnIndexToModel(col);
            Item<EntityRule> i = host.draft().rules.get(m);
            l.setHorizontalAlignment(c == 1 ? SwingConstants.RIGHT : SwingConstants.LEFT);
            l.setFont(c == 4 ? FTheme.mono(12f) : c == 0 ? FTheme.FONT_SMALL.deriveFont(Font.BOLD) : t.getFont());
            l.setToolTipText(c == 4 ? i.cur.expression : null);
            if (!sel) {
                String s = status(i);
                if (c == 0) l.setForeground("Fehler".equals(s) || "entfernt".equals(s) ? FTheme.ERROR : "neu".equals(s) ? FTheme.TEAL_LIGHT : FTheme.WARN);
                else if (i.deleted) l.setForeground(FTheme.TEXT_MUTED);
                else if (i.isNew()) l.setForeground(FTheme.TEAL_LIGHT);
                else if (EntityDraft.changed(i)) l.setForeground(FTheme.WARN);
                if (c == 4 && !i.deleted && (i.isNew() || EntityDraft.changed(i)) && !i.cur.problems().isEmpty()) l.setForeground(FTheme.ERROR);
            }
            if (i.deleted && c > 0) l.setText("<html><nobr><strike>" + esc(l.getText()) + "</strike></nobr></html>");
            return l;
        }
    }
}
