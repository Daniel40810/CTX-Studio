package com.dan.ctxstudio.modules.dash;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxDashboardDao.SizeInfo;
import com.dan.ctxstudio.dal.CtxIndexDetailDao;
import com.dan.ctxstudio.dal.CtxIndexDetailDao.Metric;
import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.IndexDetail;
import com.dan.ctxstudio.model.IndexDetail.FragStats;
import com.dan.ctxstudio.model.IndexDetail.Kind;
import com.dan.ctxstudio.model.IndexDetail.Part;
import com.dan.ctxstudio.model.IndexDetail.TokenStat;
import com.dan.ctxstudio.model.IndexDetail.TypeStat;
import com.dan.ctxstudio.model.IndexHealth;
import com.dan.ctxstudio.model.TokenTypes;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Dashboard, Reiter „Index“ (Stufe G2a): ein Index im Detail – Kennzahlen, Top-Tokens und Token-Typen aus $I,
 * Belegung (INDEX_SIZE) und Fragmentierung (INDEX_STATS). Nur lesend; Optimieren und Sync bleiben im
 * Index-Manager. INDEX_STATS läuft beim Öffnen von selbst bis {@link CtxIndexDetailDao#AUTO_STATS_MAX_ROWS}
 * $I-Zeilen, darüber nur über „Messen“. Bei Partitionen zählt „alle“ nur aus $I; INDEX_STATS und INDEX_SIZE
 * gibt es dann je Partition.
 */
public class IndexDetailPanel extends JPanel {

    private static final String ALL_PARTS = "alle Partitionen";
    private static final String ALL_TYPES = "alle Typen";
    private static final Color[] METRIC_COLORS = {FTheme.TEAL, FTheme.WARN, FTheme.INFO, FTheme.SYN_NUMBER};
    private static final Metric[] METRICS = {Metric.DOCS, Metric.ROWS, Metric.BYTES};
    private static final Metric[] SVM_METRICS = {Metric.SCORE};

    // Kopf (liegt in der Kopfzeile des Dashboards)
    private final FComboBox<String> indexBox = new FComboBox<>();
    private final FComboBox<String> partBox = new FComboBox<>();
    private final FButton measureBtn = new FButton("Messen", FGlyph.PLAY, FButtonVariant.GHOST);
    private final FButton managerBtn = new FButton("Index-Manager", FGlyph.INDEX, FButtonVariant.GHOST);
    private final FToolbar toolbar = new FToolbar();
    private final JLabel subtitle = FLabel.dim("Index wählen – Doppelklick in der Übersicht oder Auswahl oben rechts");

    // Kennzahlen
    private final FStatCard cDocs = new FStatCard(FGlyph.DOCUMENT, "Dokumente");
    private final FStatCard cTokens = new FStatCard(FGlyph.TAG, "Tokens");
    private final FStatCard cRows = new FStatCard(FGlyph.TREE, "$I-Zeilen");
    private final FStatCard cFrag = new FStatCard(FGlyph.OPTIMIZE, "Fragmentierung");
    private final FStatCard cGarbage = new FStatCard(FGlyph.TRASH, "Garbage");
    private final FStatCard cSize = new FStatCard(FGlyph.DATABASE, "Größe");

    // Top-Tokens
    private final FComboBox<Metric> metricBox = new FComboBox<>(METRICS);
    private final FComboBox<String> typeBox = new FComboBox<>();
    private final FComboBox<Integer> countBox = new FComboBox<>(new Integer[]{20, 50, 100});
    private final FTextField search = new FTextField("", 13);
    private final FBarChart topChart = new FBarChart();
    private final JLabel topNote = FLabel.dim(" ");
    private final javax.swing.Timer searchTimer = new javax.swing.Timer(350, e -> loadTop());
    private final List<Integer> typeValues = new ArrayList<>();

    // Token-Typen
    private final FRowTableModel typesModel = new FRowTableModel("Typ", "Bedeutung", "Tokens", "$I-Zeilen", "Größe")
            .types(Integer.class, String.class, Long.class, Long.class, Long.class);
    private final FTable typesTable = new FTable(typesModel);
    private final JLabel typesNote = FLabel.dim(" ");

    // Fragmentierung
    private final JLabel[] facts = new JLabel[6];
    private final FBarChart fragChart = new FBarChart();
    private final JLabel fragHead = FLabel.dim("Am stärksten fragmentierte Tokens");
    private final JLabel fragNote = FLabel.dim(" ");
    private final FButton optimizeBtn = new FButton("Optimieren …", FGlyph.OPTIMIZE, FButtonVariant.GHOST);

    // Zustand
    private IndexDetail detail;
    private Part part;
    private List<TypeStat> types = new ArrayList<>();
    private List<TokenStat> top = new ArrayList<>();
    private FragStats stats;
    private String statsInfo;
    private SizeInfo size;
    private Integer topType = 0;
    private String wanted;
    private int seq, topSeq;
    private boolean adjusting;
    private Consumer<String> managerOpener;
    private Consumer<String> optimizer;

    public IndexDetailPanel() {
        super(new BorderLayout());
        setOpaque(false);
        buildToolbar();

        JPanel cards = new JPanel(new GridLayout(1, 6, 10, 0));
        cards.setOpaque(false);
        for (FStatCard c : allCards()) cards.add(c);

        JPanel middle = new JPanel(new BorderLayout(12, 0));
        middle.setOpaque(false);
        middle.add(topCard(), BorderLayout.CENTER);
        JComponent tc = typesCard();
        tc.setPreferredSize(new Dimension(440, 100));
        middle.add(tc, BorderLayout.EAST);
        middle.setPreferredSize(new Dimension(100, 410));

        JComponent fc = fragCard();
        fc.setPreferredSize(new Dimension(100, 300));

        FScrollColumn content = new FScrollColumn(new FColumnLayout(12));
        content.setBorder(new EmptyBorder(12, 0, 0, 0));
        content.add(cards);
        content.add(middle);
        content.add(fc);
        add(content.scroller(), BorderLayout.CENTER);
        clear();
    }

    private FStatCard[] allCards() {
        return new FStatCard[]{cDocs, cTokens, cRows, cFrag, cGarbage, cSize};
    }

    private void buildToolbar() {
        indexBox.setPreferredSize(new Dimension(250, indexBox.getPreferredSize().height));
        indexBox.setToolTipText("Index wählen");
        indexBox.addActionListener(e -> {
            if (adjusting) return;
            String n = (String) indexBox.getSelectedItem();
            if (n != null && (detail == null || !n.equals(detail.name))) open(n);
        });
        partBox.setPreferredSize(new Dimension(150, partBox.getPreferredSize().height));
        partBox.setToolTipText("Bei Partitionen: „alle“ zählt nur aus $I – INDEX_STATS und INDEX_SIZE je Partition");
        partBox.addActionListener(e -> {
            if (!adjusting && detail != null) load(detail.name, false);
        });
        measureBtn.setToolTipText("Alles neu laden und INDEX_STATS ausführen – auch bei großen Indizes");
        measureBtn.addActionListener(e -> {
            if (detail != null) load(detail.name, true);
        });
        managerBtn.setToolTipText("Diesen Index im Index-Manager öffnen (Sync, Optimieren, DDL …)");
        managerBtn.addActionListener(e -> {
            if (detail != null && managerOpener != null) managerOpener.accept(detail.name);
        });
        toolbar.add(indexBox);
        toolbar.add(partBox);
        toolbar.separator();
        toolbar.add(measureBtn);
        toolbar.add(managerBtn);
    }

    /** Werkzeugleiste für die Kopfzeile des Dashboards. */
    public JComponent getToolbar() {
        return toolbar;
    }

    /** Beschreibung des Index für die Kopfzeile. */
    public JLabel getSubtitle() {
        return subtitle;
    }

    public void setManagerOpener(Consumer<String> c) {
        managerOpener = c;
    }

    public void setOptimizer(Consumer<String> c) {
        optimizer = c;
    }

    // ================================================================== Karten

    private JComponent topCard() {
        FGlassPanel p = new FGlassPanel("Top-Tokens", FGlyph.TAG);
        JPanel bar = new JPanel(new FWrapLayout(FlowLayout.LEFT, 6, 3));
        bar.setOpaque(false);
        bar.setBorder(new EmptyBorder(0, 0, 6, 0));
        metricBox.setPreferredSize(new Dimension(142, metricBox.getPreferredSize().height));
        metricBox.setToolTipText("<html>Dokumente: Summe TOKEN_COUNT – gelöschte zählen bis zum Optimieren mit<br>"
                + "$I-Zeilen: viele Zeilen je Token = fragmentiert<br>Größe: Länge von TOKEN_INFO in Bytes</html>");
        typeBox.setPreferredSize(new Dimension(200, typeBox.getPreferredSize().height));
        countBox.setPreferredSize(new Dimension(86, countBox.getPreferredSize().height));
        search.setPlaceholder("Token suchen …");
        search.setToolTipText("Ohne % oder _ am Wortanfang (leucht), sonst als Muster (%turm); Groß-/Kleinschreibung egal");
        metricBox.addActionListener(e -> {
            if (!adjusting) loadTop();
        });
        typeBox.addActionListener(e -> {
            if (adjusting) return;
            int i = typeBox.getSelectedIndex();
            topType = i < 0 || i >= typeValues.size() ? null : typeValues.get(i);
            syncTypeTable();
            loadTop();
        });
        countBox.addActionListener(e -> {
            if (!adjusting) loadTop();
        });
        searchTimer.setRepeats(false);
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { searchTimer.restart(); }
            @Override public void removeUpdate(DocumentEvent e) { searchTimer.restart(); }
            @Override public void changedUpdate(DocumentEvent e) { searchTimer.restart(); }
        });
        bar.add(FLabel.dim("Sortiert nach"));
        bar.add(metricBox);
        bar.add(FLabel.dim("Typ"));
        bar.add(typeBox);
        bar.add(FLabel.dim("Anzahl"));
        bar.add(countBox);
        bar.add(search);
        p.add(bar, BorderLayout.NORTH);
        topChart.setMode(FBarChart.Mode.STACKED);
        topChart.setEmptyText("Keine Tokens.");
        p.add(topChart.scroller(), BorderLayout.CENTER);
        topNote.setBorder(new EmptyBorder(6, 2, 0, 0));
        p.add(topNote, BorderLayout.SOUTH);
        return p;
    }

    private JComponent typesCard() {
        FGlassPanel p = new FGlassPanel("Token-Typen", FGlyph.TREE);
        typesTable.getColumnModel().getColumn(0).setCellRenderer(new NumRenderer(false));
        typesTable.getColumnModel().getColumn(1).setCellRenderer(new TypeNameRenderer());
        typesTable.getColumnModel().getColumn(2).setCellRenderer(new NumRenderer(false));
        typesTable.getColumnModel().getColumn(3).setCellRenderer(new NumRenderer(false));
        typesTable.getColumnModel().getColumn(4).setCellRenderer(new NumRenderer(true));
        int[] w = {40, 128, 70, 74, 92};
        for (int i = 0; i < w.length; i++) typesTable.getColumnModel().getColumn(i).setPreferredWidth(w[i]);
        typesTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int r = typesTable.getSelectedModelRow();
                if (r >= 0 && r < types.size()) chooseType(types.get(r).type);
            }
        });
        p.add(typesTable.wrap(), BorderLayout.CENTER);
        typesNote.setBorder(new EmptyBorder(6, 2, 0, 0));
        p.add(typesNote, BorderLayout.SOUTH);
        return p;
    }

    private JComponent fragCard() {
        FGlassPanel p = new FGlassPanel("Fragmentierung", FGlyph.OPTIMIZE);
        JPanel grid = new JPanel(new GridLayout(1, 2, 18, 0));
        grid.setOpaque(false);

        JPanel left = new JPanel(new BorderLayout(0, 8));
        left.setOpaque(false);
        JPanel kv = new JPanel(new GridBagLayout());
        kv.setOpaque(false);
        String[] keys = {"Zeilen-Fragmentierung", "$I-Zeilen / optimal", "Gelöschte DocIDs", "Größe der $I-Daten",
            "Dokumente", "Gemessen"};
        GridBagConstraints g = new GridBagConstraints();
        g.anchor = GridBagConstraints.WEST;
        g.insets = new Insets(3, 2, 3, 14);
        for (int i = 0; i < keys.length; i++) {
            g.gridy = i;
            g.gridx = 0;
            g.weightx = 0;
            g.fill = GridBagConstraints.NONE;
            kv.add(FLabel.dim(keys[i]), g);
            facts[i] = FLabel.text("–");
            g.gridx = 1;
            g.weightx = 1;
            g.fill = GridBagConstraints.HORIZONTAL;
            kv.add(facts[i], g);
        }
        facts[0].setFont(FTheme.FONT_TITLE);
        left.add(kv, BorderLayout.NORTH);
        JPanel act = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        act.setOpaque(false);
        optimizeBtn.setToolTipText("Index-Manager mit dem Dialog Optimieren öffnen");
        optimizeBtn.addActionListener(e -> {
            if (detail != null && optimizer != null) optimizer.accept(detail.name);
        });
        act.add(optimizeBtn);
        left.add(act, BorderLayout.SOUTH);

        JPanel right = new JPanel(new BorderLayout(0, 4));
        right.setOpaque(false);
        right.add(fragHead, BorderLayout.NORTH);
        fragChart.setMode(FBarChart.Mode.STACKED);
        fragChart.setSeries(new String[]{"Fragmentierung"}, new Color[]{FTheme.WARN});
        fragChart.setFormat(IndexHealth::pct);
        fragChart.setEmptyText(" ");
        right.add(fragChart.scroller(), BorderLayout.CENTER);

        grid.add(left);
        grid.add(right);
        p.add(grid, BorderLayout.CENTER);
        fragNote.setBorder(new EmptyBorder(6, 2, 0, 0));
        p.add(fragNote, BorderLayout.SOUTH);
        return p;
    }

    // ================================================================== Öffnen und Laden

    private StudioContext ctx() {
        return StudioContext.get();
    }

    /** Liste der Indizes für die Auswahl (ohne Policies). */
    public void setIndexes(List<String> names) {
        String keep = detail != null ? detail.name : (String) indexBox.getSelectedItem();
        adjusting = true;
        indexBox.removeAllItems();
        for (String n : names) indexBox.addItem(n);
        if (keep != null) {
            ensureItem(keep);
            indexBox.setSelectedItem(keep);
        } else {
            indexBox.setSelectedIndex(-1);
        }
        adjusting = false;
    }

    private void ensureItem(String name) {
        for (int i = 0; i < indexBox.getItemCount(); i++) if (name.equals(indexBox.getItemAt(i))) return;
        indexBox.addItem(name);
    }

    /** Merkt sich einen Index (Auswahl in der Übersicht), geöffnet wird er beim nächsten Anzeigen. */
    public void setWanted(String name) {
        wanted = name;
    }

    /** Reiter wird sichtbar: gewünschten oder ersten Index laden, falls noch nichts geladen ist. */
    public void shown() {
        if (!ctx().isConnected()) return;
        if (wanted != null && (detail == null || !wanted.equals(detail.name))) {
            open(wanted);
        } else if (detail == null && indexBox.getItemCount() > 0) {
            open(indexBox.getItemAt(0));
        }
    }

    /** Öffnet einen Index (ganzer Index, erster Typ Text). */
    public void open(String name) {
        if (name == null) return;
        wanted = name;
        adjusting = true;
        ensureItem(name);
        indexBox.setSelectedItem(name);
        partBox.removeAllItems();
        adjusting = false;
        topType = 0;
        load(name, false);
    }

    /** Lädt Kopfdaten, Typen, Top-Tokens und Belegung; danach INDEX_STATS, wenn erlaubt oder gefordert. */
    private void load(String name, boolean measure) {
        if (!ctx().isConnected()) return;
        final int my = ++seq;
        topSeq++;
        final String partName = detail != null && name.equals(detail.name) ? selectedPart() : null;
        final Metric wantMetric = metric();
        final int n = count();
        final String q = search.getText();
        final Integer wantType = topType;
        if (detail == null || !name.equals(detail.name)) clearData(name);
        ctx().run("Index " + name + " laden", () -> {
            CtxIndexDetailDao dao = new CtxIndexDetailDao(ctx().getSession());
            IndexDetail d = dao.describe(name);
            Part p = partName == null ? null : d.part(partName);
            List<TypeStat> ty = dao.types(d, p);
            Integer t = resolveType(ty, wantType);
            Metric m = d.kind() == Kind.SVM ? Metric.SCORE : wantMetric == Metric.SCORE ? Metric.DOCS : wantMetric;
            List<TokenStat> tp = dao.top(d, p, m, t, n, q);
            SizeInfo s = d.policy ? null : dao.size(d, p);
            return new Object[]{d, p, ty, t, tp, s, m};
        }, r -> {
            if (my != seq) return;
            detail = (IndexDetail) r[0];
            part = (Part) r[1];
            @SuppressWarnings("unchecked") List<TypeStat> ty = (List<TypeStat>) r[2];
            @SuppressWarnings("unchecked") List<TokenStat> tp = (List<TokenStat>) r[4];
            types = ty;
            topType = (Integer) r[3];
            top = tp;
            size = (SizeInfo) r[5];
            stats = null;
            statsInfo = null;
            setMetrics((Metric) r[6]);
            fillHeader();
            fillTypes();
            fillTop();
            fillCards();
            loadStats(my, measure);
        }, err -> {
            if (my != seq) return;
            subtitle.setText("Laden gescheitert: " + firstLine(err.getMessage()));
            topNote.setText(" ");
        });
    }

    private void loadStats(int my, boolean forced) {
        if (detail == null) return;
        if (!detail.statsPossible(part)) {
            statsInfo = detail.policy ? "Policy – keine Indextabellen"
                    : !detail.statsSupported() ? "INDEX_STATS gibt es für " + detail.rawType + " nicht (DRG-11119)."
                    : "INDEX_STATS braucht bei Partitionen eine Partition – oben rechts wählen.";
            fillFrag();
            return;
        }
        long rows = detail.tokenRows(part);
        if (!forced && rows > CtxIndexDetailDao.AUTO_STATS_MAX_ROWS) {
            statsInfo = String.format(Locale.GERMANY, "%,d $I-Zeilen – INDEX_STATS läuft ab %,d Zeilen nur über „Messen“.",
                    rows, CtxIndexDetailDao.AUTO_STATS_MAX_ROWS);
            fillFrag();
            return;
        }
        statsInfo = "INDEX_STATS läuft …";
        fillFrag();
        final IndexDetail d = detail;
        final Part p = part;
        ctx().run("INDEX_STATS " + d.name + (p == null ? "" : " / " + p.name),
                () -> new CtxIndexDetailDao(ctx().getSession()).stats(d, p), f -> {
                    if (my != seq) return;
                    stats = f;
                    statsInfo = null;
                    fillFrag();
                    fillCards();
                }, err -> {
                    if (my != seq) return;
                    stats = null;
                    statsInfo = "INDEX_STATS gescheitert: " + firstLine(err.getMessage());
                    fillFrag();
                });
    }

    private void loadTop() {
        if (detail == null || !ctx().isConnected()) return;
        final int my = ++topSeq;
        final int s = seq;
        final IndexDetail d = detail;
        final Part p = part;
        final Metric m = metric();
        final Integer t = topType;
        final int n = count();
        final String q = search.getText();
        ctx().run("Top-Tokens " + d.name, () -> new CtxIndexDetailDao(ctx().getSession()).top(d, p, m, t, n, q), l -> {
            if (my != topSeq || s != seq) return;
            top = l;
            fillTop();
        });
    }

    /** Gewünschter Typ, falls vorhanden; sonst Text (0), sonst der erste. null = alle Typen bleibt null. */
    private static Integer resolveType(List<TypeStat> ty, Integer want) {
        if (ty.isEmpty()) return want;
        if (want == null) return null;
        for (TypeStat s : ty) if (s.type == want) return want;
        for (TypeStat s : ty) if (s.type == 0) return 0;
        return ty.get(0).type;
    }

    private String selectedPart() {
        Object o = partBox.getSelectedItem();
        return o == null || ALL_PARTS.equals(o) ? null : (String) o;
    }

    private Metric metric() {
        Metric m = (Metric) metricBox.getSelectedItem();
        return m == null ? Metric.DOCS : m;
    }

    private int count() {
        Integer n = (Integer) countBox.getSelectedItem();
        return n == null ? 20 : n;
    }

    /** SVM-Klassifizierer haben nur das Gewicht; alle anderen Dokumente, $I-Zeilen und Größe. */
    private void setMetrics(Metric m) {
        Metric[] want = m == Metric.SCORE ? SVM_METRICS : METRICS;
        boolean same = metricBox.getItemCount() == want.length;
        for (int i = 0; same && i < want.length; i++) same = metricBox.getItemAt(i) == want[i];
        adjusting = true;
        if (!same) {
            metricBox.removeAllItems();
            for (Metric x : want) metricBox.addItem(x);
        }
        metricBox.setSelectedItem(m);
        adjusting = false;
    }

    private void chooseType(int type) {
        int i = typeValues.indexOf(type);
        if (i >= 0 && i != typeBox.getSelectedIndex()) typeBox.setSelectedIndex(i);
    }

    // ================================================================== Anzeigen

    private void clear() {
        detail = null;
        clearData(null);
        subtitle.setText("Index wählen – Doppelklick in der Übersicht oder Auswahl oben rechts");
    }

    private void clearData(String name) {
        part = null;
        types = new ArrayList<>();
        top = new ArrayList<>();
        stats = null;
        statsInfo = null;
        size = null;
        for (FStatCard c : allCards()) {
            c.setText("–");
            c.setSubtitle(name == null ? " " : "lädt …");
            c.setAccent(FTheme.TEAL);
        }
        cGarbage.setAccent(FTheme.MAGENTA);
        typesModel.clear();
        typesNote.setText(" ");
        topChart.setData(new String[0], new double[1][0], null);
        topNote.setText(" ");
        fragChart.setData(new String[0], new double[1][0], null);
        for (JLabel f : facts) f.setText("–");
        fragNote.setText(" ");
        optimizeBtn.setEnabled(false);
        measureBtn.setEnabled(name != null);
        managerBtn.setEnabled(name != null);
        if (name != null) subtitle.setText(name + " · lädt …");
    }

    private void fillHeader() {
        IndexDetail d = detail;
        List<String> s = new ArrayList<>();
        s.add(d.policy ? "Policy" : d.rawType);
        if (d.table != null) {
            s.add((d.owner == null ? "" : d.owner + ".") + d.table + (d.column == null ? "" : "." + d.column));
        }
        if (d.lexer() != null) s.add("Lexer " + d.lexer());
        if (d.sectionGroup() != null) s.add("Sektionen " + d.sectionGroup());
        if (!d.policy) s.add("Sync " + d.sync);
        if (!d.status.isEmpty()) s.add("Status " + d.status);
        if (d.isPartitioned()) s.add(d.parts.size() + " Partitionen");
        subtitle.setText(String.join("  ·  ", s));
        subtitle.setToolTipText(objectsTip(d));
        adjusting = true;
        String keepPart = part == null ? null : part.name;
        partBox.removeAllItems();
        if (d.isPartitioned()) {
            partBox.addItem(ALL_PARTS);
            for (Part p : d.parts) partBox.addItem(p.name);
            partBox.setSelectedItem(keepPart == null ? ALL_PARTS : keepPart);
        }
        partBox.setVisible(d.isPartitioned());
        adjusting = false;
        measureBtn.setEnabled(true);
        managerBtn.setEnabled(managerOpener != null);
        optimizeBtn.setEnabled(d.statsSupported() && optimizer != null);
        toolbar.revalidate();
    }

    private static String objectsTip(IndexDetail d) {
        if (d.objects.isEmpty()) return null;
        StringBuilder b = new StringBuilder("<html><b>Objekte des Index</b>");
        for (Map.Entry<String, String> e : new TreeMap<>(d.objects).entrySet()) {
            b.append("<br>").append(esc(e.getKey())).append(": ").append(esc(e.getValue()));
        }
        return b.append("</html>").toString();
    }

    private void fillCards() {
        IndexDetail d = detail;
        if (d == null) return;
        if (d.policy) {
            for (FStatCard c : allCards()) {
                c.setText("–");
                c.setSubtitle("Policy – keine Indextabellen");
            }
            return;
        }
        String scope = part == null ? "" : part.name + " · ";
        long docIds = d.docIds(part), garbage = d.garbage(part);
        long live = Math.max(0, docIds - Math.max(0, garbage));
        cDocs.setValue(live);
        cDocs.setSubtitle(scope + (garbage > 0 ? String.format(Locale.GERMANY, "+ %,d gelöscht, noch im Index", garbage)
                : garbage == 0 ? "keine gelöschten im Index" : "ohne $N-Tabelle"));

        long tokens = 0, rows = 0, textTokens = 0;
        for (TypeStat t : types) {
            tokens += t.tokens;
            rows += t.rows;
            if (t.type == 0) textTokens = t.tokens;
        }
        Kind kind = d.kind();
        cTokens.setValue(tokens);
        cTokens.setSubtitle(types.isEmpty() ? "keine Token-Tabelle"
                : String.format(Locale.GERMANY, "%d %s · %,d Text", types.size(), types.size() == 1 ? "Typ" : "Typen", textTokens));
        cRows.setValue(rows);
        boolean staged = false;
        for (IndexDetail.TokenTable t : d.tables(part)) if ("G".equals(t.suffix)) staged = true;
        if (kind == Kind.CTXCAT) {
            cRows.setSubtitle("eine Zeile je Token und Dokument");
        } else if (stats != null && stats.optimalRows >= 0) {
            cRows.setSubtitle(String.format(Locale.GERMANY, "optimal ≈ %,d (INDEX_STATS)", stats.optimalRows));
        } else {
            cRows.setSubtitle(String.format(Locale.GERMANY, "optimal ≈ %,d%s", tokens, staged ? " · mit $G" : " · eine je Token"));
        }

        if (kind == Kind.CTXCAT || types.isEmpty()) {
            cFrag.setText("–");
            cFrag.setSubtitle(kind == Kind.CTXCAT ? "bei CTXCAT ohne Bedeutung" : "keine Token-Tabelle");
            cFrag.setAccent(FTheme.TEAL);
        } else {
            boolean measured = stats != null && stats.rowFrag >= 0;
            double frag = measured ? stats.rowFrag : rows <= 0 || tokens >= rows ? 0 : 1 - (double) tokens / rows;
            cFrag.setText(IndexHealth.pct(frag));
            cFrag.setSubtitle(measured ? "Oracle-Schätzung (INDEX_STATS)" : "aus $I geschätzt");
            cFrag.setAccent(frag >= IndexHealth.FRAG_WARN ? FTheme.WARN : FTheme.TEAL);
        }

        if (garbage < 0) {
            cGarbage.setText("–");
            cGarbage.setSubtitle("ohne $N-Tabelle");
            cGarbage.setAccent(FTheme.MAGENTA);
        } else {
            double ratio = docIds <= 0 ? 0 : Math.min(1, (double) garbage / docIds);
            cGarbage.setText(IndexHealth.pct(ratio));
            String gs = stats != null && stats.garbageSize >= 0 ? " · ≈ " + small(stats.garbageSize) + " in $I" : "";
            cGarbage.setSubtitle(String.format(Locale.GERMANY, "%,d von %,d DocIDs", garbage, docIds) + gs);
            cGarbage.setAccent(ratio >= IndexHealth.GARBAGE_WARN ? FTheme.WARN : FTheme.MAGENTA);
        }

        if (size == null) {
            cSize.setText("…");
            cSize.setSubtitle("INDEX_SIZE");
        } else if (size.error != null) {
            cSize.setText("–");
            cSize.setSubtitle("INDEX_SIZE: " + size.error);
            cSize.setToolTipText(size.error);
        } else {
            cSize.setText(IndexHealth.bytes(size.total));
            long tok = size.parts[0];
            cSize.setSubtitle(scope + (size.total > 0 ? "Token-Daten " + IndexHealth.pct((double) tok / size.total) : "INDEX_SIZE")
                    + " · " + size.objects + " Objekte");
            cSize.setToolTipText(sizeTip(size));
        }
    }

    private static String sizeTip(SizeInfo s) {
        StringBuilder b = new StringBuilder("<html><b>Belegung laut INDEX_SIZE</b>");
        for (int i = 0; i < IndexHealth.SIZE_PARTS.length; i++) {
            b.append("<br>").append(IndexHealth.SIZE_PARTS[i]).append(": ").append(IndexHealth.bytes(s.parts[i]))
             .append(" <font color='#8A9AAA'>(").append(esc(IndexHealth.SIZE_PARTS_TIP[i])).append(")</font>");
        }
        return b.append("</html>").toString();
    }

    private void fillTypes() {
        List<Object[]> r = new ArrayList<>();
        long rows = 0;
        for (TypeStat t : types) {
            r.add(new Object[]{t.type, TokenTypes.name(t.type), t.tokens, t.rows, t.bytes});
            rows += t.rows;
        }
        adjusting = true;
        typesModel.setRows(r);
        typeValues.clear();
        typeBox.removeAllItems();
        typeValues.add(null);
        typeBox.addItem(ALL_TYPES);
        for (TypeStat t : types) {
            typeValues.add(t.type);
            typeBox.addItem(TokenTypes.label(t.type));
        }
        int i = typeValues.indexOf(topType);
        typeBox.setSelectedIndex(i < 0 ? 0 : i);
        adjusting = false;
        syncTypeTable();
        IndexDetail d = detail;
        List<IndexDetail.TokenTable> tables = d.tables(part);
        if (tables.isEmpty()) {
            typesNote.setText(d.policy ? "Policy – keine Indextabellen" : "Keine Token-Tabelle gefunden.");
        } else {
            typesNote.setText(sourceText(tables) + String.format(Locale.GERMANY, " · %,d Zeilen · Klick wählt den Typ oben", rows));
        }
        typesNote.setToolTipText(d.isPartitioned() ? "Bei Partitionen zählen die Tokens je Partition (wie für die Fragmentierung)" : null);
    }

    private void syncTypeTable() {
        int idx = -1;
        for (int i = 0; i < types.size(); i++) if (topType != null && types.get(i).type == topType) idx = i;
        boolean old = adjusting;
        adjusting = true;
        if (idx < 0) {
            typesTable.clearSelection();
        } else {
            int v = typesTable.convertRowIndexToView(idx);
            if (v >= 0) typesTable.getSelectionModel().setSelectionInterval(v, v);
        }
        adjusting = old;
    }

    private static String sourceText(List<IndexDetail.TokenTable> tables) {
        Set<Integer> parts = new TreeSet<>();
        boolean g = false;
        Kind kind = tables.get(0).kind;
        for (IndexDetail.TokenTable t : tables) {
            parts.add(t.part);
            if ("G".equals(t.suffix)) g = true;
        }
        String src = kind == Kind.SVM ? "$I (FEATURE_TEXT)" : kind == Kind.CTXCAT ? "$I (DR$TOKEN)" : g ? "$I und $G" : "$I";
        return "Quelle " + src + (parts.size() > 1 ? " aus " + parts.size() + " Partitionen" : "");
    }

    private void fillTop() {
        Metric m = metric();
        int n = top.size();
        String[] cats = new String[n];
        String[] tips = new String[n];
        double[][] v = new double[1][n];
        for (int i = 0; i < n; i++) {
            TokenStat t = top.get(i);
            cats[i] = topType == null ? t.text + "  (" + t.type + ")" : t.text;
            v[0][i] = m == Metric.ROWS ? t.rows : m == Metric.BYTES ? t.bytes : m == Metric.SCORE ? t.score : t.docs;
            tips[i] = m == Metric.SCORE
                    ? String.format(Locale.GERMANY, "Typ %s · Gewicht %.4f (FEATURE_SCORE)", TokenTypes.label(t.type), t.score)
                    : String.format(Locale.GERMANY, "Typ %s · %,d Dokumente · %,d $I-Zeilen · %s",
                            TokenTypes.label(t.type), t.docs, t.rows, small(t.bytes));
        }
        int mi = m.ordinal();
        topChart.setSeries(new String[]{m.label}, new Color[]{METRIC_COLORS[mi]});
        topChart.setFormat(m == Metric.BYTES ? (x -> small((long) x)) : m == Metric.SCORE ? (x -> String.format(Locale.GERMANY, "%.2f", x))
                : (x -> String.format(Locale.GERMANY, "%,d", Math.round(x))));
        String q = search.getText().trim();
        topChart.setEmptyText(q.isEmpty() ? "Keine Tokens." : "Kein Token passt zu „" + q + "“.");
        topChart.setData(cats, v, tips);
        if (detail == null) return;
        long ofType = 0;
        for (TypeStat t : types) if (topType == null || t.type == topType) ofType += t.tokens;
        String what = m == Metric.DOCS ? "Dokumente einschließlich gelöschter bis zum Optimieren"
                : m == Metric.ROWS ? "viele Zeilen je Token = fragmentiert"
                : m == Metric.SCORE ? "Gewicht der Merkmale im SVM-Modell (FEATURE_SCORE)" : "Größe von TOKEN_INFO";
        topNote.setText(String.format(Locale.GERMANY, "%d von %,d Tokens%s · %s", n, ofType,
                q.isEmpty() ? "" : " (Suche)", what));
    }

    private void fillFrag() {
        IndexDetail d = detail;
        FragStats f = stats;
        if (d == null) return;
        if (f == null) {
            estimateFacts(d);
            fragChart.setData(new String[0], new double[1][0], null);
            fragChart.setEmptyText(" ");
            fragHead.setText(d.kind() == Kind.CTXCAT ? "CTXCAT: eine $I-Zeile je Token und Dokument – keine Fragmentierung"
                    : "Am stärksten fragmentierte Tokens");
            fragNote.setText(statsInfo == null ? " " : statsInfo);
            return;
        }
        facts[0].setText(f.rowFrag < 0 ? "–" : IndexHealth.pct(f.rowFrag));
        facts[0].setForeground(f.rowFrag >= IndexHealth.FRAG_WARN ? FTheme.WARN : FTheme.TEXT);
        facts[1].setText(f.iRows < 0 ? "–" : String.format(Locale.GERMANY, "%,d / %,d", f.iRows, Math.max(0, f.optimalRows)));
        facts[2].setText(f.garbageDocids < 0 ? "–" : String.format(Locale.GERMANY, "%,d", f.garbageDocids)
                + (f.garbageSize >= 0 ? " · ≈ " + small(f.garbageSize) + " in $I" : ""));
        facts[3].setText(f.iDataSize < 0 ? "–" : small(f.iDataSize));
        facts[4].setText(f.indexedDocs < 0 ? "–" : String.format(Locale.GERMANY, "%,d indiziert · %,d DocIDs vergeben",
                f.indexedDocs, Math.max(0, f.allocatedDocids)));
        facts[5].setText(new SimpleDateFormat("HH:mm:ss").format(new Date(f.at)) + " · " + f.ms + " ms"
                + (f.part == null ? "" : " · Partition " + f.part));
        int n = Math.min(f.mostFragmented.size(), CtxIndexDetailDao.STATS_LIST_SIZE);
        List<String> cats = new ArrayList<>();
        List<Double> vals = new ArrayList<>();
        List<String> tips = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            TokenStat t = f.mostFragmented.get(i);
            if (t.frag <= 0) continue;
            String c = t.text;
            if (cats.contains(c)) c = t.text + "  (" + t.type + ")";
            cats.add(c);
            vals.add(t.frag);
            tips.add("Typ " + TokenTypes.label(t.type));
        }
        double[][] v = new double[1][vals.size()];
        for (int i = 0; i < vals.size(); i++) v[0][i] = vals.get(i);
        fragChart.setEmptyText("Kein Token mit mehr Zeilen als nötig.");
        fragChart.setData(cats.toArray(new String[0]), v, tips.toArray(new String[0]));
        fragHead.setText("Am stärksten fragmentierte Tokens (Anteil überzähliger $I-Zeilen)");
        String verdict = f.rowFrag >= IndexHealth.FRAG_WARN || (d.garbage(part) > 0
                && d.docIds(part) > 0 && (double) d.garbage(part) / d.docIds(part) >= IndexHealth.GARBAGE_WARN)
                ? "Über einer Schwelle – Optimieren im Index-Manager empfohlen"
                : "Unter den Schwellen " + IndexHealth.pct(IndexHealth.FRAG_WARN) + " / " + IndexHealth.pct(IndexHealth.GARBAGE_WARN);
        fragNote.setText("Quelle CTX_REPORT.INDEX_STATS · " + verdict);
    }

    /** Ohne INDEX_STATS: dieselben Angaben, soweit sie aus $I und $N folgen. */
    private void estimateFacts(IndexDetail d) {
        for (JLabel l : facts) {
            l.setText("–");
            l.setForeground(FTheme.TEXT);
        }
        if (d.policy || types.isEmpty()) return;
        long tokens = 0, rows = 0, bytes = 0;
        for (TypeStat t : types) {
            tokens += t.tokens;
            rows += t.rows;
            bytes += t.bytes;
        }
        long docIds = d.docIds(part), garbage = d.garbage(part);
        if (d.kind() == Kind.CTXCAT) {
            facts[1].setText(String.format(Locale.GERMANY, "%,d – eine je Token und Dokument", rows));
        } else {
            double frag = rows <= 0 || tokens >= rows ? 0 : 1 - (double) tokens / rows;
            facts[0].setText(IndexHealth.pct(frag) + " (aus $I)");
            facts[0].setForeground(frag >= IndexHealth.FRAG_WARN ? FTheme.WARN : FTheme.TEXT);
            facts[1].setText(String.format(Locale.GERMANY, "%,d / %,d (eine Zeile je Token)", rows, tokens));
        }
        if (garbage >= 0) facts[2].setText(String.format(Locale.GERMANY, "%,d (aus $N)", garbage));
        facts[3].setText(d.kind() == Kind.SVM ? "– (SVM-Merkmale ohne Positionen)" : small(bytes) + " (Summe TOKEN_INFO)");
        facts[4].setText(String.format(Locale.GERMANY, "%,d lebend · %,d DocIDs vergeben", Math.max(0, docIds - Math.max(0, garbage)), docIds));
        facts[5].setText("nicht gemessen – Werte aus den DR$-Tabellen");
    }

    // ================================================================== Sitzung

    public void sessionChanged(CtxSession s) {
        seq++;
        topSeq++;
        wanted = null;
        adjusting = true;
        indexBox.removeAllItems();
        partBox.removeAllItems();
        partBox.setVisible(false);
        adjusting = false;
        clear();
        if (s == null) subtitle.setText("nicht verbunden");
    }

    // ================================================================== Hilfen

    /** Bytes: unter 1 KB als Bytes, sonst wie in der Übersicht. */
    static String small(long b) {
        if (b < 0) return "–";
        if (b < 1024) return String.format(Locale.GERMANY, "%,d Bytes", b);
        return IndexHealth.bytes(b);
    }

    private static String firstLine(String m) {
        if (m == null) return "";
        int nl = m.indexOf('\n');
        return (nl < 0 ? m : m.substring(0, nl)).trim();
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ================================================================== Renderer

    /** Zahl rechtsbündig mit Tausenderpunkt; optional als Bytes. */
    private static final class NumRenderer extends FTableStyler.StripeRenderer {
        private final boolean bytes;

        NumRenderer(boolean bytes) {
            new FTableStyler().super(SwingConstants.RIGHT);
            this.bytes = bytes;
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            long v = value instanceof Number ? ((Number) value).longValue() : -1;
            String s = bytes ? small(v) : v < 0 ? "–" : String.format(Locale.GERMANY, "%,d", v);
            return super.getTableCellRendererComponent(t, s, sel, focus, row, col);
        }
    }

    /** Name des Typs mit Erklärung im Tooltip. */
    private final class TypeNameRenderer extends FTableStyler.StripeRenderer {

        TypeNameRenderer() {
            new FTableStyler().super(SwingConstants.LEFT);
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, value, sel, focus, row, col);
            int m = t.convertRowIndexToModel(row);
            l.setToolTipText(m < types.size() ? TokenTypes.describe(types.get(m).type, detail) : null);
            return l;
        }
    }
}
