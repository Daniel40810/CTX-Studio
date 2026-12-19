package com.dan.ctxstudio.modules.thes;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxQueryDao;
import com.dan.ctxstudio.dal.CtxThesDao;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Expansion: zeigt, was Oracle aus einem Begriff macht – über die Prozedurform von CTX_THES mit Ebene und
 * Beziehung je Zeile und die Funktionsform als String. Optional gegen einen Index: COUNT_HITS des bloßen
 * Begriffs gegen den Thesaurus-Operator, und Übergabe ins Query-Labor.
 */
class ExpansionTab extends JPanel {

    interface Host {
        String thesaurus();
        int pending();
        void openQuery(String index, String query);
    }

    private final Host host;
    private final FTextField term = new FTextField("", 18);
    private final FComboBox<String> op = new FComboBox<>(CtxThesDao.OPERATORS);
    private final FComboBox<Integer> level = new FComboBox<>(new Integer[]{1, 2, 3, 4, 5, 6, 7, 8, 9});
    private final FComboBox<String> language = new FComboBox<>();
    private final FButton runBtn = new FButton("Expandieren", FGlyph.PLAY, FButtonVariant.PRIMARY);
    private final JLabel opInfo = FLabel.dim(" ");
    private final FRowTableModel model = new FRowTableModel("Ebene", "Beziehung", "Begriff").types(Integer.class, String.class, String.class);
    private final FTable table = new FTable(model);
    private final JTextArea raw = new JTextArea(3, 40);
    private final FComboBox<String> index = new FComboBox<>();
    private final FButton countBtn = new FButton("Treffer zählen", FGlyph.SEARCH, FButtonVariant.GHOST);
    private final FButton labBtn = new FButton("Im Query-Labor", FGlyph.QUERY, FButtonVariant.GHOST);
    private final JLabel hits = FLabel.text(" ");
    private final JLabel pendingNote = FLabel.dim(" ");

    ExpansionTab(Host host) {
        super(new BorderLayout(0, 8));
        this.host = host;
        setOpaque(false);
        setBorder(new EmptyBorder(10, 4, 4, 4));

        term.setPlaceholder("Begriff");
        language.setEditable(true);
        level.setSelectedItem(1);
        op.addActionListener(e -> updateControls());
        runBtn.addActionListener(e -> expand());
        term.addActionListener(e -> expand());
        countBtn.addActionListener(e -> countHits());
        labBtn.addActionListener(e -> toQueryLab());
        countBtn.setToolTipText("CTX_QUERY.COUNT_HITS: bloßer Begriff gegen den Thesaurus-Operator");
        labBtn.setToolTipText("Den Thesaurus-Operator als Abfrage im Query-Labor öffnen");

        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        JPanel row1 = new JPanel(new BorderLayout(8, 0));
        row1.setOpaque(false);
        JLabel tl = FLabel.dim("Begriff");
        tl.setPreferredSize(new Dimension(56, tl.getPreferredSize().height));
        row1.add(tl, BorderLayout.WEST);
        row1.add(term, BorderLayout.CENTER);
        row1.add(runBtn, BorderLayout.EAST);
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        row2.setOpaque(false);
        JLabel ol = FLabel.dim("Operator");
        ol.setPreferredSize(new Dimension(48, ol.getPreferredSize().height));
        row2.add(ol);
        op.setPreferredSize(new Dimension(96, op.getPreferredSize().height));
        row2.add(op);
        row2.add(FLabel.dim("Ebene"));
        level.setPreferredSize(new Dimension(72, level.getPreferredSize().height));
        row2.add(level);
        row2.add(FLabel.dim("Sprache"));
        language.setPreferredSize(new Dimension(136, language.getPreferredSize().height));
        row2.add(language);
        pendingNote.setForeground(FTheme.WARN);
        for (JComponent c : new JComponent[]{row1, row2, opInfo, pendingNote}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
            form.add(c);
            form.add(Box.createVerticalStrut(6));
        }
        ((FlowLayout) row2.getLayout()).setHgap(8);
        row2.setBorder(BorderFactory.createEmptyBorder(0, -8, 0, 0));
        add(form, BorderLayout.NORTH);

        table.getColumnModel().getColumn(0).setPreferredWidth(50);
        table.getColumnModel().getColumn(1).setPreferredWidth(90);
        table.getColumnModel().getColumn(2).setPreferredWidth(260);
        raw.setEditable(false);
        raw.setLineWrap(true);
        raw.setWrapStyleWord(true);
        raw.setFont(FTheme.mono(12f));
        raw.setForeground(FTheme.TEXT_DIM);
        raw.setBackground(FTheme.PANEL);
        raw.setBorder(new EmptyBorder(6, 8, 6, 8));
        JPanel center = new JPanel(new BorderLayout(0, 6));
        center.setOpaque(false);
        center.add(table.wrap(), BorderLayout.CENTER);
        center.add(new FScrollPane(raw), BorderLayout.SOUTH);
        add(center, BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout(0, 6));
        south.setOpaque(false);
        JPanel row = new JPanel(new GridBagLayout());
        row.setOpaque(false);
        GridBagConstraints r = new GridBagConstraints();
        r.insets = new Insets(0, 0, 0, 8);
        row.add(FLabel.dim("Index"), r);
        r.fill = GridBagConstraints.HORIZONTAL;
        r.weightx = 1;
        index.setPreferredSize(new Dimension(120, index.getPreferredSize().height));
        row.add(index, r);
        r.fill = GridBagConstraints.NONE;
        r.weightx = 0;
        row.add(countBtn, r);
        r.insets = new Insets(0, 0, 0, 0);
        row.add(labBtn, r);
        south.add(row, BorderLayout.NORTH);
        south.add(hits, BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);
        updateControls();
        reset();
    }

    void setTerm(String key) {
        term.setText(key == null ? "" : key.toLowerCase(Locale.ROOT));
    }

    void setIndexes(List<String> names) {
        Object keep = index.getSelectedItem();
        index.removeAllItems();
        for (String n : names) index.addItem(n);
        if (keep != null) index.setSelectedItem(keep);
        updateControls();
    }

    void setLanguages(Collection<String> langs) {
        Object keep = language.getEditor().getItem();
        language.removeAllItems();
        for (String l : langs) language.addItem(l);
        language.setSelectedItem(keep == null || keep.toString().isEmpty() ? "ENGLISH" : keep);
    }

    void reset() {
        model.clear();
        raw.setText("Begriff und Operator wählen, dann „Expandieren“. Oracle liefert den Begriff selbst als Ebene 0 mit.");
        hits.setText(" ");
    }

    /** Hinweis, wenn der Entwurf noch ungespeicherte Änderungen hat – die Expansion sieht nur die Datenbank. */
    void refreshPending() {
        int n = host.pending();
        pendingNote.setText(n == 0 ? " " : "Die Expansion liest den gespeicherten Stand – " + n
                + (n == 1 ? " Änderung ist" : " Änderungen sind") + " noch nicht gespeichert.");
    }

    private String opName() {
        Object o = op.getSelectedItem();
        return o == null ? "SYN" : o.toString();
    }

    private String lang() {
        Object v = language.getEditor().getItem();
        return v == null ? "" : v.toString().trim().toUpperCase(Locale.ROOT);
    }

    private void updateControls() {
        String o = opName();
        level.setEnabled(CtxThesDao.hasLevel(o));
        language.setEnabled(CtxThesDao.hasLanguage(o));
        opInfo.setText(o + ": " + CtxThesDao.describe(o));
        boolean idx = index.getItemCount() > 0;
        countBtn.setEnabled(idx);
        labBtn.setEnabled(idx);
        if (!idx) hits.setText("Kein eigener CONTEXT-Index – COUNT_HITS und Query-Labor brauchen einen.");
    }

    private StudioContext ctx() { return StudioContext.get(); }

    private boolean ready() {
        if (host.thesaurus() == null) {
            FDialogs.info(this, "Expansion", "Bitte zuerst einen Thesaurus wählen.");
            return false;
        }
        if (term.getText().trim().isEmpty()) {
            FDialogs.info(this, "Expansion", "Bitte einen Begriff eingeben.");
            return false;
        }
        if (CtxThesDao.hasLanguage(opName()) && lang().isEmpty()) {
            FDialogs.info(this, "Expansion", "Bitte eine Sprache angeben.");
            return false;
        }
        return true;
    }

    private void expand() {
        if (!ready()) return;
        final String o = opName(), t = term.getText().trim(), th = host.thesaurus(), lg = lang();
        final int lv = (Integer) level.getSelectedItem();
        refreshPending();
        ctx().run("Expansion " + o + "(" + t + ")", () -> new CtxThesDao(ctx().getSession()).expand(o, t, lv, lg, th), e -> {
            List<Object[]> rows = new ArrayList<>();
            for (Object[] r : e.rows) {
                int depth = r[0] instanceof Integer ? (Integer) r[0] : 0;
                StringBuilder ind = new StringBuilder();
                for (int i = 0; i < depth; i++) ind.append("    ");
                rows.add(new Object[]{r[0], "PHRASE".equals(r[1]) ? "Begriff" : r[1], ind + String.valueOf(r[2])});
            }
            model.setRows(rows);
            raw.setText(e.functionCall + "\n→ " + (e.functionResult == null ? "(zu lang für VARCHAR2 – siehe Tabelle)" : e.functionResult)
                    + "\n" + CtxThesDao.containsQuery(o, t, lv, lg, th) + "  ← derselbe Operator in CONTAINS");
            raw.setCaretPosition(0);
        });
    }

    private String query() {
        return CtxThesDao.containsQuery(opName(), term.getText().trim(), (Integer) level.getSelectedItem(), lang(), host.thesaurus());
    }

    /** Bloßer Begriff für den Vergleich – ohne Qualifier in Klammern. */
    private String bare() {
        String t = term.getText().trim().replaceAll("\\s*\\([^()]*\\)$", "");
        return CtxThesDao.queryTerm(t);
    }

    private void countHits() {
        if (!ready() || index.getSelectedItem() == null) return;
        final String idx = index.getSelectedItem().toString(), q = query(), b = bare();
        hits.setForeground(FTheme.TEXT);
        hits.setText("Zähle …");
        ctx().run("COUNT_HITS " + idx, () -> {
            CtxQueryDao d = new CtxQueryDao(ctx().getSession());
            return new long[]{d.countHits(idx, b), d.countHits(idx, q)};
        }, n -> {
            hits.setForeground(FTheme.TEXT);
            hits.setText("<html>" + TermCard.esc(b) + ": <b>" + n[0] + "</b> Treffer &nbsp;·&nbsp; " + TermCard.esc(q) + ": <b>" + n[1]
                    + "</b> Treffer" + (n[1] > n[0] ? " &nbsp;<font color='#4FE0D8'>+" + (n[1] - n[0]) + " durch den Thesaurus</font>" : "") + "</html>");
        }, err -> {
            hits.setForeground(FTheme.ERROR);
            String m = String.valueOf(err.getMessage());
            int nl = m.indexOf('\n');
            hits.setText(nl > 0 ? m.substring(0, nl) : m);
        });
    }

    private void toQueryLab() {
        if (!ready() || index.getSelectedItem() == null) return;
        host.openQuery(index.getSelectedItem().toString(), query());
    }
}
