package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.app.DocumentOpener;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.EvalResult;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.EvalRow;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.EvalSpec;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.Part;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.EvalReport;
import com.dan.ctxstudio.model.SentimentClassifier;
import com.dan.ctxstudio.modules.classify.ConfusionMatrix;
import com.dan.ctxstudio.modules.classify.KpiStrip;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Auswertung gegen die Labels: der gewählte Klassifizierer bewertet die gelabelten Dokumente (Holdout, Trainingsteil
 * oder alle), eingeordnet nach Neutral-Band (Wert > Band positiv, < −Band negativ, sonst neutral). Kennzahlen,
 * Verwechslungsmatrix, Verteilung der Werte und die Dokumente; optional der Standard-Klassifizierer zum Vergleich.
 * Das Band lässt sich ohne neuen Datenbankaufruf verschieben.
 */
final class SentimentEvalTab extends SentimentTab {

    private static final Integer[] BANDS = {0, 5, 10, 15, 20, 30, 40};

    private final LabelSourcePanel src;
    private final FComboBox<Part> part = new FComboBox<>(Part.values());
    private final FCheckBox neutralLabels = new FCheckBox("Neutrale Labels (0) einbeziehen");
    private final FComboBox<Integer> band = new FComboBox<>(BANDS);
    private final FCheckBox baseline = new FCheckBox("Standard zum Vergleich");
    private final FButton runBtn = new FButton("Auswerten", FGlyph.PLAY, FButtonVariant.PRIMARY);
    private final JLabel info = FLabel.dim(" ");
    private final KpiStrip kpi = new KpiStrip("Treffer", "F1 positiv", "F1 negativ", "Vergleich");
    private final ConfusionMatrix matrix = new ConfusionMatrix();
    private final SentimentHistogram histogram = new SentimentHistogram();
    private final FRowTableModel model = new FRowTableModel("Schlüssel", "Vorschau", "Soll", "Wert", "erkannt", "")
            .types(String.class, String.class, String.class, Double.class, String.class, String.class);
    private final FTable table = new FTable(model);

    private EvalResult result;
    private EvalSpec shown;
    private int holdoutOfClassifier;
    private Long filterActual, filterPred;
    private boolean filterOn, running, adjusting;
    private int seq;

    SentimentEvalTab(Host host) {
        super(host);
        src = new LabelSourcePanel(host, false);
        src.setListener(this::settingsChanged);
        part.setToolTipText("Welche gelabelten Dokumente: Holdout (beim Training zurückgehalten), Trainingsteil oder alle");
        part.addActionListener(e -> { if (!adjusting) settingsChanged(); });
        neutralLabels.setOpaque(false);
        neutralLabels.setToolTipText("Dokumente mit Label 0 mit auswerten – richtig ist dann ein Wert innerhalb des Bands");
        neutralLabels.addActionListener(e -> settingsChanged());
        band.setToolTipText("Neutral-Band: Werte bis zu diesem Betrag gelten als neutral – verschieben ohne neuen Datenbankaufruf");
        adjusting = true;
        band.setSelectedItem(host.settings() == null ? 10 : host.settings().band());
        adjusting = false;
        band.addActionListener(e -> { if (!adjusting) bandChanged(); });
        baseline.setOpaque(false);
        baseline.setToolTipText("Dieselben Dokumente zusätzlich mit Oracles Standard-Klassifizierer bewerten (Index mit AUTO_LEXER)");
        runBtn.addActionListener(e -> run());

        JPanel form = new JPanel(new FColumnLayout(4));
        form.setOpaque(false);
        form.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
        form.add(src);
        JPanel r3 = new JPanel(new BorderLayout(8, 0));
        r3.setOpaque(false);
        r3.add(EntityTab.row(FLabel.dim("Teil"), EntityTab.width(part, 190), FLabel.dim("neutral ±"), EntityTab.width(band, 84)), BorderLayout.WEST);
        r3.add(runBtn, BorderLayout.EAST);
        form.add(r3);
        form.add(EntityTab.row(neutralLabels, baseline));
        form.add(info);

        Map<Long, String> names = new HashMap<>();
        names.put(1L, "positiv");
        names.put(2L, "negativ");
        names.put(0L, "neutral");
        matrix.setNameColumns(true);
        matrix.setNone(null, "nicht bewertet (Fehler)");
        matrix.setListener((a, p, any) -> {
            filterOn = !any;
            filterActual = a;
            filterPred = p;
            fillTable();
        });
        matrix.setPreferredSize(new Dimension(250, 190));
        table.getColumnModel().getColumn(3).setCellRenderer(new FSentimentBarRenderer());
        table.getColumnModel().getColumn(5).setCellRenderer(new MarkRenderer());
        int[] w = {70, 200, 64, 140, 64, 26};
        for (int i = 0; i < w.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(w[i]);
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) open();
            }
        });

        JPanel charts = new JPanel(new BorderLayout(8, 0));
        charts.setOpaque(false);
        charts.add(matrix, BorderLayout.WEST);
        charts.add(histogram, BorderLayout.CENTER);
        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        top.add(kpi, BorderLayout.NORTH);
        top.add(charts, BorderLayout.CENTER);
        top.setMinimumSize(new Dimension(100, 200));
        FSplitPane split = new FSplitPane(JSplitPane.VERTICAL_SPLIT, top, table.wrap());
        split.setResizeWeight(0.55);
        split.setInitialRatio(0.55);
        // Ergebnisse brauchen Platz: ist der Reiter niedriger, scrollt er als Ganzes statt die Tabelle zu verstecken
        split.setPreferredSize(new Dimension(100, 470));
        FScrollColumn content = new FScrollColumn(new BorderLayout());
        content.add(form, BorderLayout.NORTH);
        content.add(split, BorderLayout.CENTER);
        add(content.scroller(), BorderLayout.CENTER);
        clear("Klassifizierer links wählen, dann „Auswerten“.");
    }

    // ================================================================== SentimentTab

    @Override String title() { return "Auswertung"; }

    @Override
    void sourcesChanged() {
        src.sourcesChanged(null);
    }

    @Override
    void classifierChanged() {
        SentimentClassifier k = host.classifier();
        SentimentSettings.Trained t = k == null || k.standard() ? null : host.settings().trained(k.name);
        holdoutOfClassifier = t == null ? 0 : t.holdout;
        adjusting = true;
        part.setSelectedItem(holdoutOfClassifier > 0 ? Part.TEST : Part.ALL);
        if (t != null) neutralLabels.setSelected(false);
        adjusting = false;
        baseline.setEnabled(k != null && !k.standard());
        if (!baseline.isEnabled()) baseline.setSelected(false);
        if (t != null) src.select(t.index, t.labels());
        settingsChanged();
    }

    @Override
    String script() {
        EvalSpec sp = spec();
        if (sp.cls == null) return "-- Links einen Sentiment-Klassifizierer wählen.";
        if (sp.source == null || sp.labels == null) return "-- Quelle und Label-Tabelle wählen.";
        return CtxSentimentTrainDao.evalScript(sp);
    }

    @Override
    String scriptHint() {
        return result == null ? "Auswertung" : result.rows.size() + " Dokumente ausgewertet";
    }

    // ================================================================== Ablauf

    private EvalSpec spec() {
        EvalSpec sp = new EvalSpec();
        sp.source = src.source();
        sp.labels = src.labels();
        sp.cls = host.classifier();
        sp.part = (Part) part.getSelectedItem();
        sp.holdout = holdoutOfClassifier;
        if (sp.holdout == 0 && sp.part != Part.ALL) sp.part = Part.ALL;
        sp.neutralLabels = neutralLabels.isSelected();
        sp.baseline = baseline.isSelected();
        return sp;
    }

    private void settingsChanged() {
        seq++;
        SentimentClassifier k = host.classifier();
        boolean hasHoldout = holdoutOfClassifier > 0;
        info.setText(k == null ? " " : "<html>" + EntityTab.esc(k.label()) + (k.standard() ? " · Sprache je Dokument festgelegt"
                : hasHoldout ? " · Holdout beim Training: " + holdoutOfClassifier + " %" : " · ohne Holdout trainiert<br><font color='#F0A030'>„alle gelabelten“ "
                + "enthält die Trainingsdokumente selbst und schmeichelt</font>") + "</html>");
        clear(k == null ? "Klassifizierer links wählen, dann „Auswerten“." : "„Auswerten“ bewertet die gelabelten Dokumente.");
        runBtn.setEnabled(k != null && !running && StudioContext.get().isConnected());
        host.scriptChanged();
    }

    private void clear(String msg) {
        result = null;
        shown = null;
        model.clear();
        kpi.clear();
        matrix.setReport(null, x -> "");
        histogram.clear();
        table.setToolTipText(msg);
    }

    private void run() {
        EvalSpec sp = spec();
        if (sp.cls == null || running) return;
        if (sp.source == null || sp.labels == null) {
            FDialogs.info(this, "Auswerten", "Quelle und Label-Tabelle wählen (anlegen und füllen im Reiter Labels).");
            return;
        }
        if (sp.cls.standard() && !autoLexer(sp.source)) {
            FDialogs.info(this, "Auswerten", sp.source.index + " hat keinen AUTO_LEXER – der Standard-Klassifizierer kann hier nicht bewerten.");
            return;
        }
        running = true;
        runBtn.setEnabled(false);
        int my = ++seq;
        clear("lädt …");
        info.setText("Dokumente laden …");
        StudioContext.get().run("Sentiment-Auswertung " + sp.cls.label(), () -> new CtxSentimentTrainDao(StudioContext.get().getSession())
                .evaluate(sp, m -> SwingUtilities.invokeLater(() -> { if (my == seq) info.setText(m); })), r -> {
            running = false;
            runBtn.setEnabled(true);
            if (my != seq) return;
            result = r;
            shown = sp;
            filterOn = false;
            showResult();
            host.scriptChanged();
        }, err -> {
            running = false;
            runBtn.setEnabled(true);
            if (my != seq) return;
            info.setText("<html><font color='#E04058'>Auswertung gescheitert:</font> " + EntityTab.esc(err.getMessage()) + "</html>");
        });
    }

    private void bandChanged() {
        host.settings().setBand((Integer) band.getSelectedItem());
        if (result != null) showResult();
    }

    private int bandValue() {
        return (Integer) band.getSelectedItem();
    }

    private static Long predict(Double v, int b) {
        if (v == null) return null;
        return v > b ? 1L : v < -b ? 2L : 0L;
    }

    private static EvalReport report(EvalResult r, int b, boolean useBaseline) {
        EvalReport rep = new EvalReport();
        for (EvalRow e : r.rows) {
            EvalReport.DocResult d = new EvalReport.DocResult(e.key);
            d.actual.add((long) e.label);
            Long p = predict(useBaseline ? e.baseline : e.score, b);
            if (p != null) d.scores.put(p, 1.0);
            d.preview = e.preview;
            rep.docs.add(d);
        }
        rep.compute();
        return rep;
    }

    private void showResult() {
        EvalResult r = result;
        int b = bandValue();
        if (r.rows.isEmpty()) {
            clear("Keine gelabelten Dokumente in diesem Teil.");
            info.setText("<html><font color='#F0A030'>Keine gelabelten Dokumente</font> – Teil, Label-Tabelle oder Labels prüfen.</html>");
            return;
        }
        EvalReport rep = report(r, b, false);
        Map<Long, String> names = new HashMap<>();
        names.put(1L, "positiv");
        names.put(2L, "negativ");
        names.put(0L, "neutral");
        matrix.setReport(rep, id -> id == null ? "–" : names.getOrDefault(id, String.valueOf(id)));
        kpi.set(0, pct(rep.accuracy()), rep.correct + " von " + rep.docs.size());
        kpi.accent(0, rep.accuracy() >= 0.8 ? FTheme.OK : rep.accuracy() >= 0.6 ? FTheme.WARN : FTheme.ERROR);
        int[] cp = rep.perCategory.get(1L), cn = rep.perCategory.get(2L);
        kpi.set(1, cp == null ? "–" : f(EvalReport.f1(cp)), cp == null ? "" : "P " + f(EvalReport.precision(cp)) + " · R " + f(EvalReport.recall(cp)));
        kpi.set(2, cn == null ? "–" : f(EvalReport.f1(cn)), cn == null ? "" : "P " + f(EvalReport.precision(cn)) + " · R " + f(EvalReport.recall(cn)));
        if (r.baseline) {
            EvalReport base = report(r, b, true);
            kpi.set(3, pct(base.accuracy()), "Standard · " + base.correct + " von " + base.docs.size());
            kpi.accent(3, base.accuracy() > rep.accuracy() ? FTheme.WARN : FTheme.TEAL);
        } else {
            kpi.set(3, "–", r.baselineNote != null ? r.baselineNote : shown.cls.standard() ? "ist der Standard" : "aus");
            kpi.accent(3, FTheme.TEAL);
        }
        List<double[]> vals = new ArrayList<>();
        int errors = 0;
        for (EvalRow e : r.rows) {
            if (e.score != null) vals.add(new double[]{e.score, e.label});
            else errors++;
        }
        histogram.set(vals, b);
        StringBuilder s = new StringBuilder("<html>").append(r.rows.size()).append(" Dokumente (").append(EntityTab.esc(shown.part.label)).append(") · ")
                .append(EntityTab.esc(shown.cls.label())).append(" · ").append(String.format(Locale.GERMANY, "%.1f s", r.millis / 1000.0));
        if (errors > 0) s.append(" · <font color='#E04058'>").append(errors).append(" nicht bewertet</font>");
        if (r.rows.size() >= shown.max) s.append(" · <font color='#F0A030'>nur die ersten ").append(shown.max).append("</font>");
        s.append("<br><font color='#8595A4'>Klick in die Matrix filtert die Liste · Doppelklick öffnet das Dokument</font>");
        info.setText(s.append("</html>").toString());
        fillTable();
    }

    private void fillTable() {
        if (result == null) return;
        int b = bandValue();
        List<Object[]> rows = new ArrayList<>();
        visible.clear();
        for (EvalRow e : result.rows) {
            Long p = predict(e.score, b);
            if (filterOn && (!Objects.equals((long) e.label, filterActual) || !Objects.equals(p, filterPred))) continue;
            boolean ok = p != null && p == e.label;
            String pv = e.preview == null ? "(Text über Datastore)" : e.preview.replaceAll("\\s+", " ");
            rows.add(new Object[]{e.key, pv, name((long) e.label), e.score, p == null ? "Fehler" : name(p), ok});
            visible.add(e);
        }
        model.setRows(rows);
    }

    private final List<EvalRow> visible = new ArrayList<>();

    private static String name(Long l) {
        return l == null ? "–" : l == 1 ? "positiv" : l == 2 ? "negativ" : l == 0 ? "neutral" : String.valueOf(l);
    }

    private static String pct(double v) {
        return String.format(Locale.GERMANY, "%.0f %%", v * 100);
    }

    private static String f(double v) {
        return Double.isNaN(v) ? "–" : String.format(Locale.GERMANY, "%.2f", v);
    }

    private void open() {
        int m = table.getSelectedModelRow();
        DocumentOpener o = host.opener();
        if (m < 0 || m >= visible.size() || o == null || shown == null) return;
        o.open(shown.source.index, visible.get(m).rowid, "");
    }

    /** Richtig/falsch als gemaltes Häkchen bzw. Kreuz – ✓/✗ fehlen in der Tabellenschrift. */
    private final class MarkRenderer extends FTableStyler.StripeRenderer {
        MarkRenderer() {
            new FTableStyler().super(SwingConstants.CENTER);
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, "", sel, focus, row, col);
            boolean ok = Boolean.TRUE.equals(value);
            l.setIcon(value == null ? null : mark(ok));
            l.setToolTipText(value == null ? null : ok ? "richtig erkannt" : "falsch erkannt");
            return l;
        }
    }

    private static Icon mark(boolean ok) {
        return new Icon() {
            @Override public int getIconWidth() { return 12; }

            @Override public int getIconHeight() { return 12; }

            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.setColor(ok ? FTheme.OK : FTheme.ERROR);
                g2.translate(x, y);
                if (ok) {
                    java.awt.geom.Path2D.Float p = new java.awt.geom.Path2D.Float();
                    p.moveTo(1.5f, 6.5f);
                    p.lineTo(4.8f, 9.8f);
                    p.lineTo(10.5f, 2.5f);
                    g2.draw(p);
                } else {
                    g2.drawLine(2, 2, 10, 10);
                    g2.drawLine(10, 2, 2, 10);
                }
                g2.dispose();
            }
        };
    }
}
