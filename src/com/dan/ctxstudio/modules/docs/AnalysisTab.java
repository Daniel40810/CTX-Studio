package com.dan.ctxstudio.modules.docs;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxAnalysisDao;
import com.dan.ctxstudio.dal.CtxAnalysisDao.Kind;
import com.dan.ctxstudio.dal.CtxPreferenceDao;
import com.dan.ctxstudio.dal.CtxSentimentDao;
import com.dan.ctxstudio.model.SentimentClassifier;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.StringReader;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Reiter „Analyse“ (Stufe D2): Sprache, Stämme, Nominalphrasen und Wortarten (CTX_DOC.POLICY_*, AUTO_LEXER),
 * Entitäten (CTX_ENTITY.EXTRACT) und Stimmung (CTX_DOC.SENTIMENT_AGGREGATE) – für das gewählte Dokument
 * oder einen eigenen Text. Fundstellen lassen sich per Doppelklick im Reiter Text zeigen.
 */
final class AnalysisTab extends DocTab {

    private enum View {
        LANG("Sprache", Kind.LANGUAGES), STEMS("Stämme", Kind.STEMS), NP("Nominalphrasen", Kind.NOUN_PHRASES),
        POS("Wortarten", Kind.PART_OF_SPEECH), ENT("Entitäten", null), SENT("Sentiment", null);

        final String label;
        final Kind kind;

        View(String label, Kind kind) {
            this.label = label;
            this.kind = kind;
        }

        @Override public String toString() { return label; }
    }

    private static final String TEMP = "temporär (AUTO_LEXER)";
    private static final String AUTO = "automatisch";
    private static final String STANDARD = "Standard-Klassifizierer";
    /** Die temporäre AUTO_LEXER-Policy hat in dieser Sitzung schon einmal geantwortet (Lexikon geladen). */
    private boolean tempWarm;
    private static final int MAX_RENDER = 60_000;

    private static final String SRC_DOC = "Dokument";
    private static final String SRC_OWN = "eigener Text";
    private final FComboBox<String> source = new FComboBox<>(new String[]{SRC_DOC, SRC_OWN});
    private final FComboBox<View> viewCombo = new FComboBox<>(View.values());
    private final FComboBox<String> policy = new FComboBox<>();
    private final FComboBox<String> language = new FComboBox<>();
    private final FButton run = new FButton("Analysieren", FGlyph.PLAY, FButtonVariant.PRIMARY);
    private final FCheckBox disambiguate = new FCheckBox("eindeutige Tags");
    private final FComboBox<String> extractPolicy = new FComboBox<>();
    private final FTextField entityTypes = new FTextField("", 9);
    private final FComboBox<String> classifier = new FComboBox<>();
    private final FTextField topics = new FTextField("", 16);
    private final JPanel options = new JPanel(new DocView.WrapLayout(FlowLayout.LEFT, 6, 2));
    private final JLabel info = FLabel.dim("");
    private final JTextArea input = DocView.textArea(false);
    private final JPanel inputWrap = new JPanel(new BorderLayout(0, 4));
    private final FRowTableModel model = new FRowTableModel("Sprache", "Score");
    private final FTable table = new FTable(model);
    private final JEditorPane colored = DocView.htmlPane();
    private final JEditorPane message = DocView.htmlPane();
    private final CardLayout resultCards = new CardLayout();
    private final JPanel results = new JPanel(resultCards);
    private final FSplitPane split;
    private final JScrollPane tableScroll;
    private final JPanel tableCard = new JPanel(new BorderLayout());
    /** Fundstelle je Tabellenzeile (Modellindex): {Offset 1-basiert, Länge}, sonst null. */
    private final List<long[]> spans = new ArrayList<>();
    private View mode = View.LANG;
    private boolean listsLoaded;
    private int runCount;
    private int ownSeq;

    AnalysisTab(DocumentsModule host) {
        super(host);
        source.setToolTipText("Dokument: Klartext des gewählten Dokuments (wie Reiter Text) · eigener Text: Eingabefeld");
        source.addActionListener(e -> sourceChanged());
        viewCombo.setToolTipText("Ansicht: was analysiert wird");
        viewCombo.addActionListener(e -> viewChanged((View) viewCombo.getSelectedItem()));
        policy.addItem(TEMP);
        policy.setToolTipText("Die Analysefunktionen brauchen eine Policy mit AUTO_LEXER – ohne eigene nutzt das Studio eine temporäre, "
                + "die bis zum Trennen bleibt (der erste Aufruf lädt das Lexikon, danach geht es schnell)");
        language.addItem(AUTO);
        language.setToolTipText("Sprache (language-Parameter); automatisch = Erkennung durch den AUTO_LEXER (bei Entitäten: ENGLISH)");
        viewCombo.setPreferredSize(new Dimension(160, 34));
        source.setPreferredSize(new Dimension(148, 34));
        policy.setPreferredSize(new Dimension(166, 34));
        language.setPreferredSize(new Dimension(150, 34));
        run.setToolTipText("Analyse (neu) ausführen");
        run.addActionListener(e -> {
            runCount++;
            host.refreshTab(this);
        });
        JPanel row1 = new JPanel(new DocView.WrapLayout(FlowLayout.LEFT, 6, 2));
        row1.setOpaque(false);
        row1.add(viewCombo);
        row1.add(source);
        row1.add(run);

        disambiguate.setSelected(true);
        disambiguate.setOpaque(false);
        disambiguate.setToolTipText("disambiguate_tags: je Wort nur die wahrscheinlichste Wortart");
        disambiguate.addActionListener(e -> host.refreshTab(this));
        entityTypes.setPlaceholder("Typen, z. B. city, datum");
        entityTypes.setToolTipText("entity_type_list: nur diese Typen (leer = alle)");
        entityTypes.addActionListener(e -> host.refreshTab(this));
        extractPolicy.addActionListener(e -> { if (listsLoaded) host.refreshTab(this); });
        classifier.addItem(STANDARD);
        classifier.setToolTipText("Standard braucht einen Index mit AUTO_LEXER und rechnet in der erkannten Sprache des Dokuments; "
                + "trainierte Klassifizierer (CTX_CLS.SA_TRAIN_MODEL, Modul Textanalyse) werten jeden Index aus");
        classifier.addActionListener(e -> { if (listsLoaded) host.refreshTab(this); });
        topics.setPlaceholder("Themen mit Komma, leer = Gesamt");
        topics.setToolTipText("topic: Stimmung rund um diese Begriffe; mehrere durch Komma getrennt");
        topics.addActionListener(e -> host.refreshTab(this));
        policy.addActionListener(e -> { if (listsLoaded) host.refreshTab(this); });
        language.addActionListener(e -> { if (listsLoaded) host.refreshTab(this); });

        options.setOpaque(false);
        extractPolicy.setPreferredSize(new Dimension(178, 34));
        extractPolicy.setToolTipText("Extraktions-Policy (CTX_USER_EXTRACT_POLICIES)");
        classifier.setPreferredSize(new Dimension(178, 34));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        for (JComponent c : new JComponent[]{row1, options}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            top.add(c);
        }
        info.setAlignmentX(Component.LEFT_ALIGNMENT);
        info.setBorder(new EmptyBorder(4, 4, 0, 0));
        top.add(info);
        view.add(top, BorderLayout.NORTH);

        input.setEditable(true);
        input.setText("Der Leuchtturm Westerhever steht auf einer Warft in der Salzwiese von Eiderstedt. "
                + "Am 12.05.2025 meldete die MS Seefalke bei Windstärke 9 schweren Seegang vor Husum.");
        JScrollPane isp = new FScrollPane(input);
        isp.setPreferredSize(new Dimension(300, 90));
        inputWrap.setOpaque(false);
        inputWrap.add(FLabel.caption("Eigener Text"), BorderLayout.NORTH);
        inputWrap.add(isp, BorderLayout.CENTER);
        inputWrap.setVisible(false);

        table.setToolTipText("Doppelklick zeigt die Stelle im Reiter Text (bei Quelle Dokument)");
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() != 2 || own()) return;
                int r = table.getSelectedModelRow();
                if (r >= 0 && r < spans.size() && spans.get(r) != null) host.showInText(spans.get(r)[0], spans.get(r)[1]);
            }
        });
        tableScroll = table.wrap();
        split = new FSplitPane(JSplitPane.VERTICAL_SPLIT, new FScrollPane(colored), new JPanel());
        split.setResizeWeight(0.45);
        split.setInitialRatio(0.45);
        tableCard.setOpaque(false);
        tableCard.add(tableScroll, BorderLayout.CENTER);
        results.setOpaque(false);
        results.add(tableCard, "table");
        results.add(split, "both");
        results.add(new FScrollPane(message), "msg");
        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setOpaque(false);
        center.add(inputWrap, BorderLayout.NORTH);
        center.add(results, BorderLayout.CENTER);
        view.add(center, BorderLayout.CENTER);
        updateOptions();
    }

    private boolean own() {
        return SRC_OWN.equals(source.getSelectedItem());
    }

    @Override String title() { return "Analyse"; }

    @Override boolean worksWithoutDocument() { return own(); }

    @Override
    String loadKey(DocRequest r) {
        String base = mode + "|" + policy.getSelectedItem() + "|" + language.getSelectedItem() + "|" + disambiguate.isSelected()
                + "|" + extractPolicy.getSelectedItem() + "|" + entityTypes.getText() + "|" + classifier.getSelectedItem() + "|" + topics.getText();
        if (own()) return "OWN|" + runCount + "|" + base;
        return r.index() + "|" + r.rowid() + "|" + runCount + "|" + base;
    }

    /** Neue Sitzung: Auswahllisten neu laden. */
    void sessionReset() {
        listsLoaded = false;
        tempWarm = false;
        while (policy.getItemCount() > 1) policy.removeItemAt(1);
        extractPolicy.removeAllItems();
        while (classifier.getItemCount() > 1) classifier.removeItemAt(1);
        while (language.getItemCount() > 1) language.removeItemAt(1);
    }

    private void loadLists(Runnable then) {
        if (listsLoaded || !StudioContext.get().isConnected()) {
            then.run();
            return;
        }
        listsLoaded = true;
        host.runFree(this, "Listen für die Analyse", () -> {
            CtxAnalysisDao d = new CtxAnalysisDao(StudioContext.get().getSession());
            List<List<String>> l = new ArrayList<>();
            l.add(d.autoLexerPolicies());
            l.add(d.extractPolicies());
            List<String> ks = new ArrayList<>();
            for (SentimentClassifier k : new CtxSentimentDao(StudioContext.get().getSession()).classifiers()) ks.add(k.name);
            l.add(ks);
            l.add(new CtxPreferenceDao(StudioContext.get().getSession()).languages());
            return l;
        }, l -> {
            boolean was = listsLoaded;
            listsLoaded = false; // Auswahl-Ereignisse beim Füllen nicht als Änderung werten
            for (String p : l.get(0)) policy.addItem(p);
            for (String p : l.get(1)) extractPolicy.addItem(p);
            for (String p : l.get(2)) classifier.addItem(p);
            List<String> langs = new ArrayList<>(l.get(3));
            for (String first : new String[]{"ENGLISH", "GERMAN"}) {
                if (langs.remove(first)) langs.add(0, first);
            }
            for (String s : langs) language.addItem(s);
            listsLoaded = was;
            then.run();
        });
    }

    private void sourceChanged() {
        inputWrap.setVisible(own());
        view.revalidate();
        host.refreshTab(this);
    }

    private void viewChanged(View v) {
        mode = v;
        updateOptions();
        host.refreshTab(this);
    }

    /** Zweite Zeile: nur die Einstellungen, die zur Ansicht gehören. */
    private void updateOptions() {
        options.removeAll();
        switch (mode) {
            case LANG:
                options.add(policy);
                break;
            case STEMS:
            case NP:
                options.add(policy);
                options.add(language);
                break;
            case POS:
                options.add(policy);
                options.add(language);
                options.add(disambiguate);
                break;
            case ENT:
                options.add(extractPolicy);
                options.add(language);
                options.add(entityTypes);
                break;
            default:
                options.add(classifier);
                options.add(topics);
                break;
        }
        options.revalidate();
        options.repaint();
    }

    private String policyName() {
        Object p = policy.getSelectedItem();
        return p == null || TEMP.equals(p) ? null : p.toString();
    }

    private String languageName() {
        Object l = language.getSelectedItem();
        return l == null || AUTO.equals(l) ? null : l.toString();
    }

    private String classifierName() {
        Object k = classifier.getSelectedItem();
        return k == null || STANDARD.equals(k) ? null : k.toString();
    }

    private List<String> topicList() {
        List<String> l = new ArrayList<>();
        for (String t : topics.getText().split(",")) if (!t.trim().isEmpty()) l.add(t.trim());
        return l;
    }

    @Override
    String script(DocRequest r) {
        boolean own = own();
        if (mode == View.SENT) {
            if (own || r == null) return "-- Sentiment braucht ein Dokument eines Index (CTX_DOC.SENTIMENT_AGGREGATE kennt keinen freien Text).";
            String cls = classifierName();
            return CtxSentimentDao.docScript(r.index(), r.rowid(), topicList(),
                    cls == null ? SentimentClassifier.STANDARD : new SentimentClassifier(cls));
        }
        String src = own ? CtxAnalysisDao.literalSource(input.getText()) : CtxAnalysisDao.documentSource(r.index(), r.rowid());
        if (mode == View.ENT) {
            Object ep = extractPolicy.getSelectedItem();
            return CtxAnalysisDao.extractScript(ep == null ? "?" : ep.toString(), src, extractLanguage(), entityTypes.getText());
        }
        return CtxAnalysisDao.analyseScript(mode.kind, policyName(), src, languageName(), disambiguate.isSelected());
    }

    private String extractLanguage() {
        String l = languageName();
        return l == null ? "ENGLISH" : l;
    }

    @Override
    void load(DocRequest r) {
        final boolean own = own();
        if (own && runCount == 0) {
            showMessage("Text oben eingeben und auf „Analysieren“ klicken.");
            return;
        }
        if (!StudioContext.get().isConnected()) {
            showMessage("Bitte zuerst verbinden.");
            return;
        }
        loadLists(() -> start(r, own));
    }

    private void start(DocRequest r, boolean own) {
        final View v = mode;
        if (v == View.SENT) {
            if (own) {
                showMessage("Sentiment braucht ein Dokument eines Index – CTX_DOC.SENTIMENT_AGGREGATE kennt keinen freien Text. Quelle „Dokument“ wählen.");
                return;
            }
            sentiment(r);
            return;
        }
        if (v == View.ENT && extractPolicy.getItemCount() == 0) {
            showMessage("Keine Extraktions-Policy im Schema (CTX_USER_EXTRACT_POLICIES). Anlegen und Regeln pflegen: Modul Textanalyse.");
            return;
        }
        final String ownText = own ? input.getText() : null;
        final String pol = policyName();
        final String lang = languageName();
        final boolean dis = disambiguate.isSelected();
        final Object ep = extractPolicy.getSelectedItem();
        final String types = entityTypes.getText();
        final String extractLang = extractLanguage();
        final int my = ++ownSeq;
        info.setText(pol == null && v != View.ENT && !tempWarm ? "lädt … (beim ersten Aufruf lädt der automatische Lexer seine Wörterbücher "
                + "– einige Sekunden)" : "lädt …");
        java.util.concurrent.Callable<Object[]> task = () -> {
            String text = ownText;
            if (text == null) {
                text = host.cachedPlain(r);
                if (text == null) {
                    text = host.dao().filter(r.index(), r.rowid(), true);
                    host.cachePlain(r, text);
                }
            }
            if (text == null || text.trim().isEmpty()) return new Object[]{text, null};
            CtxAnalysisDao d = new CtxAnalysisDao(StudioContext.get().getSession());
            if (v == View.ENT) return new Object[]{text, d.extract(ep.toString(), text, extractLang, types)};
            return new Object[]{text, d.analyse(v.kind, pol, text, lang, dis)};
        };
        java.util.function.Consumer<Object[]> ok = res -> {
            if (my != ownSeq || v != mode) return;
            String text = (String) res[0];
            if (res[1] == null) {
                showMessage("Kein Text – der Filter liefert für dieses Dokument nichts.");
                return;
            }
            if (v == View.ENT) showEntities(text, (String) res[1]);
            else {
                if (pol == null) tempWarm = true;
                showAnalysis(v, text, castRows(res[1]));
            }
        };
        if (own || r == null) host.runFree(this, v.label, task, ok);
        else host.run(this, r, v.label, task, ok);
    }

    @SuppressWarnings("unchecked")
    private static List<Object[]> castRows(Object o) {
        return (List<Object[]>) o;
    }

    // ================================================================== Ausgabe

    private void showAnalysis(View v, String text, List<Object[]> rows) {
        info.setForeground(FTheme.TEXT_DIM);
        List<Object[]> data = new ArrayList<>();
        spans.clear();
        switch (v) {
            case LANG: {
                model.setColumns("Sprache", "Score");
                model.types(String.class, Double.class);
                rows.sort((a, b) -> Double.compare(b[1] == null ? 0 : (Double) b[1], a[1] == null ? 0 : (Double) a[1]));
                for (Object[] x : rows) {
                    data.add(new Object[]{cap(String.valueOf(x[0])), x[1]});
                    spans.add(null);
                }
                model.setRows(data);
                table.getColumnModel().getColumn(1).setCellRenderer(new FScoreBarRenderer(100));
                table.getColumnModel().getColumn(0).setPreferredWidth(160);
                table.getColumnModel().getColumn(1).setPreferredWidth(360);
                showTableOnly();
                info.setText(rows.isEmpty() ? "Keine Sprache erkannt." : "Wahrscheinlichste Sprache: " + cap(String.valueOf(rows.get(0)[0]))
                        + "  ·  " + rows.size() + " Sprachen bewertet (CTX_DOC.POLICY_LANGUAGES)");
                break;
            }
            case STEMS: {
                model.setColumns("Wort", "Stämme", "Offset", "Länge");
                model.types(String.class, String.class, Long.class, Long.class);
                int multi = 0;
                for (Object[] x : rows) {
                    data.add(x);
                    spans.add(span(x[2], x[3]));
                    if (String.valueOf(x[1]).contains("|")) multi++;
                }
                model.setRows(data);
                widths(180, 260, 70, 60);
                showTableOnly();
                info.setText(rows.size() + " Wörter  ·  " + multi + " mit mehreren möglichen Stämmen  ·  Doppelklick zeigt die Stelle");
                break;
            }
            case NP: {
                model.setColumns("Nominalphrase", "Wortarten", "Offset", "Länge");
                model.types(String.class, String.class, Long.class, Long.class);
                List<List<Object[]>> phrases = new ArrayList<>();
                for (Object[] x : rows) {
                    if (phrases.isEmpty() || Boolean.TRUE.equals(x[4])) phrases.add(new ArrayList<>());
                    phrases.get(phrases.size() - 1).add(x);
                }
                for (List<Object[]> ph : phrases) {
                    Object[] first = ph.get(0), last = ph.get(ph.size() - 1);
                    long a = first[2] == null ? 0 : (Long) first[2];
                    long e = last[2] == null ? a : (Long) last[2] + (last[3] == null ? 0 : (Long) last[3]);
                    StringBuilder words = new StringBuilder(), tags = new StringBuilder();
                    for (Object[] w : ph) {
                        words.append(words.length() == 0 ? "" : " ").append(w[0]);
                        tags.append(tags.length() == 0 ? "" : " ").append(w[1]);
                    }
                    String phrase = a > 0 && e > a && e - 1 <= text.length() ? DocView.collapse(text.substring((int) a - 1, (int) e - 1)) : words.toString();
                    data.add(new Object[]{phrase, tags.toString(), a, e - a});
                    spans.add(new long[]{a, e - a});
                }
                model.setRows(data);
                widths(260, 180, 70, 60);
                showTableOnly();
                info.setText(phrases.size() + " Nominalphrasen aus " + rows.size() + " Wörtern  ·  Doppelklick zeigt die Stelle");
                break;
            }
            default: {
                model.setColumns("Wort", "Wortart", "Offset", "Länge", "Lexikon");
                model.types(String.class, String.class, Long.class, Long.class, String.class);
                Map<String, Integer> counts = new TreeMap<>();
                List<int[]> marks = new ArrayList<>();
                List<String> classes = new ArrayList<>();
                for (Object[] x : rows) {
                    String tags = String.valueOf(x[1]);
                    data.add(new Object[]{x[0], tags, x[2], x[3], Boolean.TRUE.equals(x[4]) ? "ja" : "–"});
                    spans.add(span(x[2], x[3]));
                    String main = tags.split(",")[0].trim();
                    counts.merge(main, 1, Integer::sum);
                    if (x[2] != null && x[3] != null) {
                        marks.add(new int[]{(int) (long) (Long) x[2] - 1, (int) (long) (Long) x[2] - 1 + (int) (long) (Long) x[3]});
                        classes.add(main);
                    }
                }
                model.setRows(data);
                widths(180, 120, 70, 60, 60);
                StringBuilder legend = new StringBuilder();
                for (Map.Entry<String, Integer> c : counts.entrySet()) {
                    if (c.getKey().equalsIgnoreCase("Punct")) continue;
                    legend.append("<span style='").append(posStyle(c.getKey())).append("'>&nbsp;").append(DocView.esc(c.getKey()))
                          .append("&nbsp;</span> ").append(c.getValue()).append("&nbsp;&nbsp; ");
                }
                List<String> styles = new ArrayList<>();
                for (String c : classes) styles.add(posStyle(c));
                showColored(text, marks, styles, legend.toString());
                info.setText(rows.size() + " Wörter mit Wortart (CTX_DOC.POLICY_PART_OF_SPEECH)  ·  Doppelklick zeigt die Stelle");
                break;
            }
        }
    }

    private void showEntities(String text, String xml) {
        info.setForeground(FTheme.TEXT_DIM);
        spans.clear();
        model.setColumns("Typ", "Text", "Offset", "Länge", "Quelle");
        model.types(String.class, String.class, Long.class, Long.class, String.class);
        List<Object[]> data = new ArrayList<>();
        List<int[]> marks = new ArrayList<>();
        List<String> styles = new ArrayList<>();
        Map<String, String> typeStyle = new LinkedHashMap<>();
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setExpandEntityReferences(false);
            org.w3c.dom.Document d = f.newDocumentBuilder().parse(new InputSource(new StringReader(xml == null || xml.trim().isEmpty() ? "<entities/>" : xml)));
            NodeList nl = d.getElementsByTagName("entity");
            for (int i = 0; i < nl.getLength(); i++) {
                Element e = (Element) nl.item(i);
                long off0 = parseLong(e.getAttribute("offset"));
                // length zählt Bytes (UTF-8), offset Zeichen – die Länge des gefundenen Texts passt zum Offset
                String found = child(e, "text");
                long len = found.isEmpty() ? parseLong(e.getAttribute("length")) : found.length();
                String type = child(e, "type");
                String src = e.getAttribute("source") + (e.getAttribute("ruleid").isEmpty() ? "" : " #" + e.getAttribute("ruleid"));
                data.add(new Object[]{type, child(e, "text"), off0 + 1, len, src});
                spans.add(new long[]{off0 + 1, len});
                String st = typeStyle.computeIfAbsent(type, k -> ENTITY_STYLES[typeStyle.size() % ENTITY_STYLES.length]);
                marks.add(new int[]{(int) off0, (int) (off0 + len)});
                styles.add(st);
            }
        } catch (Exception ex) {
            showMessage("Ergebnis-XML nicht lesbar: " + ex.getMessage());
            return;
        }
        model.setRows(data);
        widths(140, 220, 70, 60, 150);
        StringBuilder legend = new StringBuilder();
        for (Map.Entry<String, String> t : typeStyle.entrySet()) {
            legend.append("<span style='").append(t.getValue()).append("'>&nbsp;").append(DocView.esc(t.getKey())).append("&nbsp;</span>&nbsp;&nbsp; ");
        }
        if (data.isEmpty()) {
            showTableOnly();
            info.setText("Keine Entitäten gefunden  ·  Offsets in der Tabelle 1-basiert (EXTRACT liefert 0-basiert)");
            return;
        }
        showColored(text, marks, styles, legend.toString());
        info.setText(data.size() + " Entitäten (CTX_ENTITY.EXTRACT, Sprache " + extractLanguage() + ")  ·  Doppelklick zeigt die Stelle");
    }

    private void sentiment(DocRequest r) {
        final List<String> ts = topicList();
        final String cls = classifierName();
        info.setText("lädt …");
        host.run(this, r, "Sentiment", () -> {
            List<String> topics = new ArrayList<>();
            if (ts.isEmpty()) topics.add(null);
            topics.addAll(ts);
            CtxSentimentDao d = new CtxSentimentDao(StudioContext.get().getSession());
            CtxSentimentDao.Scored x = d.score(r.index(), Collections.singletonList(r.rowid()), topics,
                    cls == null ? SentimentClassifier.STANDARD : new SentimentClassifier(cls), null).get(0);
            return new Object[]{topics, x};
        }, res -> {
            @SuppressWarnings("unchecked") List<String> topics = (List<String>) res[0];
            CtxSentimentDao.Scored x = (CtxSentimentDao.Scored) res[1];
            spans.clear();
            model.setColumns("Thema", "Stimmung", "Einordnung");
            model.types(String.class, Double.class, String.class);
            List<Object[]> data = new ArrayList<>();
            String firstError = null;
            for (int j = 0; j < topics.size(); j++) {
                Double v = x.scores[j];
                if (v == null && firstError == null) firstError = x.errors[j];
                data.add(new Object[]{topics.get(j) == null ? "Gesamt" : topics.get(j), v,
                        v == null ? "Fehler" : v <= -10 ? "eher negativ" : v >= 10 ? "eher positiv" : "neutral"});
                spans.add(null);
            }
            model.setRows(data);
            table.getColumnModel().getColumn(1).setCellRenderer(new FSentimentBarRenderer());
            widths(180, 320, 120);
            showTableOnly();
            StringBuilder t = new StringBuilder("Skala −100 (negativ) … +100 (positiv)  ·  ");
            if (cls != null) t.append("Klassifizierer ").append(cls);
            else {
                t.append("Standard-Klassifizierer, bewertet als ").append(x.used == null ? "?" : x.used);
                if (x.detected == null) t.append(" (Sprache nicht erkannt)");
                else if (!x.languageChecked()) t.append(" (Festlegen für diese Sprache nicht geprüft)");
            }
            if (firstError != null) t.append("  ·  Fehler: ").append(firstError);
            info.setText(t.toString());
            info.setToolTipText(cls != null ? null : "<html>Die Sitzung legt sich bei fast jeder AUTO_LEXER-Aktion auf die aktuelle NLS_LANGUAGE fest –<br>"
                    + "danach rechnet jede Gesamtbewertung in dieser Sprache. Deshalb erkennt das Studio die Sprache des Dokuments<br>"
                    + "(POLICY_LANGUAGES) und legt sie vor dem Bewerten gezielt fest; NLS steht danach wieder wie vorher.</html>");
            info.setForeground(firstError != null || (cls == null && !x.languageChecked()) ? FTheme.WARN : FTheme.TEXT_DIM);
        });
    }

    @Override
    void failed(Throwable t) {
        String m = t.getMessage() == null ? "" : t.getMessage();
        if (mode == View.SENT && (t instanceof CtxSentimentDao.LexerProblem || m.contains("DRG-11155"))) {
            invalidate();
            showMessage(t instanceof CtxSentimentDao.LexerProblem ? m
                    : "Der Standard-Klassifizierer für Sentiment braucht einen Index mit AUTO_LEXER (DRG-11155). Möglich sind ein Index mit "
                    + "AUTO_LEXER oder ein trainierter Klassifizierer – der wertet jeden Index aus.");
            return;
        }
        super.failed(t);
    }

    // ================================================================== Bausteine

    private static final String[] ENTITY_STYLES = {
        "background:#00B5AD;color:#0B0F14", "background:#CC0066;color:#FFFFFF", "background:#F0A030;color:#0B0F14",
        "background:#B294FF;color:#0B0F14", "background:#4AA8FF;color:#0B0F14", "background:#2ECC8F;color:#0B0F14"
    };

    private static String posStyle(String tag) {
        String t = tag.toUpperCase(Locale.ROOT);
        if (t.startsWith("NUM")) return "background:#4AA8FF;color:#0B0F14";
        if (t.startsWith("N")) return "background:#00B5AD;color:#0B0F14";
        if (t.startsWith("V") || t.startsWith("AUX")) return "background:#CC0066;color:#FFFFFF";
        if (t.startsWith("ADJ")) return "background:#F0A030;color:#0B0F14";
        if (t.startsWith("ADV")) return "background:#B294FF;color:#0B0F14";
        if (t.startsWith("PRO") || t.startsWith("DET") || t.startsWith("ART")) return "color:#8A9AAA";
        if (t.startsWith("PUNCT")) return "";
        return "color:#F0C674";
    }

    /** Text mit farbig hinterlegten Bereichen (0-basierte Offsets im Rohtext) über der Tabelle zeigen. */
    private void showColored(String text, List<int[]> marks, List<String> styles, String legend) {
        String t = text.length() > MAX_RENDER ? text.substring(0, MAX_RENDER) : text;
        Integer[] order = new Integer[marks.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        Arrays.sort(order, Comparator.comparingInt(i -> marks.get(i)[0]));
        StringBuilder b = new StringBuilder("<p class='dim' style='font-size:10px'>").append(legend).append("</p><div style='font-size:13px'>");
        int pos = 0;
        for (Integer i : order) {
            int a = Math.max(pos, Math.min(t.length(), marks.get(i)[0]));
            int e = Math.max(a, Math.min(t.length(), marks.get(i)[1]));
            if (a >= t.length()) break;
            b.append(htmlText(t.substring(pos, a)));
            String st = styles.get(i);
            if (st.isEmpty()) b.append(htmlText(t.substring(a, e)));
            else b.append("<span style='").append(st).append("'>").append(htmlText(t.substring(a, e))).append("</span>");
            pos = e;
        }
        b.append(htmlText(t.substring(pos)));
        if (t.length() < text.length()) b.append("<p class='dim'>… gekürzt (").append(String.format("%,d", text.length())).append(" Zeichen)</p>");
        b.append("</div>");
        colored.setText(DocView.html(b.toString()));
        colored.setCaretPosition(0);
        split.setBottomComponent(tableScroll);
        resultCards.show(results, "both");
    }

    /** Tabelle allein zeigen (sie wird zwischen Einzelansicht und Split umgehängt). */
    private void showTableOnly() {
        tableCard.add(tableScroll, BorderLayout.CENTER);
        tableCard.revalidate();
        resultCards.show(results, "table");
    }

    private static String htmlText(String s) {
        return DocView.esc(s.replace("\r", "")).replace("\n", "<br>");
    }

    private void widths(int... w) {
        for (int i = 0; i < w.length && i < table.getColumnCount(); i++) table.getColumnModel().getColumn(i).setPreferredWidth(w[i]);
    }

    private static long[] span(Object off, Object len) {
        return off == null || len == null ? null : new long[]{(Long) off, (Long) len};
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String child(Element e, String tag) {
        NodeList nl = e.getElementsByTagName(tag);
        return nl.getLength() == 0 ? "" : nl.item(0).getTextContent();
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    @Override
    void showMessage(String msg) {
        info.setForeground(FTheme.TEXT_DIM);
        model.clear();
        spans.clear();
        info.setText("");
        message.setText(DocView.message(msg));
        resultCards.show(results, "msg");
    }
}
