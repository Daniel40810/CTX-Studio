package com.dan.ctxstudio.modules.classify;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.dal.Jdbc;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.RuleIndex;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Highlighter;

/**
 * MATCHES-Werkbank: eigener Text oder ein Dokument einer Dokumentquelle gegen den Klassifikator. Zeigt die
 * greifenden Regeln (bzw. SVM-Scores je Kategorie) und – für eine markierte Regel – per CTX_DOC.POLICY_MARKUP,
 * welche Wörter sie treffen.
 */
final class MatchesTab extends ClassifyTab {

    /** Dokument in der Auswahl. */
    private static final class DocItem {
        final String key, preview;

        DocItem(String key, String preview) {
            this.key = key;
            this.preview = preview;
        }

        @Override public String toString() {
            String p = preview == null ? "" : preview.replaceAll("\\s+", " ");
            return key + "  ·  " + (p.length() > 70 ? p.substring(0, 70) + " …" : p);
        }
    }

    private final FComboBox<CtxClassifyDao.Source> source = new FComboBox<>();
    private final FComboBox<DocItem> docs = new FComboBox<>();
    private final FButton loadBtn = new FButton("Laden", FGlyph.DOCUMENT, FButtonVariant.GHOST);
    private final FButton openBtn = new FButton("Öffnen", FGlyph.DOCUMENT, FButtonVariant.GHOST);
    private final FButton runBtn = new FButton("Prüfen", FGlyph.PLAY, FButtonVariant.PRIMARY);
    private final JTextArea text = new JTextArea(6, 40);
    private final FRowTableModel model = new FRowTableModel("Kategorie", "Regel", "Konfidenz").types(String.class, String.class, Double.class);
    private final FTable table = new FTable(model);
    private final FScoreBarRenderer bar = new FScoreBarRenderer(100);
    private final JLabel summary = FLabel.text(" ");
    private final JTextArea markup = new JTextArea();
    private final JLabel markupInfo = FLabel.dim(" ");
    private final Highlighter.HighlightPainter hit = new DefaultHighlighter.DefaultHighlightPainter(FTheme.alpha(FTheme.MAGENTA, 170));
    private List<Object[]> results = new ArrayList<>();
    private String loadedKey;
    private String checkedText;
    private boolean adjusting;
    private int markupSeq;

    MatchesTab(Host host) {
        super(host);
        source.setToolTipText("CONTEXT-Index, aus dessen Tabelle Dokumente geladen werden; seine Policy dient dem Markup");
        source.addActionListener(e -> { if (!adjusting) loadDocList(); });
        loadBtn.setToolTipText("Text des gewählten Dokuments in das Textfeld laden");
        loadBtn.addActionListener(e -> loadDoc(null, false));
        openBtn.setToolTipText("Gewähltes Dokument im Modul Dokumente öffnen");
        openBtn.addActionListener(e -> {
            DocItem d = (DocItem) docs.getSelectedItem();
            CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
            if (d != null && s != null) host.openDoc(s, d.key, selectedRule());
        });
        runBtn.setToolTipText("Text gegen alle Regeln des Klassifikators prüfen (MATCHES)");
        runBtn.addActionListener(e -> check());

        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        JPanel r1 = new JPanel(new BorderLayout(8, 0));
        r1.setOpaque(false);
        r1.add(width(FLabel.dim("Quelle"), 66), BorderLayout.WEST);
        r1.add(width(source, 200), BorderLayout.CENTER);
        JPanel r2 = new JPanel(new BorderLayout(8, 0));
        r2.setOpaque(false);
        r2.add(width(FLabel.dim("Dokument"), 66), BorderLayout.WEST);
        r2.add(docs, BorderLayout.CENTER);
        JPanel r2b = new JPanel(new GridLayout(1, 2, 6, 0));
        r2b.setOpaque(false);
        r2b.add(loadBtn);
        r2b.add(openBtn);
        r2.add(r2b, BorderLayout.EAST);
        for (JComponent c : new JComponent[]{r1, r2}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
            form.add(c);
            form.add(Box.createVerticalStrut(6));
        }
        add(form, BorderLayout.NORTH);

        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setFont(FTheme.FONT);
        text.setForeground(FTheme.TEXT);
        text.setBackground(FTheme.PANEL);
        text.setCaretColor(FTheme.TEAL_LIGHT);
        text.setBorder(new EmptyBorder(6, 8, 6, 8));
        JPanel textCard = new JPanel(new BorderLayout(0, 6));
        textCard.setOpaque(false);
        textCard.add(new FScrollPane(text), BorderLayout.CENTER);
        JPanel runRow = new JPanel(new BorderLayout(8, 0));
        runRow.setOpaque(false);
        runRow.add(summary, BorderLayout.CENTER);
        runRow.add(runBtn, BorderLayout.EAST);
        textCard.add(runRow, BorderLayout.SOUTH);

        table.getColumnModel().getColumn(0).setPreferredWidth(150);
        table.getColumnModel().getColumn(1).setPreferredWidth(320);
        table.getColumnModel().getColumn(2).setPreferredWidth(140);
        table.getColumnModel().getColumn(2).setCellRenderer(bar);
        table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showMarkup(); });

        markup.setEditable(false);
        markup.setLineWrap(true);
        markup.setWrapStyleWord(true);
        markup.setFont(FTheme.FONT);
        markup.setForeground(FTheme.TEXT);
        markup.setBackground(FTheme.PANEL);
        markup.setBorder(new EmptyBorder(6, 8, 6, 8));
        JPanel markupCard = new JPanel(new BorderLayout(0, 4));
        markupCard.setOpaque(false);
        markupCard.add(markupInfo, BorderLayout.NORTH);
        markupCard.add(new FScrollPane(markup), BorderLayout.CENTER);

        FSplitPane lower = new FSplitPane(JSplitPane.VERTICAL_SPLIT, table.wrap(), markupCard);
        lower.setResizeWeight(0.6);
        lower.setInitialRatio(0.6);
        FSplitPane split = new FSplitPane(JSplitPane.VERTICAL_SPLIT, textCard, lower);
        split.setResizeWeight(0.3);
        split.setInitialRatio(0.32);
        add(split, BorderLayout.CENTER);
        reset();
    }

    private void reset() {
        results = new ArrayList<>();
        model.clear();
        checkedText = null;
        summary.setText("Text eingeben oder ein Dokument laden, dann „Prüfen“.");
        markup.setText("");
        markupInfo.setText("Eine Regel markieren, um zu sehen, welche Wörter sie trifft.");
    }

    @Override
    void sourcesChanged() {
        adjusting = true;
        CtxClassifyDao.Source d = host.defaultSource();
        fillSources(source, host.sources(), d == null ? null : d.index);
        adjusting = false;
        loadDocList();
    }

    @Override
    void classifierChanged() {
        RuleIndex ri = host.current();
        model.setColumns("Kategorie", ri != null && ri.isSvm() ? "Art" : "Regel", ri != null && ri.isSvm() ? "MATCH_SCORE" : "Konfidenz");
        model.types(String.class, String.class, Double.class);
        table.getColumnModel().getColumn(0).setPreferredWidth(150);
        table.getColumnModel().getColumn(1).setPreferredWidth(ri != null && ri.isSvm() ? 120 : 320);
        table.getColumnModel().getColumn(2).setPreferredWidth(140);
        table.getColumnModel().getColumn(2).setCellRenderer(bar);
        reset();
        runBtn.setEnabled(ri != null);
        if (ri != null && !text.getText().trim().isEmpty()) check();
        host.scriptChanged(this);
    }

    private void loadDocList() {
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        docs.removeAllItems();
        boolean ok = s != null && s.key != null && s.directText();
        loadBtn.setEnabled(ok);
        openBtn.setEnabled(s != null && s.key != null);
        if (!ok) {
            if (s != null) docs.setToolTipText("Text dieses Index steht nicht direkt in der Spalte (" + s.datastore + ") – bitte Text selbst eingeben.");
            return;
        }
        docs.setToolTipText(null);
        StudioContext.get().run("Dokumente von " + s.table, () -> host.dao().sampleDocs(s, null, 500), l -> {
            if (source.getSelectedItem() != s) return;
            adjusting = true;
            docs.removeAllItems();
            for (String[] d : l) docs.addItem(new DocItem(d[0], d[1]));
            if (loadedKey != null) {
                for (int i = 0; i < docs.getItemCount(); i++) if (docs.getItemAt(i).key.equals(loadedKey)) docs.setSelectedIndex(i);
            }
            adjusting = false;
        });
    }

    /** Von außen: Dokument einer Quelle laden und gleich prüfen. */
    void showDocument(CtxClassifyDao.Source s, String key) {
        adjusting = true;
        source.setSelectedItem(s);
        adjusting = false;
        loadedKey = key;
        loadDocList();
        loadDoc(key, true);
    }

    private void loadDoc(String key, boolean run) {
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        String k = key;
        if (k == null) {
            DocItem d = (DocItem) docs.getSelectedItem();
            if (d == null) return;
            k = d.key;
        }
        if (s == null) return;
        final String fk = k;
        StudioContext.get().run("Dokument " + k + " laden", () -> host.dao().docText(s, fk), t -> {
            loadedKey = fk;
            text.setText(t == null ? "" : t);
            text.setCaretPosition(0);
            reset();
            if (run || host.current() != null) check();
        });
    }

    private void check() {
        RuleIndex ri = host.current();
        String t = text.getText();
        if (ri == null || t.trim().isEmpty()) return;
        StudioContext.get().run("MATCHES gegen " + ri.index, () -> host.dao().matches(ri, t), l -> {
            if (ri != host.current()) return;
            results = l;
            checkedText = t;
            List<Object[]> rows = new ArrayList<>();
            Map<Long, Double> sum = new TreeMap<>();
            for (Object[] r : l) {
                Long cat = (Long) r[0];
                Double sc = (Double) r[2];
                rows.add(new Object[]{catLabel(cat), ri.isSvm() ? "SVM-Score" : r[1], sc});
                double v = sc == null ? 1 : sc;
                if (ri.isSvm()) sum.merge(cat, v, Math::max); else sum.merge(cat, v, Double::sum);
            }
            double max = 100;
            for (Object[] r : l) if (r[2] != null) max = Math.max(max, (Double) r[2]);
            bar.setMax(max);
            model.setRows(rows);
            if (l.isEmpty()) {
                summary.setText("<html><font color='#F0A030'>Keine Regel greift</font> – der Text bliebe ohne Kategorie.</html>");
            } else {
                Long best = null;
                double top = Double.NEGATIVE_INFINITY;
                for (Map.Entry<Long, Double> e : sum.entrySet()) if (e.getValue() > top) { top = e.getValue(); best = e.getKey(); }
                String how = ri.isSvm() ? "höchster Score " + fmt(top) : (ri.confColumn == null ? top + " Regeln" : "Summe der Konfidenzen " + fmt(top));
                summary.setText("<html>Beste Kategorie: <b><font color='#4FE0D8'>" + esc(catLabel(best)) + "</font></b> (" + how + ") · "
                        + (ri.isSvm() ? sum.size() + " Kategorien bewertet" : n(l.size(), "Regel", "Regeln") + " in " + n(sum.size(), "Kategorie", "Kategorien")) + "</html>");
            }
            if (!l.isEmpty()) table.getSelectionModel().setSelectionInterval(0, 0);
            else showMarkup();
            host.scriptChanged(this);
        });
    }

    private static String n(int k, String one, String many) {
        return k + " " + (k == 1 ? one : many);
    }

    private static String fmt(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.GERMANY, "%.1f", v);
    }

    private String selectedRule() {
        int m = table.getSelectedModelRow();
        RuleIndex ri = host.current();
        if (m < 0 || m >= results.size() || ri == null || ri.isSvm()) return null;
        return (String) results.get(m)[1];
    }

    private void showMarkup() {
        RuleIndex ri = host.current();
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        String rule = selectedRule();
        markup.getHighlighter().removeAllHighlights();
        host.scriptChanged(this);
        if (ri != null && ri.isSvm()) {
            markup.setText(checkedText == null ? "" : checkedText);
            markupInfo.setText("SVM: die Entscheidung beruht auf gewichteten Merkmalen – es gibt keine lesbare Regel zum Markieren.");
            return;
        }
        if (rule == null || checkedText == null) {
            markup.setText(checkedText == null ? "" : checkedText);
            markupInfo.setText("Eine Regel markieren, um zu sehen, welche Wörter sie trifft.");
            return;
        }
        if (s == null) {
            markupInfo.setText("Für das Markup wird ein CONTEXT-Index als Policy gebraucht.");
            return;
        }
        int seq = ++markupSeq;
        String t = checkedText;
        StudioContext.get().run("POLICY_MARKUP", () -> host.dao().markup(s.index, t, rule), out -> {
            if (seq != markupSeq) return;
            StringBuilder plain = new StringBuilder();
            List<int[]> ranges = new ArrayList<>();
            int start = -1;
            for (char ch : (out == null ? "" : out).toCharArray()) {
                if (ch == '\u0001') start = plain.length();
                else if (ch == '\u0002') { if (start >= 0) ranges.add(new int[]{start, plain.length()}); start = -1; }
                else plain.append(ch);
            }
            markup.setText(plain.toString());
            for (int[] r : ranges) {
                try {
                    markup.getHighlighter().addHighlight(r[0], r[1], hit);
                } catch (BadLocationException ignored) {
                    // außerhalb – überspringen
                }
            }
            markup.setCaretPosition(0);
            markupInfo.setText("<html>Regel <font color='#FF6FAE'>" + esc(rule) + "</font> trifft " + ranges.size() + " Stelle"
                    + (ranges.size() == 1 ? "" : "n") + " (Lexer von " + s.index + ")</html>");
        }, e -> markupInfo.setText("<html><font color='#E04058'>Markup nicht möglich:</font> " + esc(e.getMessage()) + "</html>"));
    }

    @Override
    String script() {
        RuleIndex ri = host.current();
        if (ri == null) return "-- Kein Klassifikator gewählt.";
        StringBuilder sb = new StringBuilder("-- Welche Regeln treffen den Text?\n");
        sb.append(CtxClassifyDao.matchesScript(ri)).append('\n');
        String rule = selectedRule();
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        if (rule != null && s != null) {
            sb.append("\n-- Wo trifft die markierte Regel?\n-- (Lexer des Index ").append(s.index).append(")\nDECLARE\n  r CLOB;\nBEGIN\n")
                    .append("  ctx_doc.policy_markup(\n")
                    .append("    policy_name => ").append(Jdbc.lit(s.index)).append(",\n")
                    .append("    document    => :text,\n")
                    .append("    text_query  => ").append(Jdbc.lit(rule)).append(",\n")
                    .append("    restab      => r,\n")
                    .append("    plaintext   => TRUE,\n")
                    .append("    starttag    => '[',\n")
                    .append("    endtag      => ']');\n")
                    .append("  dbms_output.put_line(r);\nEND;\n/\n");
        }
        return sb.toString();
    }

    @Override
    String hint() {
        return results.isEmpty() ? "MATCHES und POLICY_MARKUP" : results.size() + " Treffer";
    }
}
