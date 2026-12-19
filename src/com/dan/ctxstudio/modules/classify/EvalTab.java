package com.dan.ctxstudio.modules.classify;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.EvalReport;
import com.dan.ctxstudio.model.RuleIndex;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Auswertung eines Klassifikators gegen Dokumente mit bekannter Kategorie (Spalte der Basistabelle oder
 * Zuordnungstabelle, optional mit Filter, z. B. dem Holdout eines Trainings): Treffergenauigkeit, Precision,
 * Recall und F1 je Kategorie, Verwechslungsmatrix und Liste der Fehlklassifizierungen.
 */
final class EvalTab extends ClassifyTab {

    private final FComboBox<CtxClassifyDao.Source> source = new FComboBox<>();
    private final FRadioButton byColumn = new FRadioButton("Spalte");
    private final FRadioButton byTable = new FRadioButton("Tabelle");
    private final FComboBox<String> actualCol = new FComboBox<>();
    private final FComboBox<String> mapTable = new FComboBox<>();
    private final FComboBox<String> mapDoc = new FComboBox<>();
    private final FComboBox<String> mapCat = new FComboBox<>();
    private final FTextField filter = new FTextField("", 20);
    private final FButton runBtn = new FButton("Auswerten", FGlyph.PLAY, FButtonVariant.PRIMARY);

    private final KpiStrip kpi = new KpiStrip("Treffergenauigkeit", "Abdeckung", "Dokumente", "Falsch");
    private final JTabbedPane results = FTabbedPaneUI.create();
    private final JPanel mapRow = new JPanel(new GridLayout(1, 2, 8, 0));

    private final FRowTableModel catModel = new FRowTableModel("Kategorie", "Soll", "Richtig", "Falsch erkannt", "Verpasst", "Precision", "Recall", "F1")
            .types(String.class, Integer.class, Integer.class, Integer.class, Integer.class, String.class, String.class, String.class);
    private final FTable catTable = new FTable(catModel);
    private final ConfusionMatrix matrix = new ConfusionMatrix();
    private final FRowTableModel wrongModel = new FRowTableModel("Dokument", "Soll", "Erkannt", "Scores", "Text")
            .types(String.class, String.class, String.class, String.class, String.class);
    private final FTable wrongTable = new FTable(wrongModel);
    private final FCheckBox showAll = new FCheckBox("alle Dokumente");
    private final FButton matchesBtn = new FButton("MATCHES", FGlyph.QUERY, FButtonVariant.GHOST);
    private final FButton docBtn = new FButton("Öffnen", FGlyph.DOCUMENT, FButtonVariant.GHOST);
    private final JLabel listInfo = FLabel.dim(" ");
    private final JLabel status = FLabel.dim(" ");

    private List<String> tables = new ArrayList<>();
    private EvalReport report;
    private CtxClassifyDao.Source reportSource;
    private final List<EvalReport.DocResult> shown = new ArrayList<>();
    private Long cellActual, cellPredicted;
    private boolean cellAny = true;
    private boolean adjusting;
    private boolean runWhenReady;
    private int formSeq;

    EvalTab(Host host) {
        super(host);
        ButtonGroup bg = new ButtonGroup();
        bg.add(byColumn);
        bg.add(byTable);
        byColumn.setOpaque(false);
        byTable.setOpaque(false);
        byColumn.setSelected(true);
        byColumn.setToolTipText("Die Soll-Kategorie steht als Zahl in einer Spalte der Basistabelle");
        byTable.setToolTipText("Die Soll-Kategorien stehen in einer eigenen Tabelle (Dokument, Kategorie) – wie beim Training");
        byColumn.addActionListener(e -> updateMode());
        byTable.addActionListener(e -> updateMode());
        source.addActionListener(e -> { if (!adjusting) sourcePicked(null, null); });
        mapTable.addActionListener(e -> { if (!adjusting) mapTablePicked(null, null, null); });
        filter.setPlaceholder("Filter, z. B. d.TEIL = 'TEST'");
        filter.setToolTipText("WHERE-Bedingung auf die Basistabelle (Alias d)");
        filter.addActionListener(e -> evaluate());
        runBtn.addActionListener(e -> evaluate());
        for (JComponent c : new JComponent[]{actualCol, mapDoc, mapCat}) c.setToolTipText(null);

        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        JPanel top = new JPanel(new GridLayout(1, 2, 8, 0));
        top.setOpaque(false);
        top.add(source);
        top.add(filter);
        JPanel topRow = new JPanel(new BorderLayout(8, 0));
        topRow.setOpaque(false);
        topRow.add(top, BorderLayout.CENTER);
        topRow.add(runBtn, BorderLayout.EAST);
        JPanel r1 = labeled("Quelle", topRow);
        JPanel soll = new JPanel(new GridLayout(1, 2, 8, 0));
        soll.setOpaque(false);
        soll.add(pair(byColumn, actualCol));
        soll.add(pair(byTable, mapTable));
        JPanel r2 = labeled("Soll", soll);
        mapRow.setOpaque(false);
        mapRow.add(pair(FLabel.dim("Dokument"), mapDoc));
        mapRow.add(pair(FLabel.dim("Kategorie"), mapCat));
        JPanel r3 = labeled("", mapRow);
        for (JComponent c : new JComponent[]{r1, r2, r3}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
            form.add(c);
            form.add(Box.createVerticalStrut(6));
        }
        JPanel north = new JPanel(new BorderLayout(0, 4));
        north.setOpaque(false);
        north.add(form, BorderLayout.CENTER);
        kpi.accent(3, FTheme.MAGENTA);
        north.add(kpi, BorderLayout.SOUTH);
        add(north, BorderLayout.NORTH);

        catTable.getColumnModel().getColumn(0).setPreferredWidth(160);
        for (int i = 1; i < 8; i++) catTable.getColumnModel().getColumn(i).setPreferredWidth(i < 5 ? 56 : 66);
        matrix.setListener((a, p, any) -> {
            cellActual = a;
            cellPredicted = p;
            cellAny = any;
            fillList();
            if (!any) results.setSelectedIndex(2);
        });
        JPanel matrixCard = new JPanel(new BorderLayout());
        matrixCard.setOpaque(false);
        matrixCard.setBorder(new EmptyBorder(8, 4, 4, 4));
        matrixCard.add(matrix, BorderLayout.CENTER);

        wrongTable.getColumnModel().getColumn(0).setPreferredWidth(70);
        wrongTable.getColumnModel().getColumn(1).setPreferredWidth(130);
        wrongTable.getColumnModel().getColumn(2).setPreferredWidth(130);
        wrongTable.getColumnModel().getColumn(3).setPreferredWidth(160);
        wrongTable.getColumnModel().getColumn(4).setPreferredWidth(360);
        wrongTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) openSelected();
            }
        });
        wrongTable.getSelectionModel().addListSelectionListener(e -> updateButtons());
        showAll.setOpaque(false);
        showAll.setToolTipText("Auch richtig erkannte Dokumente auflisten");
        showAll.addActionListener(e -> fillList());
        matchesBtn.setToolTipText("Das markierte Dokument in der MATCHES-Werkbank prüfen");
        docBtn.setToolTipText("Das markierte Dokument im Modul Dokumente öffnen (auch per Doppelklick)");
        matchesBtn.addActionListener(e -> {
            EvalReport.DocResult d = selectedDoc();
            if (d != null && reportSource != null) host.showMatches(reportSource, d.key);
        });
        docBtn.addActionListener(e -> openSelected());
        JPanel listCard = new JPanel(new BorderLayout(0, 4));
        listCard.setOpaque(false);
        listCard.setBorder(new EmptyBorder(6, 0, 0, 0));
        FToolbar tb = new FToolbar();
        tb.add(showAll);
        tb.add(matchesBtn);
        tb.add(docBtn);
        JPanel lh = new JPanel(new BorderLayout());
        lh.setOpaque(false);
        lh.add(tb, BorderLayout.WEST);
        listCard.add(lh, BorderLayout.NORTH);
        listCard.add(listInfo, BorderLayout.SOUTH);
        listCard.add(wrongTable.wrap(), BorderLayout.CENTER);

        status.setBorder(new EmptyBorder(2, 2, 0, 0));
        JPanel catCard = new JPanel(new BorderLayout(0, 4));
        catCard.setOpaque(false);
        catCard.setBorder(new EmptyBorder(6, 0, 0, 0));
        catCard.add(catTable.wrap(), BorderLayout.CENTER);
        catCard.add(status, BorderLayout.SOUTH);
        results.addTab("Kategorien", catCard);
        results.addTab("Verwechslungsmatrix", matrixCard);
        results.addTab("Dokumente", listCard);
        add(results, BorderLayout.CENTER);
        updateMode();
        clear("Noch keine Auswertung.");
    }

    private static JPanel labeled(String label, JComponent c) {
        JPanel p = new JPanel(new BorderLayout(8, 0));
        p.setOpaque(false);
        p.add(width(FLabel.dim(label), 52), BorderLayout.WEST);
        p.add(c, BorderLayout.CENTER);
        return p;
    }

    private static JPanel pair(JComponent a, JComponent b) {
        JPanel p = new JPanel(new BorderLayout(6, 0));
        p.setOpaque(false);
        p.add(a, BorderLayout.WEST);
        p.add(b, BorderLayout.CENTER);
        return p;
    }

    // -------------------------------------------------------------- Formular

    @Override
    void sourcesChanged() {
        StudioContext.get().run("Tabellen laden", () -> host.dao().tables(), l -> {
            tables = l;
            adjusting = true;
            Object keep = mapTable.getSelectedItem();
            mapTable.removeAllItems();
            for (String t : l) mapTable.addItem(t);
            if (keep != null) mapTable.setSelectedItem(keep);
            adjusting = false;
            applySettings();
        });
    }

    @Override
    void classifierChanged() {
        clear(host.current() == null ? "Kein Klassifikator gewählt." : "Noch keine Auswertung für " + host.current().index + ".");
        applySettings();
    }

    /** Auswertung beim nächsten vollständig geladenen Formular starten. */
    void runWhenReady() {
        runWhenReady = true;
    }

    private void applySettings() {
        RuleIndex ri = host.current();
        if (ri == null) return;
        ClassifySettings.Eval e = host.settings().eval(ri.index);
        int seq = ++formSeq;
        if (e == null) {
            CtxClassifyDao.Source d = host.defaultSource();
            adjusting = true;
            fillSources(source, host.sources(), d == null ? null : d.index);
            adjusting = false;
            byColumn.setSelected(true);
            updateMode();
            filter.setText("");
            sourcePicked(null, () -> { if (seq == formSeq) maybeRun(); });
            return;
        }
        adjusting = true;
        fillSources(source, host.sources(), e.source);
        adjusting = false;
        (e.fromColumn ? byColumn : byTable).setSelected(true);
        updateMode();
        filter.setText(e.filter == null ? "" : e.filter);
        sourcePicked(e.actualColumn, () -> {
            if (seq != formSeq) return;
            if (!e.fromColumn) {
                adjusting = true;
                mapTable.setSelectedItem(e.mapTable);
                adjusting = false;
                mapTablePicked(e.mapDoc, e.mapCat, () -> { if (seq == formSeq) maybeRun(); });
            } else {
                maybeRun();
            }
        });
    }

    private void maybeRun() {
        if (runWhenReady) {
            runWhenReady = false;
            evaluate();
        }
        host.scriptChanged(this);
    }

    private void sourcePicked(String wantColumn, Runnable then) {
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        actualCol.removeAllItems();
        if (s == null) {
            if (then != null) then.run();
            return;
        }
        StudioContext.get().run("Spalten von " + s.table, () -> host.dao().columns(s.table), cs -> {
            String guess = null;
            for (String[] c : cs) {
                if (!"NUMBER".equals(c[1]) || c[0].equals(s.key)) continue;
                actualCol.addItem(c[0]);
                String n = c[0];
                if (guess == null && (n.contains("KAT") || n.contains("CAT") || n.contains("SOLL") || n.contains("KLASSE") || n.contains("LABEL"))) guess = n;
            }
            if (wantColumn != null && !wantColumn.isEmpty()) actualCol.setSelectedItem(wantColumn);
            else if (guess != null) actualCol.setSelectedItem(guess);
            if (then != null) then.run();
            host.scriptChanged(this);
        });
    }

    private void mapTablePicked(String wantDoc, String wantCat, Runnable then) {
        String t = (String) mapTable.getSelectedItem();
        mapDoc.removeAllItems();
        mapCat.removeAllItems();
        if (t == null) {
            if (then != null) then.run();
            return;
        }
        StudioContext.get().run("Spalten von " + t, () -> host.dao().columns(t), cs -> {
            String gDoc = null, gCat = null;
            for (String[] c : cs) {
                if (!"NUMBER".equals(c[1]) && (c[1] == null || !c[1].contains("CHAR"))) continue;
                mapDoc.addItem(c[0]);
                mapCat.addItem(c[0]);
                String n = c[0];
                if (gDoc == null && (n.contains("DOC") || n.contains("DOK") || n.contains("MELDUNG") || n.contains("TEXT"))) gDoc = n;
                if (gCat == null && (n.contains("CAT") || n.contains("KAT") || n.contains("KLASSE"))) gCat = n;
            }
            if (mapCat.getItemCount() > 1) mapCat.setSelectedIndex(1);
            if (gDoc != null) mapDoc.setSelectedItem(gDoc);
            if (gCat != null) mapCat.setSelectedItem(gCat);
            if (wantDoc != null && !wantDoc.isEmpty()) mapDoc.setSelectedItem(wantDoc);
            if (wantCat != null && !wantCat.isEmpty()) mapCat.setSelectedItem(wantCat);
            if (then != null) then.run();
            host.scriptChanged(this);
        });
    }

    private void updateMode() {
        boolean col = byColumn.isSelected();
        actualCol.setEnabled(col);
        mapTable.setEnabled(!col);
        mapDoc.setEnabled(!col);
        mapCat.setEnabled(!col);
        if (mapRow.getParent() != null) mapRow.getParent().setVisible(!col);
        revalidate();
        if (!col && mapDoc.getItemCount() == 0 && mapTable.getSelectedItem() != null && !adjusting) mapTablePicked(null, null, null);
        host.scriptChanged(this);
    }

    private CtxClassifyDao.EvalSpec spec() {
        CtxClassifyDao.EvalSpec s = new CtxClassifyDao.EvalSpec();
        s.source = (CtxClassifyDao.Source) source.getSelectedItem();
        s.fromColumn = byColumn.isSelected();
        s.actualColumn = (String) actualCol.getSelectedItem();
        s.mapTable = (String) mapTable.getSelectedItem();
        s.mapDoc = (String) mapDoc.getSelectedItem();
        s.mapCat = (String) mapCat.getSelectedItem();
        s.filter = filter.getText().trim();
        return s;
    }

    private String problem(CtxClassifyDao.EvalSpec s) {
        RuleIndex ri = host.current();
        if (ri == null) return "Kein Klassifikator gewählt.";
        if (s.source == null) return "Keine Dokumentquelle gewählt.";
        if (s.source.key == null) return "Der Index " + s.source.index + " hat keine Schlüsselspalte (KEY oder Primärschlüssel).";
        if (s.fromColumn && s.actualColumn == null) return "Keine Spalte mit der Soll-Kategorie gewählt.";
        if (!s.fromColumn && (s.mapTable == null || s.mapDoc == null || s.mapCat == null)) return "Zuordnungstabelle und ihre Spalten wählen.";
        if (!s.fromColumn && s.mapDoc.equals(s.mapCat)) return "Dokument- und Kategoriespalte der Zuordnungstabelle müssen verschieden sein.";
        return null;
    }

    private void evaluate() {
        RuleIndex ri = host.current();
        CtxClassifyDao.EvalSpec s = spec();
        String p = problem(s);
        if (p != null) {
            FDialogs.info(this, "Auswerten", p);
            return;
        }
        ClassifySettings.Eval e = new ClassifySettings.Eval();
        e.source = s.source.index;
        e.fromColumn = s.fromColumn;
        e.actualColumn = s.actualColumn;
        e.mapTable = s.mapTable;
        e.mapDoc = s.mapDoc;
        e.mapCat = s.mapCat;
        e.filter = s.filter;
        host.settings().setEval(ri.index, e);
        status.setText("Werte aus …");
        StudioContext.get().run("Auswertung von " + ri.index, () -> host.dao().evaluate(ri, s), r -> {
            if (ri != host.current()) return;
            report = r;
            reportSource = s.source;
            show(r);
        }, err -> {
            status.setText("<html><font color='#E04058'>Auswertung fehlgeschlagen:</font> " + esc(err.getMessage()) + "</html>");
            FDialogs.error(this, "Auswertung", err);
        });
    }

    // -------------------------------------------------------------- Ergebnis

    private void clear(String msg) {
        report = null;
        reportSource = null;
        catModel.clear();
        wrongModel.clear();
        shown.clear();
        matrix.setReport(null, this::catLabel);
        kpi.clear();
        status.setText(msg);
        listInfo.setText(" ");
        updateButtons();
    }

    private void show(EvalReport r) {
        kpi.set(0, pct(r.accuracy()), r.correct + " von " + r.docs.size() + " richtig");
        kpi.set(1, pct(r.coverage()), (r.docs.size() - r.covered) + " ohne Kategorie");
        kpi.set(2, String.valueOf(r.docs.size()), r.categories.size() + " Kategorien");
        kpi.set(3, String.valueOf(r.docs.size() - r.correct), "falsch oder ohne");
        List<Object[]> rows = new ArrayList<>();
        for (Long c : r.categories) {
            int[] v = r.perCategory.get(c);
            int soll = v[0] + v[2];
            rows.add(new Object[]{catLabel(c), soll, v[0], v[1], v[2], pct(EvalReport.precision(v)), pct(EvalReport.recall(v)), pct(EvalReport.f1(v))});
        }
        catModel.setRows(rows);
        matrix.setReport(r, this::catLabel);
        cellActual = cellPredicted = null;
        cellAny = true;
        fillList();
        RuleIndex ri = host.current();
        status.setText("<html>" + r.docs.size() + " Dokumente in " + r.millis + " ms ausgewertet · beste Kategorie je Dokument: "
                + (ri != null && ri.isSvm() ? "höchster MATCH_SCORE" : ri != null && ri.confColumn != null ? "höchste Summe der Konfidenzen"
                : "meiste greifende Regeln") + "</html>");
        host.scriptChanged(this);
    }

    private void fillList() {
        shown.clear();
        List<Object[]> rows = new ArrayList<>();
        if (report != null) {
            for (EvalReport.DocResult d : report.docs) {
                if (!cellAny) {
                    if (!d.actual.contains(cellActual) || !Objects.equals(d.best, cellPredicted)) continue;
                } else if (!showAll.isSelected() && d.correct()) {
                    continue;
                }
                shown.add(d);
                StringBuilder act = new StringBuilder();
                for (Long a : d.actual) { if (act.length() > 0) act.append(", "); act.append(catLabel(a)); }
                StringBuilder sc = new StringBuilder();
                d.scores.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).limit(3).forEach(e -> {
                    if (sc.length() > 0) sc.append("  ");
                    sc.append(e.getKey()).append(':').append(fmt(e.getValue()));
                });
                String txt = d.preview == null ? "" : d.preview.replaceAll("\\s+", " ");
                rows.add(new Object[]{d.key, act.toString(), d.best == null ? "– keine –" : catLabel(d.best), sc.toString(), txt});
            }
        }
        wrongModel.setRows(rows);
        if (report == null) listInfo.setText(" ");
        else if (!cellAny) listInfo.setText("Soll " + catLabel(cellActual) + " → " + (cellPredicted == null ? "keine" : catLabel(cellPredicted))
                + ": " + rows.size() + " Dokumente (Zelle noch einmal klicken hebt die Auswahl auf)");
        else listInfo.setText(showAll.isSelected() ? rows.size() + " Dokumente" : rows.size() + " Fehlklassifizierungen – Doppelklick öffnet das Dokument");
        updateButtons();
    }

    private EvalReport.DocResult selectedDoc() {
        int m = wrongTable.getSelectedModelRow();
        return m < 0 || m >= shown.size() ? null : shown.get(m);
    }

    private void openSelected() {
        EvalReport.DocResult d = selectedDoc();
        if (d != null && reportSource != null) host.openDoc(reportSource, d.key, null);
    }

    private void updateButtons() {
        boolean sel = selectedDoc() != null;
        matchesBtn.setEnabled(sel);
        docBtn.setEnabled(sel);
    }

    private static String pct(double v) {
        return Double.isNaN(v) ? "–" : String.format(Locale.GERMANY, "%.1f %%", v * 100);
    }

    private static String fmt(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.GERMANY, "%.1f", v);
    }

    @Override
    String script() {
        RuleIndex ri = host.current();
        if (ri == null) return "-- Kein Klassifikator gewählt.";
        CtxClassifyDao.EvalSpec s = spec();
        if (problem(s) != null) return "-- Auswertung: Quelle und Soll-Kategorie wählen.";
        return "-- Soll-Kategorien\n" + CtxClassifyDao.actualSql(s) + ";\n\n-- Vorhersage: greifende Regeln je Dokument (Join mit MATCHES)\n"
                + CtxClassifyDao.predictionSql(ri, s) + ";\n\n-- Je Dokument zählt die Kategorie mit "
                + (ri.isSvm() ? "dem höchsten MATCH_SCORE" : ri.confColumn != null ? "der höchsten Summe der Konfidenzen" : "den meisten Regeln") + ".\n";
    }

    @Override
    String hint() {
        return report == null ? "Auswertung per MATCHES-Join" : report.docs.size() + " Dokumente, " + report.millis + " ms";
    }
}
