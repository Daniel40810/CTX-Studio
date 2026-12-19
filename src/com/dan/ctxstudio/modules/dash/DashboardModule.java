package com.dan.ctxstudio.modules.dash;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.app.StudioModule;
import com.dan.ctxstudio.dal.CtxDashboardDao;
import com.dan.ctxstudio.dal.CtxDashboardDao.SizeInfo;
import com.dan.ctxstudio.dal.CtxDashboardDao.TrendPoint;
import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.icons.FIcon;
import com.dan.ctxstudio.model.CtxIndexError;
import com.dan.ctxstudio.model.IndexHealth;
import com.dan.ctxstudio.model.IndexHealth.Light;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Dashboard. Reiter „Übersicht“ (Stufe G1): alle Indizes – Kennzahlen, Belegung je Index (INDEX_SIZE, gestapelt
 * nach Teilen), Pflegezustand (Garbage aus $N, Fragmentierung aus $I), Fehler je Tag und eine Tabelle mit Ampel.
 * Die Belegung lädt nach der Übersicht im Hintergrund und füllt die Balken nach und nach. Reiter „Index“
 * (Stufe G2): ein Index im Detail, siehe {@link IndexDetailPanel}. Die Kopfzeile wechselt mit dem Reiter.
 */
public class DashboardModule implements StudioModule {

    private static final String[] PERIODS = {"7 Tage", "30 Tage", "90 Tage"};
    private static final Color[] PART_COLORS = {FTheme.TEAL, FTheme.INFO, FTheme.SYN_NUMBER, new Color(0x6E7F90)};

    private final JPanel view = new JPanel(new BorderLayout());
    private final JTabbedPane tabs = FTabbedPaneUI.create();
    private final IndexDetailPanel detailPanel = new IndexDetailPanel();
    private final CardLayout subCards = new CardLayout();
    private final JPanel subPanel = new JPanel(subCards);
    private final CardLayout toolCards = new CardLayout();
    private final JPanel toolPanel = new JPanel(toolCards);
    private final FStatCard cIdx = new FStatCard(FGlyph.INDEX, "Indizes");
    private final FStatCard cDocs = new FStatCard(FGlyph.DOCUMENT, "Dokumente");
    private final FStatCard cSize = new FStatCard(FGlyph.DATABASE, "Größe");
    private final FStatCard cPend = new FStatCard(FGlyph.SYNC, "Pending");
    private final FStatCard cErr = new FStatCard(FGlyph.WARNING, "Fehler " + CtxDashboardDao.RECENT_DAYS + " Tage");
    private final FStatCard cCare = new FStatCard(FGlyph.OPTIMIZE, "Pflege empfohlen");
    private final FBarChart sizeChart = new FBarChart();
    private final FChartLegend sizeLegend = new FChartLegend();
    private final FBarChart careChart = new FBarChart();
    private final FChartLegend careLegend = new FChartLegend();
    private final FTrendChart trend = new FTrendChart();
    private final FChartLegend trendLegend = new FChartLegend();
    private final JLabel sizeNote = FLabel.dim(" ");
    private final JLabel careNote = FLabel.dim(" ");
    private final JLabel trendNote = FLabel.dim(" ");
    private final JLabel tableNote = FLabel.dim(" ");
    private final FComboBox<String> period = new FComboBox<>(PERIODS);
    private final FButton refreshBtn = new FButton("Aktualisieren", FGlyph.REFRESH, FButtonVariant.GHOST);
    private final FRowTableModel model = new FRowTableModel("", "Index", "Typ", "Dokumente", "Größe", "Tokens",
            "Fragm.", "Garbage", "Pending", "Fehler", "Hinweis")
            .types(Light.class, String.class, String.class, Long.class, Long.class, Long.class,
                    Double.class, Double.class, Long.class, Long.class, String.class);
    private final FTable table = new FTable(model);
    private final javax.swing.Timer sizeTimer = new javax.swing.Timer(120, e -> sizesChanged());

    private List<IndexHealth> data = new ArrayList<>();
    private final List<IndexHealth> rows = new ArrayList<>();       // in Modellreihenfolge der Tabelle
    private List<IndexHealth> sizeOrder = new ArrayList<>();
    private List<IndexHealth> careOrder = new ArrayList<>();
    private List<TrendPoint> points = new ArrayList<>();
    private List<LocalDate> trendDays = new ArrayList<>();
    private LocalDate today;
    private int seq;
    private boolean loaded, sizesLoading, adjusting;
    private BiConsumer<String, String> indexOpener;

    public DashboardModule() {
        view.setOpaque(false);
        view.setBorder(new EmptyBorder(16, 18, 12, 18));
        view.add(header(), BorderLayout.NORTH);

        JPanel cards = new JPanel(new GridLayout(1, 6, 10, 0));
        cards.setOpaque(false);
        cPend.setAccent(FTheme.WARN);
        cErr.setAccent(FTheme.ERROR);
        cCare.setAccent(FTheme.WARN);
        for (FStatCard c : allCards()) cards.add(c);

        // Größe je Index
        sizeChart.setMode(FBarChart.Mode.STACKED);
        sizeChart.setSeries(IndexHealth.SIZE_PARTS, PART_COLORS);
        sizeChart.setFormat(v -> IndexHealth.bytes((long) v));
        sizeChart.setEmptyText("Keine Indizes.");
        sizeLegend.set(IndexHealth.SIZE_PARTS, PART_COLORS, IndexHealth.SIZE_PARTS_TIP);
        sizeChart.setListener(i -> selectIndex(sizeOrder.get(i).name));
        JComponent sizeCard = chartCard("Größe je Index", FGlyph.DATABASE, sizeLegend, sizeChart.scroller(), sizeNote);

        // Pflegezustand
        careChart.setMode(FBarChart.Mode.GROUPED);
        careChart.setSeries(new String[]{"Garbage", "Fragmentierung"}, new Color[]{FTheme.MAGENTA, FTheme.WARN});
        careChart.setThresholds(IndexHealth.GARBAGE_WARN, IndexHealth.FRAG_WARN);
        careChart.setFormat(IndexHealth::pct);
        careChart.setEmptyText("Keine Indizes mit Token-Tabelle ($I mit TOKEN_TEXT).");
        careLegend.set(new String[]{"Garbage", "Fragmentierung (geschätzt)"}, new Color[]{FTheme.MAGENTA, FTheme.WARN},
                new String[]{"gelöschte DocIDs ($N) im Verhältnis zu allen DocIDs – verschwinden mit OPTIMIZE",
                        "1 − Tokens / $I-Zeilen; Oracles Schätzung aus INDEX_STATS – bei sehr häufigen Tokens etwas zu hoch"});
        careChart.setListener(i -> selectIndex(careOrder.get(i).name));
        careLegend.setNote("Schwellen " + IndexHealth.pct(IndexHealth.GARBAGE_WARN) + " / " + IndexHealth.pct(IndexHealth.FRAG_WARN));
        JComponent careCard = chartCard("Pflegezustand", FGlyph.OPTIMIZE, careLegend, careChart.scroller(), careNote);

        // Fehler je Tag
        trend.setUnit("Fehler");
        trend.setEmptyText("Keine Fehler in diesem Zeitraum.");
        trend.setListener(this::showErrors);
        trendLegend.setNote("CTX_USER_INDEX_ERRORS");
        JComponent trendCard = chartCard("Fehler je Tag", FGlyph.WARNING, trendLegend, trend, trendNote);

        JPanel chartsRow = new JPanel(new GridLayout(1, 3, 12, 0));
        chartsRow.setOpaque(false);
        chartsRow.add(sizeCard);
        chartsRow.add(careCard);
        chartsRow.add(trendCard);
        chartsRow.setPreferredSize(new Dimension(100, 290));

        // Tabelle
        table.getColumnModel().getColumn(0).setCellRenderer(new LightRenderer());
        table.getColumnModel().getColumn(3).setCellRenderer(new NumRenderer(0));
        table.getColumnModel().getColumn(4).setCellRenderer(new NumRenderer(1));
        table.getColumnModel().getColumn(5).setCellRenderer(new NumRenderer(0));
        table.getColumnModel().getColumn(6).setCellRenderer(new PctRenderer(IndexHealth.FRAG_WARN));
        table.getColumnModel().getColumn(7).setCellRenderer(new PctRenderer(IndexHealth.GARBAGE_WARN));
        table.getColumnModel().getColumn(8).setCellRenderer(new NumRenderer(2));
        table.getColumnModel().getColumn(9).setCellRenderer(new NumRenderer(3));
        int[] w = {30, 190, 104, 84, 78, 70, 62, 66, 62, 56, 240};
        for (int i = 0; i < w.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(w[i]);
        table.getColumnModel().getColumn(0).setMaxWidth(36);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !adjusting) tableSelected();
        });
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) openSelected();
            }
        });
        FGlassPanel tableCard = new FGlassPanel("Indizes", FGlyph.INDEX);
        tableCard.add(table.wrap(), BorderLayout.CENTER);
        tableNote.setBorder(new EmptyBorder(6, 2, 0, 0));
        tableNote.setText("Ampel: rot = Fehler in " + CtxDashboardDao.RECENT_DAYS + " Tagen oder Status · gelb = Pending, Garbage ab "
                + IndexHealth.pct(IndexHealth.GARBAGE_WARN) + ", Fragmentierung ab " + IndexHealth.pct(IndexHealth.FRAG_WARN)
                + " · Doppelklick öffnet den Index im Reiter Index");
        tableCard.add(tableNote, BorderLayout.SOUTH);
        tableCard.setPreferredSize(new Dimension(100, 270));

        JPanel top = new JPanel(new FColumnLayout(12));
        top.setOpaque(false);
        top.add(cards);
        top.add(chartsRow);
        FScrollColumn content = new FScrollColumn(new BorderLayout(0, 12));
        content.setBorder(new EmptyBorder(12, 0, 0, 0));
        content.add(top, BorderLayout.NORTH);
        content.add(tableCard, BorderLayout.CENTER);
        tabs.addTab("Übersicht", content.scroller());
        tabs.addTab("Index", detailPanel);
        tabs.addChangeListener(e -> tabChanged());
        view.add(tabs, BorderLayout.CENTER);

        sizeTimer.setRepeats(false);
        clear("nicht verbunden");
    }

    private FStatCard[] allCards() {
        return new FStatCard[]{cIdx, cDocs, cSize, cPend, cErr, cCare};
    }

    private JComponent header() {
        JPanel h = new JPanel(new BorderLayout());
        h.setOpaque(false);
        JPanel t = new JPanel(new BorderLayout(0, 2));
        t.setOpaque(false);
        t.add(FLabel.hero("Dashboard"), BorderLayout.NORTH);
        subPanel.setOpaque(false);
        subPanel.add(FLabel.dim("Zustand aller Text-Indizes — Belegung, Pflege und Fehler auf einen Blick"), "over");
        subPanel.add(detailPanel.getSubtitle(), "index");
        t.add(subPanel, BorderLayout.CENTER);
        h.add(t, BorderLayout.WEST);
        FToolbar tb = new FToolbar();
        toolPanel.setOpaque(false);
        toolPanel.add(tb, "over");
        toolPanel.add(detailPanel.getToolbar(), "index");
        tb.add(FLabel.dim("Fehler-Zeitraum"));
        period.setSelectedItem("30 Tage");
        period.setPreferredSize(new Dimension(112, period.getPreferredSize().height));
        period.setToolTipText("Zeitraum des Fehler-Trends – die Ampel zählt immer die letzten " + CtxDashboardDao.RECENT_DAYS + " Tage");
        period.addActionListener(e -> {
            if (!adjusting) loadTrend();
        });
        tb.add(period);
        tb.separator();
        refreshBtn.addActionListener(e -> load());
        tb.add(refreshBtn);
        h.add(toolPanel, BorderLayout.EAST);
        return h;
    }

    private static JComponent chartCard(String title, FIcon glyph, FChartLegend legend, JComponent chart, JLabel note) {
        FGlassPanel p = new FGlassPanel(title, glyph);
        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.setBorder(new EmptyBorder(0, 0, 6, 0));
        north.add(legend, BorderLayout.CENTER);
        p.add(north, BorderLayout.NORTH);
        p.add(chart, BorderLayout.CENTER);
        note.setBorder(new EmptyBorder(6, 2, 0, 0));
        p.add(note, BorderLayout.SOUTH);
        return p;
    }

    /** Index im Index-Manager öffnen; zweiter Wert = Reiter (null = wie zuletzt). */
    public void setIndexOpener(BiConsumer<String, String> opener) {
        indexOpener = opener;
        detailPanel.setManagerOpener(opener == null ? null : n -> opener.accept(n, null));
    }

    /** Index im Index-Manager öffnen und den Dialog Optimieren zeigen. */
    public void setOptimizeOpener(Consumer<String> opener) {
        detailPanel.setOptimizer(opener);
    }

    private boolean indexTab() {
        return tabs.getSelectedComponent() == detailPanel;
    }

    private void tabChanged() {
        boolean ix = indexTab();
        subCards.show(subPanel, ix ? "index" : "over");
        toolCards.show(toolPanel, ix ? "index" : "over");
        if (ix) detailPanel.shown();
    }

    /** Öffnet einen Index im Reiter „Index“. */
    public void openDetail(String name) {
        if (name == null) return;
        detailPanel.open(name);
        tabs.setSelectedComponent(detailPanel);
    }

    // ================================================================== Laden

    private StudioContext ctx() {
        return StudioContext.get();
    }

    private int days() {
        String s = (String) period.getSelectedItem();
        return s == null ? 30 : Integer.parseInt(s.substring(0, s.indexOf(' ')));
    }

    private void load() {
        if (!ctx().isConnected()) return;
        final int my = ++seq;
        final int d = days();
        sizesLoading = false;
        ctx().run("Dashboard laden", () -> {
            CtxDashboardDao dao = new CtxDashboardDao(ctx().getSession());
            List<IndexHealth> l = dao.overview();
            List<TrendPoint> t = dao.errorTrend(d);
            java.sql.Date td = dao.today();
            return new Object[]{l, t, td};
        }, r -> {
            if (my != seq) return;
            @SuppressWarnings("unchecked") List<IndexHealth> l = (List<IndexHealth>) r[0];
            @SuppressWarnings("unchecked") List<TrendPoint> t = (List<TrendPoint>) r[1];
            data = l;
            points = t;
            today = r[2] == null ? LocalDate.now() : ((java.sql.Date) r[2]).toLocalDate();
            loaded = true;
            showAll();
            List<String> names = new ArrayList<>();
            for (IndexHealth h : l) if (!h.policy) names.add(h.name);
            Collections.sort(names);
            detailPanel.setIndexes(names);
            if (indexTab()) detailPanel.shown();
            loadSizes(my);
        });
    }

    private void loadTrend() {
        if (!ctx().isConnected() || !loaded) return;
        final int my = seq;
        final int d = days();
        ctx().run("Fehler-Trend laden", () -> new CtxDashboardDao(ctx().getSession()).errorTrend(d), t -> {
            if (my != seq) return;
            points = t;
            fillTrend();
        });
    }

    private void loadSizes(int my) {
        List<String> names = new ArrayList<>();
        for (IndexHealth h : data) if (!h.policy) names.add(h.name);
        if (names.isEmpty()) return;
        sizesLoading = true;
        ctx().run("Index-Größen laden (INDEX_SIZE)", () -> {
            new CtxDashboardDao(ctx().getSession()).sizes(names, (ix, s) -> SwingUtilities.invokeLater(() -> sizeArrived(my, ix, s)));
            return Boolean.TRUE;
        }, r -> {
            if (my != seq) return;
            sizesLoading = false;
            sizesChanged();
        }, err -> {
            if (my != seq) return;
            sizesLoading = false;
            for (IndexHealth h : data) if (h.sizeBytes == -1) h.sizeBytes = -2;
            sizesChanged();
            sizeNote.setText("INDEX_SIZE gescheitert: " + err.getMessage());
        });
    }

    private void sizeArrived(int my, String index, SizeInfo s) {
        if (my != seq) return;
        for (IndexHealth h : data) {
            if (!h.name.equals(index)) continue;
            if (s.error != null) {
                h.sizeBytes = -2;
                h.sizeError = s.error;
            } else {
                h.sizeBytes = s.total;
                System.arraycopy(s.parts, 0, h.sizeParts, 0, h.sizeParts.length);
                h.sizeObjects = s.objects;
            }
        }
        sizeTimer.restart();
    }

    private void sizesChanged() {
        fillSizeChart();
        fillCards();
        updateTableSizes();
    }

    // ================================================================== Anzeigen

    private void clear(String why) {
        data = new ArrayList<>();
        points = new ArrayList<>();
        rows.clear();
        model.clear();
        for (FStatCard c : allCards()) {
            c.setValue(0);
            c.setSubtitle(why);
        }
        cSize.setText("–");
        sizeChart.setData(new String[0], new double[IndexHealth.SIZE_PARTS.length][0], null);
        careChart.setData(new String[0], new double[2][0], null);
        trend.setData(new String[0], new String[0], new String[0], new Color[0], new double[0][]);
        trendLegend.set(new String[0], new Color[0], null);
        sizeNote.setText(" ");
        careNote.setText(" ");
        trendNote.setText(" ");
    }

    private void showAll() {
        fillCards();
        fillTable();
        fillSizeChart();
        fillCareChart();
        fillTrend();
    }

    private void fillCards() {
        int idx = 0, ctxCount = 0, pol = 0, red = 0, yellow = 0, sized = 0, sizeErr = 0;
        long live = 0, garbage = 0, pend = 0, pendIdx = 0, err = 0, errAll = 0, bytes = 0;
        for (IndexHealth h : data) {
            if (h.policy) {
                pol++;
                continue;
            }
            idx++;
            if ("CONTEXT".equals(h.rawType)) ctxCount++;
            live += h.liveDocs();
            garbage += Math.max(0, h.garbage);
            pend += h.pending;
            if (h.pending > 0) pendIdx++;
            err += h.errorsRecent;
            errAll += h.errors;
            if (h.light() == Light.RED) red++;
            if (h.light() == Light.YELLOW) yellow++;
            if (h.sizeBytes >= 0) {
                bytes += h.sizeBytes;
                sized++;
            } else if (h.sizeBytes == -2) {
                sizeErr++;
            }
        }
        cIdx.setValue(idx);
        cIdx.setSubtitle(ctxCount + " CONTEXT · " + (idx - ctxCount) + " andere" + (pol > 0 ? " · " + pol + " Pol." : ""));
        cDocs.setValue(live);
        cDocs.setSubtitle(garbage > 0 ? String.format(Locale.GERMANY, "+ %,d gelöscht, noch im Index", garbage) : "über alle Indizes");
        cSize.setText(sized == 0 ? (sizesLoading ? "…" : "–") : IndexHealth.bytes(bytes));
        cSize.setSubtitle(sizesLoading ? "lädt " + sized + " von " + idx + " …"
                : "INDEX_SIZE · " + sized + " Indizes" + (sizeErr > 0 ? " · " + sizeErr + " ohne" : ""));
        cPend.setValue(pend);
        cPend.setSubtitle(pend > 0 ? "in " + pendIdx + (pendIdx == 1 ? " Index" : " Indizes") + " – Sync" : "alles synchron");
        cErr.setValue(err);
        cErr.setSubtitle(errAll > 0 ? "insgesamt " + errAll : "keine Fehler");
        cCare.setValue(red + yellow);
        cCare.setSubtitle(red + yellow == 0 ? "alles in Ordnung" : red + " rot · " + yellow + " gelb");
        cCare.setAccent(red > 0 ? FTheme.ERROR : yellow > 0 ? FTheme.WARN : FTheme.OK);
    }

    private void fillTable() {
        String keep = selectedName();
        rows.clear();
        List<IndexHealth> sorted = new ArrayList<>(data);
        sorted.sort(Comparator.comparing((IndexHealth h) -> h.light()).thenComparing(h -> h.name));
        List<Object[]> r = new ArrayList<>();
        for (IndexHealth h : sorted) {
            rows.add(h);
            r.add(row(h));
        }
        adjusting = true;
        model.setRows(r);
        adjusting = false;
        if (keep != null) selectIndex(keep);
        tableNote.setToolTipText(null);
    }

    private Object[] row(IndexHealth h) {
        String type = h.policy ? "Policy" : h.rawType + (h.partitions > 0 ? " (" + h.partitions + " P.)" : "");
        return new Object[]{h.light(), h.name, type, h.policy ? -1L : h.liveDocs(), h.sizeBytes,
                h.tokens, h.hasTokens() && h.tokens >= 0 ? h.fragRatio() : -1d, h.garbage >= 0 ? h.garbageRatio() : -1d,
                h.policy ? -1L : h.pending, h.policy ? -1L : h.errorsRecent, String.join(" · ", h.reasons(CtxDashboardDao.RECENT_DAYS))};
    }

    private void updateTableSizes() {
        for (int i = 0; i < rows.size(); i++) model.setValue(i, 4, rows.get(i).sizeBytes);
    }

    private void fillSizeChart() {
        sizeOrder = new ArrayList<>();
        for (IndexHealth h : data) if (!h.policy) sizeOrder.add(h);
        sizeOrder.sort((a, b) -> {
            long x = a.sizeBytes, y = b.sizeBytes;
            if ((x < 0) != (y < 0)) return x < 0 ? 1 : -1;
            int c = Long.compare(y, x);
            return c != 0 ? c : a.name.compareTo(b.name);
        });
        int n = sizeOrder.size(), parts = IndexHealth.SIZE_PARTS.length;
        String[] cats = new String[n];
        String[] tips = new String[n];
        double[][] v = new double[parts][n];
        int loadedCount = 0, failed = 0;
        for (int i = 0; i < n; i++) {
            IndexHealth h = sizeOrder.get(i);
            cats[i] = h.name;
            if (h.sizeBytes == -1) {
                for (int p = 0; p < parts; p++) v[p][i] = Double.NaN;
                tips[i] = h.rawType;
            } else if (h.sizeBytes == -2) {
                failed++;
                tips[i] = h.rawType + " · INDEX_SIZE: " + (h.sizeError == null ? "nicht verfügbar" : h.sizeError);
            } else {
                loadedCount++;
                for (int p = 0; p < parts; p++) v[p][i] = h.sizeParts[p];
                tips[i] = h.rawType + " · " + h.sizeObjects + " Objekte" + (h.partitions > 0 ? " in " + h.partitions + " Partitionen" : "");
            }
        }
        sizeChart.setData(cats, v, tips);
        sizeNote.setText(sizesLoading ? "Quelle CTX_REPORT.INDEX_SIZE · " + loadedCount + " von " + n + " geladen …"
                : "Quelle CTX_REPORT.INDEX_SIZE · belegter Platz (allocated)" + (failed > 0 ? " · " + failed + " ohne Bericht" : ""));
        reselectCharts();
    }

    private void fillCareChart() {
        careOrder = new ArrayList<>();
        for (IndexHealth h : data) if (!h.policy && h.hasTokens() && h.tokens >= 0) careOrder.add(h);
        careOrder.sort((a, b) -> {
            double x = Math.max(a.garbageRatio() / IndexHealth.GARBAGE_WARN, a.fragRatio() / IndexHealth.FRAG_WARN);
            double y = Math.max(b.garbageRatio() / IndexHealth.GARBAGE_WARN, b.fragRatio() / IndexHealth.FRAG_WARN);
            int c = Double.compare(y, x);
            return c != 0 ? c : a.name.compareTo(b.name);
        });
        int n = careOrder.size();
        String[] cats = new String[n];
        String[] tips = new String[n];
        double[][] v = new double[2][n];
        int over = 0;
        for (int i = 0; i < n; i++) {
            IndexHealth h = careOrder.get(i);
            cats[i] = h.name;
            v[0][i] = h.garbageRatio();
            v[1][i] = h.fragRatio();
            if (h.garbageRatio() >= IndexHealth.GARBAGE_WARN || h.fragRatio() >= IndexHealth.FRAG_WARN) over++;
            tips[i] = String.format(Locale.GERMANY, "%,d DocIDs, davon %,d gelöscht · %,d $I-Zeilen für %,d Tokens%s",
                    h.docIds, Math.max(0, h.garbage), h.iRows, Math.max(0, h.tokens),
                    h.stagedRows > 0 ? String.format(Locale.GERMANY, " (%,d in $G)", h.stagedRows) : "");
        }
        careChart.setData(cats, v, tips);
        careNote.setText(n == 0 ? " " : over == 0 ? "alle unter den Schwellen (gestrichelt)"
                : over + (over == 1 ? " Index über" : " Indizes über") + " einer Schwelle – Optimieren im Index-Manager");
        reselectCharts();
    }

    private void fillTrend() {
        int d = days();
        LocalDate end = today == null ? LocalDate.now() : today;
        trendDays = new ArrayList<>();
        for (int i = d - 1; i >= 0; i--) trendDays.add(end.minusDays(i));
        Map<String, Integer> seriesIndex = new LinkedHashMap<>();
        Map<String, Long> totals = new TreeMap<>();
        for (TrendPoint p : points) totals.merge(p.index, p.count, Long::sum);
        for (String ix : totals.keySet()) seriesIndex.put(ix, seriesIndex.size());
        int s = seriesIndex.size();
        String[] names = seriesIndex.keySet().toArray(new String[0]);
        Color[] colors = new Color[s];
        for (int i = 0; i < s; i++) colors[i] = FChartColors.series(i);
        double[][] v = new double[s][d];
        long sum = 0;
        for (TrendPoint p : points) {
            int col = trendDays.indexOf(p.day.toLocalDate());
            if (col < 0) continue;
            v[seriesIndex.get(p.index)][col] += p.count;
            sum += p.count;
        }
        DateTimeFormatter shortF = DateTimeFormatter.ofPattern("dd.MM.");
        DateTimeFormatter longF = DateTimeFormatter.ofPattern("EEEE, dd.MM.yyyy", Locale.GERMANY);
        String[] sl = new String[d];
        String[] ll = new String[d];
        for (int i = 0; i < d; i++) {
            sl[i] = trendDays.get(i).format(shortF);
            ll[i] = trendDays.get(i).format(longF);
        }
        trend.setData(sl, ll, names, colors, v);
        String[] legendNames = new String[s];
        for (int i = 0; i < s; i++) legendNames[i] = names[i] + " (" + totals.get(names[i]) + ")";
        trendLegend.set(legendNames, colors, null);
        trendNote.setText(sum == 0 ? "keine Fehler in " + d + " Tagen"
                : sum + " Fehler in " + d + " Tagen · Säule anklicken für die Liste");
    }

    // ================================================================== Auswahl

    private String selectedName() {
        int r = table.getSelectedModelRow();
        return r < 0 || r >= rows.size() ? null : rows.get(r).name;
    }

    private void selectIndex(String name) {
        for (int i = 0; i < rows.size(); i++) {
            if (!rows.get(i).name.equals(name)) continue;
            int v = table.convertRowIndexToView(i);
            if (v < 0) return;
            adjusting = true;
            table.getSelectionModel().setSelectionInterval(v, v);
            adjusting = false;
            table.scrollRectToVisible(table.getCellRect(v, 0, true));
            reselectCharts();
            return;
        }
    }

    private void tableSelected() {
        reselectCharts();
        String n = selectedName();
        if (n != null) detailPanel.setWanted(n);
    }

    private void reselectCharts() {
        String n = selectedName();
        sizeChart.setSelected(n == null ? -1 : sizeChart.indexOf(n));
        careChart.setSelected(n == null ? -1 : careChart.indexOf(n));
    }

    private void openSelected() {
        String n = selectedName();
        if (n == null) return;
        for (IndexHealth h : data) {
            if (h.name.equals(n) && h.policy) {
                if (indexOpener != null) indexOpener.accept(n, null);
                return;
            }
        }
        openDetail(n);
    }

    // ================================================================== Fehler eines Tages

    private void showErrors(int column) {
        if (column < 0 || column >= trendDays.size() || !ctx().isConnected()) return;
        LocalDate day = trendDays.get(column);
        ctx().run("Fehler vom " + day, () -> new CtxDashboardDao(ctx().getSession()).errorsOn(java.sql.Date.valueOf(day)), list -> {
            FDialog d = new FDialog(SwingUtilities.getWindowAncestor(view), "Fehler vom "
                    + day.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")));
            FRowTableModel m = new FRowTableModel("Zeitpunkt", "Index", "Textkey", "Fehler");
            SimpleDateFormat f = new SimpleDateFormat("HH:mm:ss");
            List<Object[]> r = new ArrayList<>();
            for (CtxIndexError e : list) {
                r.add(new Object[]{e.timestamp == null ? "" : f.format(e.timestamp), e.index, e.textKey,
                        e.text == null ? "" : e.text.replaceAll("\\s+", " ")});
            }
            m.setRows(r);
            FTable t = new FTable(m);
            int[] w = {80, 170, 150, 420};
            for (int i = 0; i < w.length; i++) t.getColumnModel().getColumn(i).setPreferredWidth(w[i]);
            JTextArea detail = new JTextArea(3, 60);
            detail.setEditable(false);
            detail.setLineWrap(true);
            detail.setWrapStyleWord(true);
            detail.setFont(FTheme.FONT_SMALL);
            detail.setForeground(FTheme.TEXT);
            detail.setBackground(FTheme.PANEL);
            detail.setBorder(new EmptyBorder(6, 8, 6, 8));
            t.getSelectionModel().addListSelectionListener(e -> {
                int row = t.getSelectedModelRow();
                if (row < 0) {
                    detail.setText("");
                    return;
                }
                CtxIndexError err = list.get(row);
                detail.setText(err.index + " · " + err.textKey + "\n" + (err.text == null ? "" : err.text.trim()));
                detail.setCaretPosition(0);
            });
            t.addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    int row = t.getSelectedModelRow();
                    if (e.getClickCount() == 2 && row >= 0 && indexOpener != null) {
                        d.close(false);
                        indexOpener.accept((String) m.getValueAt(row, 1), "Fehler");
                    }
                }
            });
            FScrollPane sp = t.wrap();
            sp.setPreferredSize(new Dimension(820, 260));
            FScrollPane dp = new FScrollPane(detail);
            dp.setPreferredSize(new Dimension(820, 70));
            JPanel center = new JPanel(new BorderLayout(0, 8));
            center.setOpaque(false);
            center.add(sp, BorderLayout.CENTER);
            center.add(dp, BorderLayout.SOUTH);
            JLabel head = FLabel.dim(list.size() + " Fehler aus CTX_USER_INDEX_ERRORS · Doppelklick öffnet den Index im Index-Manager, Reiter Fehler");
            head.setBorder(new EmptyBorder(0, 0, 8, 0));
            d.getBody().add(head, BorderLayout.NORTH);
            d.getBody().add(center, BorderLayout.CENTER);
            if (!list.isEmpty()) t.getSelectionModel().setSelectionInterval(0, 0);
            d.addButton("Schließen", FButtonVariant.PRIMARY, e -> d.close(true));
            d.showDialog();
        });
    }

    // ================================================================== Renderer

    /** Ampel als Punkt, Tooltip mit den Gründen. */
    private final class LightRenderer extends FTableStyler.StripeRenderer {
        private Color dot;

        LightRenderer() {
            new FTableStyler().super(SwingConstants.CENTER);
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, "", sel, focus, row, col);
            Light light = value instanceof Light ? (Light) value : Light.NONE;
            dot = light == Light.RED ? FTheme.ERROR : light == Light.YELLOW ? FTheme.WARN : light == Light.GREEN ? FTheme.OK : null;
            int m = t.convertRowIndexToModel(row);
            l.setToolTipText(m < rows.size() ? String.join(" · ", rows.get(m).reasons(CtxDashboardDao.RECENT_DAYS)) : null);
            return l;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (dot == null) return;
            Graphics2D g2 = (Graphics2D) g.create();
            FTheme.hints(g2);
            int d = 10, x = (getWidth() - d) / 2, y = (getHeight() - d) / 2;
            g2.setColor(FTheme.alpha(dot, 70));
            g2.fillOval(x - 3, y - 3, d + 6, d + 6);
            g2.setColor(dot);
            g2.fillOval(x, y, d, d);
            g2.dispose();
        }
    }

    /** Zahlen: 0 = Anzahl, 1 = Bytes, 2 = Pending (gelb > 0), 3 = Fehler (rot > 0); negativ = „–“. */
    private final class NumRenderer extends FTableStyler.StripeRenderer {
        private final int kind;

        NumRenderer(int kind) {
            new FTableStyler().super(SwingConstants.RIGHT);
            this.kind = kind;
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            long v = value instanceof Number ? ((Number) value).longValue() : -2;
            String s = kind == 1 ? IndexHealth.bytes(v) : v < 0 ? "–" : String.format(Locale.GERMANY, "%,d", v);
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, s, sel, focus, row, col);
            if (!sel) {
                if (v < 0) l.setForeground(FTheme.TEXT_MUTED);
                else if (kind == 2 && v > 0) l.setForeground(FTheme.WARN);
                else if (kind == 3 && v > 0) l.setForeground(FTheme.ERROR);
            }
            return l;
        }
    }

    /** Anteil in Prozent; ab der Schwelle gelb und fett. */
    private final class PctRenderer extends FTableStyler.StripeRenderer {
        private final double warn;

        PctRenderer(double warn) {
            new FTableStyler().super(SwingConstants.RIGHT);
            this.warn = warn;
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            double v = value instanceof Number ? ((Number) value).doubleValue() : -1;
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, v < 0 ? "–" : IndexHealth.pct(v), sel, focus, row, col);
            if (!sel) {
                if (v < 0) l.setForeground(FTheme.TEXT_MUTED);
                else if (v >= warn) l.setForeground(FTheme.WARN);
            }
            l.setFont(v >= warn ? t.getFont().deriveFont(Font.BOLD) : t.getFont());
            return l;
        }
    }

    // ================================================================== StudioModule

    @Override public String getId() { return "dashboard"; }
    @Override public String getTitle() { return "Dashboard"; }
    @Override public FIcon getGlyph() { return FGlyph.CHART; }
    @Override public JComponent getView() { return view; }

    @Override
    public void sessionChanged(CtxSession s) {
        seq++;
        loaded = false;
        sizesLoading = false;
        clear(s == null ? "nicht verbunden" : "lädt beim Öffnen");
        detailPanel.sessionChanged(s);
        if (s != null && view.isShowing()) load();
    }

    @Override
    public void shown() {
        if (ctx().isConnected() && !loaded) load();
        else if (indexTab()) detailPanel.shown();
    }
}
