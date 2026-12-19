package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.app.DocumentOpener;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.dal.CtxSentimentDao;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.SentimentClassifier;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Sentiment-Test: Dokumente einer Quelle mit dem gewählten Klassifizierer bewerten. Beim Standard-Klassifizierer
 * erkennt das Studio die Sprache je Dokument und legt sie je Sprachgruppe fest (siehe {@link CtxSentimentDao}); die
 * Spalte „bewertet als“ zeigt, in welcher Sprache gerechnet wurde.
 */
final class SentimentTestTab extends SentimentTab {

    private static final Integer[] COUNTS = {25, 50, 100, 250, 500};
    private static final Integer[] BANDS = {0, 5, 10, 20, 30};

    private final FComboBox<CtxClassifyDao.Source> source = new FComboBox<>();
    private final FComboBox<Integer> count = new FComboBox<>(COUNTS);
    private final FTextField filter = new FTextField("", 20);
    private final FTextField topic = new FTextField("", 12);
    private final FComboBox<Integer> band = new FComboBox<>(BANDS);
    private final FButton runBtn = new FButton("Bewerten", FGlyph.PLAY, FButtonVariant.PRIMARY);
    private final JLabel hint = FLabel.dim(" ");
    private final JLabel summary = FLabel.dim(" ");
    private final FRowTableModel model = new FRowTableModel("Schlüssel", "Vorschau", "bewertet als", "Stimmung", "Einordnung")
            .types(String.class, String.class, String.class, Double.class, String.class);
    private final FTable table = new FTable(model);

    private List<CtxSentimentDao.Doc> docs = new ArrayList<>();
    private List<CtxSentimentDao.Scored> scored = new ArrayList<>();
    private String shownIndex, shownTopic, shownClassifier;
    private long shownMillis;
    private boolean adjusting, running;
    private int seq;

    SentimentTestTab(Host host) {
        super(host);

        source.setToolTipText("Quelle: Index mit Basistabelle – bewertet werden Dokumente dieser Tabelle");
        source.addActionListener(e -> { if (!adjusting) settingsChanged(); });
        count.setSelectedItem(50);
        count.setToolTipText("Höchstens so viele Dokumente (nach Schlüssel sortiert)");
        count.addActionListener(e -> { if (!adjusting) host.scriptChanged(); });
        filter.setPlaceholder("Filter auf Alias d, z. B. d.sprache = 'en'");
        filter.setToolTipText("WHERE-Bedingung auf die Basistabelle (Alias d) – leer = alle");
        filter.addActionListener(e -> run());
        topic.setPlaceholder("Thema, leer = Gesamt");
        topic.setToolTipText("topic: Stimmung rund um diesen Begriff – kommt er im Dokument nicht vor, ist der Wert 0");
        topic.addActionListener(e -> run());
        band.setSelectedItem(10);
        band.setToolTipText("Neutral-Band: Werte bis zu diesem Betrag gelten als neutral");
        band.addActionListener(e -> { if (!adjusting) reclassify(); });
        runBtn.setToolTipText("Dokumente laden und bewerten (CTX_DOC.SENTIMENT_AGGREGATE)");
        runBtn.addActionListener(e -> run());

        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        JPanel r1 = new JPanel(new BorderLayout(8, 0));
        r1.setOpaque(false);
        r1.add(EntityTab.row(EntityTab.width(source, 200), FLabel.dim("max."), EntityTab.width(count, 74)), BorderLayout.WEST);
        r1.add(filter, BorderLayout.CENTER);
        JPanel r2 = new JPanel(new BorderLayout(8, 0));
        r2.setOpaque(false);
        r2.add(EntityTab.row(FLabel.dim("Thema"), EntityTab.width(topic, 180), FLabel.dim("neutral ±"), EntityTab.width(band, 84)), BorderLayout.WEST);
        r2.add(runBtn, BorderLayout.EAST);
        hint.setBorder(new EmptyBorder(2, 2, 0, 0));
        for (JComponent c : new JComponent[]{r1, r2, hint}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
            form.add(c);
            form.add(Box.createVerticalStrut(6));
        }
        add(form, BorderLayout.NORTH);

        table.getColumnModel().getColumn(3).setCellRenderer(new FSentimentBarRenderer());
        int[] w = {84, 190, 104, 160, 96};
        for (int i = 0; i < w.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(w[i]);
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) openSelected();
            }
        });
        table.setToolTipText("Doppelklick öffnet das Dokument im Modul Dokumente");
        JPanel result = new JPanel(new BorderLayout(0, 6));
        result.setOpaque(false);
        summary.setVerticalAlignment(SwingConstants.TOP);
        result.add(summary, BorderLayout.NORTH);
        result.add(table.wrap(), BorderLayout.CENTER);
        add(result, BorderLayout.CENTER);
        clear("Quelle wählen, dann „Bewerten“.");
    }

    // ================================================================== von außen

    @Override String title() { return "Test"; }

    @Override
    void sourcesChanged() {
        adjusting = true;
        Object keep = source.getSelectedItem();
        source.removeAllItems();
        CtxClassifyDao.Source pick = null;
        for (CtxClassifyDao.Source s : host.sources()) {
            source.addItem(s);
            if (keep != null && s.index.equals(keep.toString())) pick = s;
        }
        // ohne frühere Wahl: beim Standard-Klassifizierer ein Index mit AUTO_LEXER, sonst einer mit Text in der Spalte
        if (pick == null) for (CtxClassifyDao.Source s : host.sources()) if ("AUTO_LEXER".equals(host.lexers().get(s.index))) { pick = s; break; }
        if (pick == null) for (CtxClassifyDao.Source s : host.sources()) if (s.directText()) { pick = s; break; }
        if (pick != null) source.setSelectedItem(pick);
        adjusting = false;
        settingsChanged();
    }

    @Override
    void classifierChanged() {
        seq++;
        clear(host.classifier() == null ? "Kein Klassifizierer gewählt." : "Quelle wählen, dann „Bewerten“.");
        updateHint();
        host.scriptChanged();
    }

    @Override
    String script() {
        SentimentClassifier k = host.classifier();
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        if (k == null) return "-- Links einen Sentiment-Klassifizierer wählen.";
        if (s == null) return "-- Keine Quelle: es gibt keinen CONTEXT-Index mit Basistabelle.";
        if (k.standard() && !autoLexer(s)) {
            return "-- " + s.index + " nutzt " + lexerName(s) + ". Der Standard-Klassifizierer braucht einen Index mit AUTO_LEXER\n"
                    + "-- (sonst DRG-11155). Ein trainierter Klassifizierer wertet dagegen jeden Index aus.";
        }
        return CtxSentimentDao.scoreScript(s, filter.getText(), (Integer) count.getSelectedItem(), topic.getText(), k);
    }

    @Override
    String scriptHint() {
        return scored.isEmpty() ? "CTX_DOC.SENTIMENT_AGGREGATE" : scored.size() + " Dokumente bewertet";
    }

    // ================================================================== Ablauf

    private void settingsChanged() {
        seq++;
        clear("Quelle wählen, dann „Bewerten“.");
        updateHint();
        host.scriptChanged();
    }

    private String lexerName(CtxClassifyDao.Source s) {
        String l = host.lexers().get(s.index);
        return l == null ? "einen anderen Lexer" : l;
    }

    private void updateHint() {
        SentimentClassifier k = host.classifier();
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        runBtn.setEnabled(k != null && s != null && StudioContext.get().isConnected() && !running);
        if (k == null || s == null) {
            hint.setText(" ");
            return;
        }
        if (k.standard() && !autoLexer(s)) {
            hint.setText("<html><font color='#F0A030'>" + EntityTab.esc(s.index) + " nutzt " + EntityTab.esc(lexerName(s))
                    + " – Standard braucht AUTO_LEXER (DRG-11155)</font></html>");
            hint.setToolTipText("Der Standard-Klassifizierer braucht einen Index mit AUTO_LEXER. Einen solchen Index wählen oder einen "
                    + "trainierten Klassifizierer – der wertet jeden Index aus.");
        } else if (k.standard()) {
            hint.setText("<html>Standard · Sprache je Dokument erkannt und festgelegt"
                    + " <font color='#5C6B7A'>· geprüft für Englisch und Deutsch</font></html>");
            hint.setToolTipText("<html>Die Sitzung legt sich bei fast jeder AUTO_LEXER-Aktion auf die aktuelle NLS_LANGUAGE fest – danach rechnet<br>"
                    + "jede Gesamtbewertung in dieser Sprache. Das Studio erkennt deshalb die Sprache jedes Dokuments (POLICY_LANGUAGES mit dem Index)<br>"
                    + "und legt sie je Sprachgruppe gezielt fest. NLS steht danach wieder wie vorher.</html>");
        } else {
            hint.setText("<html>Trainiert · <font color='#5C6B7A'>unabhängig von Sprache und NLS, wertet jeden Index aus</font></html>");
            hint.setToolTipText(null);
        }
    }

    private void run() {
        SentimentClassifier k = host.classifier();
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        if (k == null || s == null || running || !StudioContext.get().isConnected()) return;
        if (k.standard() && !autoLexer(s)) {
            clear("<html><font color='#F0A030'>Nicht möglich:</font> " + EntityTab.esc(s.index) + " nutzt " + EntityTab.esc(lexerName(s))
                    + ". Der Standard-Klassifizierer braucht einen Index mit AUTO_LEXER (sonst DRG-11155). "
                    + "Ein trainierter Klassifizierer wertet dagegen jeden Index aus.</html>");
            return;
        }
        String f = filter.getText().trim();
        String t = topic.getText().trim();
        int n = (Integer) count.getSelectedItem();
        int my = ++seq;
        running = true;
        runBtn.setEnabled(false);
        clear("Dokumente laden …");
        host.scriptChanged();
        StudioContext.get().run("Sentiment bewerten (" + k.label() + ", " + s.index + ")", () -> {
            CtxSentimentDao d = new CtxSentimentDao(StudioContext.get().getSession());
            List<CtxSentimentDao.Doc> l = d.docs(s, f, n);
            List<String> rids = new ArrayList<>();
            for (CtxSentimentDao.Doc x : l) rids.add(x.rowid);
            long t0 = System.currentTimeMillis();
            List<CtxSentimentDao.Scored> r = d.score(s.index, rids, t.isEmpty() ? null : Collections.singletonList(t), k,
                    msg -> SwingUtilities.invokeLater(() -> { if (my == seq) summary.setText(msg); }));
            return new Object[]{l, r, System.currentTimeMillis() - t0};
        }, res -> {
            running = false;
            updateHint();
            if (my != seq) return;
            @SuppressWarnings("unchecked") List<CtxSentimentDao.Doc> l = (List<CtxSentimentDao.Doc>) res[0];
            @SuppressWarnings("unchecked") List<CtxSentimentDao.Scored> r = (List<CtxSentimentDao.Scored>) res[1];
            docs = l;
            scored = r;
            shownIndex = s.index;
            shownTopic = t;
            shownClassifier = k.label();
            shownMillis = (Long) res[2];
            if (l.isEmpty()) summary.setText("Keine Dokumente – Filter prüfen.");
            else reclassify();
            host.scriptChanged();
        }, err -> {
            running = false;
            updateHint();
            if (my != seq) return;
            clear("<html><font color='#E04058'>Bewerten gescheitert:</font> " + EntityTab.esc(err.getMessage()) + "</html>");
        });
    }

    private void clear(String msg) {
        docs = new ArrayList<>();
        scored = new ArrayList<>();
        model.clear();
        summary.setText(msg);
    }

    /** Einordnung nach Neutral-Band neu – ohne Datenbank. */
    private void reclassify() {
        if (scored.isEmpty()) return;
        int b = (Integer) band.getSelectedItem();
        List<Object[]> rows = new ArrayList<>();
        int pos = 0, neg = 0, neu = 0, bad = 0, unchecked = 0;
        double sum = 0;
        String firstError = null;
        Map<String, Integer> langs = new TreeMap<>();
        for (int i = 0; i < scored.size(); i++) {
            CtxSentimentDao.Scored x = scored.get(i);
            CtxSentimentDao.Doc d = i < docs.size() ? docs.get(i) : null;
            Double v = x.scores[0];
            String cls;
            if (v == null) {
                bad++;
                cls = "Fehler – " + x.errors[0];
                if (firstError == null) firstError = x.errors[0];
            } else {
                sum += v;
                if (v > b) { pos++; cls = "positiv"; }
                else if (v < -b) { neg++; cls = "negativ"; }
                else { neu++; cls = "neutral"; }
            }
            String lang;
            if (x.used == null) lang = "–";
            else {
                lang = x.used + (x.detected == null ? " (nicht erkannt)" : "");
                if (!x.languageChecked()) {
                    lang += " · ungeprüft";
                    unchecked++;
                }
                langs.merge(x.used, 1, Integer::sum);
            }
            String preview = d == null ? "" : d.preview == null ? "(Text über Datastore)" : d.preview.replaceAll("\\s+", " ");
            rows.add(new Object[]{d == null ? x.rowid : d.key, preview, lang, v, cls});
        }
        model.setRows(rows);
        int ok = pos + neg + neu;
        StringBuilder s = new StringBuilder("<html>").append(scored.size()).append(" Dokumente · <font color='#2ECC8F'>").append(pos)
                .append(" positiv</font> · <font color='#E04058'>").append(neg).append(" negativ</font> · ").append(neu).append(" neutral");
        if (ok > 0) s.append(" · Ø ").append(String.format(Locale.GERMANY, "%+.1f", sum / ok));
        if (bad > 0) s.append(" · <font color='#E04058'>").append(bad).append(" Fehler</font>");
        s.append(" <font color='#8A9AAA'>· ").append(EntityTab.esc(shownClassifier));
        if (shownTopic != null && !shownTopic.isEmpty()) s.append(", Thema ").append(EntityTab.esc(shownTopic));
        s.append(", ").append(String.format(Locale.GERMANY, "%.1f s", shownMillis / 1000.0)).append("</font>");
        if (!langs.isEmpty()) {
            s.append("<br><font color='#8A9AAA'>bewertet als: ");
            boolean first = true;
            for (Map.Entry<String, Integer> e : langs.entrySet()) {
                s.append(first ? "" : ", ").append(EntityTab.esc(e.getKey())).append(' ').append(e.getValue());
                first = false;
            }
            s.append("</font>");
            if (unchecked > 0) {
                s.append(" <font color='#F0A030'>· ").append(unchecked)
                        .append(" in Sprachen, für die das Festlegen nicht an der DB geprüft ist</font>");
            }
        }
        if (firstError != null) s.append("<br><font color='#E04058'>").append(EntityTab.esc(firstError)).append("</font>");
        s.append("<br><font color='#5C6B7A'>Doppelklick öffnet das Dokument im Modul Dokumente</font>");
        summary.setText(s.append("</html>").toString());
    }

    private void openSelected() {
        int m = table.getSelectedModelRow();
        DocumentOpener o = host.opener();
        if (m < 0 || m >= scored.size() || o == null || shownIndex == null) return;
        o.open(shownIndex, scored.get(m).rowid, shownTopic == null ? "" : shownTopic);
    }
}
