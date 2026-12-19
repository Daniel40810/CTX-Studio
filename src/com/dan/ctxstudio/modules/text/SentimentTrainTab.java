package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.LabelSource;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.LabelStats;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.TrainSpec;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.SentimentClassifier;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Training mit CTX_CLS.SA_TRAIN_MODEL: Quelle und Labels, Ziel (neu oder ersetzen über Testnamen), Holdout, neutrale
 * Dokumente (standardmäßig draußen), optionale SENTIMENT_CLASSIFIER-Preference – und Prüfregeln, die vor dem Start
 * zeigen, was nicht geht (rot) und was riskant ist (gelb). Danach geht es zur Auswertung.
 */
final class SentimentTrainTab extends SentimentTab {

    private static final String NO_PREF = "(keine)";

    private enum Level { OK, WARN, ERROR }

    private static final class Check {
        final Level level;
        final String text;

        Check(Level level, String text) {
            this.level = level;
            this.text = text;
        }
    }

    private final LabelSourcePanel src;
    private final FRadioButton targetNew = new FRadioButton("Neuer Klassifizierer");
    private final FRadioButton targetReplace = new FRadioButton("Neu trainieren und ersetzen");
    private final FTextField name = new FTextField("", 20);
    private final JLabel replaceName = FLabel.dim(" ");
    private final FCheckBox holdout = new FCheckBox("Holdout");
    private final JSpinner holdoutPct = new JSpinner(new SpinnerNumberModel(20, 5, 50, 5));
    private final FCheckBox neutral = new FCheckBox("Neutrale Dokumente (0) mittrainieren");
    private final FComboBox<String> pref = new FComboBox<>();
    private final JPanel checks = new JPanel();
    private final FButton runBtn = new FButton("Trainieren", FGlyph.PLAY, FButtonVariant.PRIMARY);
    private final JLabel progress = FLabel.dim(" ");

    private String nameProblem;
    private String checkedName;
    private boolean nameTouched, adjusting, running, prefsLoaded;
    private List<Check> lastChecks = new ArrayList<>();

    SentimentTrainTab(Host host) {
        super(host);
        src = new LabelSourcePanel(host, false);
        src.setHoldout(this::holdoutValue);
        src.setListener(() -> {
            suggestName();
            update();
        });
        ButtonGroup g = new ButtonGroup();
        g.add(targetNew);
        g.add(targetReplace);
        targetNew.setSelected(true);
        for (AbstractButton b : new AbstractButton[]{targetNew, targetReplace, holdout, neutral}) b.setOpaque(false);
        holdout.setSelected(true);
        targetNew.addActionListener(e -> update());
        targetReplace.addActionListener(e -> update());
        targetReplace.setToolTipText("Erst unter " + CtxSentimentTrainDao.TEST_NAME + " trainieren – gelingt das, wird das Original gelöscht und "
                + "unter seinem Namen neu trainiert; scheitert das, bleibt der Testklassifizierer als Ersatz");
        name.setToolTipText("Name des Klassifizierers = Name seiner Tabelle (Oracle-Doku: höchstens 24 Bytes)");
        name.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { nameChanged(); }
            @Override public void removeUpdate(DocumentEvent e) { nameChanged(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        name.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyTyped(java.awt.event.KeyEvent e) { nameTouched = true; }
        });
        holdout.setToolTipText("Einen festen Anteil der Dokumente (über ORA_HASH des Schlüssels) nicht trainieren, sondern nur auswerten");
        holdout.addActionListener(e -> { src.refreshStats(); update(); });
        holdoutPct.addChangeListener(e -> { src.refreshStats(); update(); });
        neutral.setToolTipText("An der DB geprüft: neutrale Dokumente (Label 0) werden angenommen, verschieben die Werte aber leicht – "
                + "standardmäßig trainiert das Studio nur positiv und negativ");
        neutral.addActionListener(e -> update());
        pref.addItem(NO_PREF);
        pref.setToolTipText("Optional: eigene SENTIMENT_CLASSIFIER-Preference (pref_name) – nur beim Training nötig");
        pref.addActionListener(e -> { if (!adjusting) update(); });
        runBtn.addActionListener(e -> train());
        checks.setOpaque(false);
        checks.setLayout(new BoxLayout(checks, BoxLayout.Y_AXIS));

        JPanel body = new JPanel(new FColumnLayout(0));
        body.setOpaque(false);
        put(body, caption("Dokumente und Labels"));
        put(body, src);
        put(body, caption("Ziel"));
        put(body, EntityTab.row(targetNew, name));
        put(body, EntityTab.row(targetReplace, replaceName));
        put(body, caption("Einstellungen"));
        put(body, EntityTab.row(holdout, EntityTab.width(holdoutPct, 64), FLabel.dim("% für die Auswertung zurückhalten")));
        put(body, EntityTab.row(neutral));
        put(body, EntityTab.row(FLabel.dim("Preference"), EntityTab.width(pref, 220)));
        put(body, caption("Prüfung"));
        put(body, checks);
        put(body, (JComponent) Box.createVerticalStrut(8));
        put(body, EntityTab.row(runBtn, progress));
        FScrollColumn wrap = new FScrollColumn(new BorderLayout());
        wrap.add(body, BorderLayout.NORTH);
        add(wrap.scroller(), BorderLayout.CENTER);
        update();
    }

    private static void put(JPanel body, JComponent c) {
        body.add(c);
    }

    private static JComponent caption(String s) {
        JLabel l = FLabel.caption(s);
        l.setBorder(new EmptyBorder(10, 0, 4, 0));
        return l;
    }

    private int holdoutValue() {
        return holdout.isSelected() ? (Integer) holdoutPct.getValue() : 0;
    }

    // ================================================================== SentimentTab

    @Override String title() { return "Training"; }

    @Override
    void sourcesChanged() {
        prefsLoaded = false;
        src.sourcesChanged(null);
        loadPrefs();
    }

    @Override
    void shown() {
        if (!prefsLoaded) loadPrefs();
        update();
    }

    @Override
    void classifierChanged() {
        SentimentClassifier k = host.classifier();
        boolean trained = k != null && !k.standard();
        targetReplace.setEnabled(trained);
        replaceName.setText(trained ? k.name : "– links einen trainierten Klassifizierer wählen");
        if (trained) {
            targetReplace.setSelected(true);
            SentimentSettings.Trained t = host.settings().trained(k.name);
            if (t != null) {
                adjusting = true;
                holdout.setSelected(t.holdout > 0);
                if (t.holdout > 0) holdoutPct.setValue(t.holdout);
                neutral.setSelected(t.neutral);
                pref.setSelectedItem(t.pref == null ? NO_PREF : t.pref);
                adjusting = false;
                src.select(t.index, t.labels());
            }
        } else {
            targetNew.setSelected(true);
        }
        update();
    }

    @Override
    String script() {
        TrainSpec sp = spec();
        if (sp.source == null) return "-- Keine Quelle (CONTEXT-Index mit Basistabelle).";
        if (sp.labels == null) return "-- Label-Tabelle wählen – anlegen und füllen im Reiter Labels.";
        if (sp.target() == null || sp.target().isEmpty()) return "-- Namen für den neuen Klassifizierer eingeben.";
        return CtxSentimentTrainDao.trainScript(sp);
    }

    @Override
    String scriptHint() {
        return "CTX_CLS.SA_TRAIN_MODEL";
    }

    // ================================================================== Zustand

    private void loadPrefs() {
        if (!StudioContext.get().isConnected()) return;
        prefsLoaded = true;
        StudioContext.get().run("SENTIMENT_CLASSIFIER-Preferences", () -> new CtxSentimentTrainDao(StudioContext.get().getSession()).sentimentPrefs(), l -> {
            adjusting = true;
            Object keep = pref.getSelectedItem();
            pref.removeAllItems();
            pref.addItem(NO_PREF);
            for (String p : l) pref.addItem(p);
            pref.setSelectedItem(keep == null ? NO_PREF : keep);
            adjusting = false;
            update();
        });
    }

    private TrainSpec spec() {
        TrainSpec sp = new TrainSpec();
        sp.source = src.source();
        sp.labels = src.labels();
        SentimentClassifier k = host.classifier();
        if (targetReplace.isSelected() && k != null && !k.standard()) sp.replace = k;
        sp.name = name.getText().trim().toUpperCase(Locale.ROOT);
        sp.holdout = holdoutValue();
        sp.neutral = neutral.isSelected();
        Object p = pref.getSelectedItem();
        sp.pref = p == null || NO_PREF.equals(p) ? null : p.toString();
        return sp;
    }

    private void suggestName() {
        if (nameTouched) return;
        CtxClassifyDao.Source s = src.source();
        String base = (s == null ? "SENTIMENT" : s.table) + "_SENT";
        if (base.length() > 24) base = base.substring(0, 24);
        Set<String> used = new HashSet<>();
        for (SentimentClassifier k : host.classifiers()) used.add(k.name);
        String n = base;
        for (int i = 2; used.contains(n); i++) n = base.substring(0, Math.min(base.length(), 21)) + "_" + i;
        adjusting = true;
        name.setText(n);
        adjusting = false;
        nameChanged();
    }

    private void nameChanged() {
        String n = name.getText().trim().toUpperCase(Locale.ROOT);
        if (n.equals(checkedName)) {
            update();
            return;
        }
        checkedName = n;
        nameProblem = null;
        if (!n.isEmpty() && StudioContext.get().isConnected() && CtxClassifyDaoNames.valid(n)) {
            StudioContext.get().run("Name prüfen", () -> new CtxSentimentTrainDao(StudioContext.get().getSession()).nameTaken(n), p -> {
                if (!n.equals(checkedName)) return;
                nameProblem = p;
                update();
            });
        }
        update();
    }

    private void update() {
        if (adjusting) return;
        TrainSpec sp = spec();
        name.setEnabled(targetNew.isSelected());
        lastChecks = checks(sp);
        checks.removeAll();
        boolean blocked = false;
        for (Check c : lastChecks) {
            JLabel l = new JLabel("<html><div style='width:430px'>" + c.text + "</div></html>");
            l.setFont(FTheme.FONT_SMALL.deriveFont(12f));
            l.setForeground(c.level == Level.ERROR ? FTheme.ERROR : c.level == Level.WARN ? FTheme.WARN : FTheme.TEXT_DIM);
            l.setIcon((c.level == Level.ERROR ? FGlyph.CLOSE : c.level == Level.WARN ? FGlyph.WARNING : FGlyph.CHECK).asSwingIcon(13));
            l.setIconTextGap(8);
            l.setBorder(new EmptyBorder(2, 2, 2, 0));
            l.setAlignmentX(Component.LEFT_ALIGNMENT);
            checks.add(l);
            if (c.level == Level.ERROR) blocked = true;
        }
        checks.revalidate();
        checks.repaint();
        runBtn.setEnabled(!blocked && !running && StudioContext.get().isConnected());
        host.scriptChanged();
    }

    private List<Check> checks(TrainSpec sp) {
        List<Check> l = new ArrayList<>();
        CtxClassifyDao.Source s = sp.source;
        if (s == null) {
            l.add(new Check(Level.ERROR, "Keine Quelle gewählt."));
            return l;
        }
        if (s.key == null) l.add(new Check(Level.ERROR, s.index + " hat keine Schlüsselspalte – SA_TRAIN_MODEL braucht docid."));
        else if (!s.numericKey()) {
            l.add(new Check(Level.ERROR, "Schlüssel " + s.key + " ist " + s.keyType + " – SA_TRAIN_MODEL verlangt einen NUMBER-Schlüssel "
                    + "(an der DB geprüft: DRG-50504). Bewerten kann ein trainierter Klassifizierer solche Indizes trotzdem."));
        }
        if (autoLexer(s)) {
            l.add(new Check(Level.WARN, s.index + " hat AUTO_LEXER: das Training dauert länger und war an der DB etwas schwächer (±75 statt ±80) – "
                    + "ein Index mit BASIC_LEXER auf denselben Texten ist besser. Bewerten kann der Klassifizierer danach jeden Index."));
        }
        // Ziel
        if (sp.replace != null) {
            l.add(new Check(Level.OK, "Ersetzen: erst unter " + CtxSentimentTrainDao.TEST_NAME + " trainieren, dann " + sp.replace.name
                    + " löschen und neu trainieren."));
        } else {
            String n = sp.name;
            if (n.isEmpty()) l.add(new Check(Level.ERROR, "Namen eingeben."));
            else if (!CtxClassifyDaoNames.valid(n)) l.add(new Check(Level.ERROR, "Ungültiger Name " + n + " (Buchstabe, dann A–Z, 0–9, _ $ #)."));
            else if (nameProblem != null) l.add(new Check(Level.ERROR, "Name belegt: " + nameProblem + "."));
            else {
                int bytes = n.getBytes(StandardCharsets.UTF_8).length;
                if (bytes > 30) l.add(new Check(Level.ERROR, "Name hat " + bytes + " Bytes – zu lang."));
                else if (bytes > 24) l.add(new Check(Level.WARN, "Name hat " + bytes + " Bytes; die Doku nennt 24 (an der DB gingen 25)."));
                else l.add(new Check(Level.OK, "Name " + n + " ist frei."));
            }
        }
        // Labels
        if (sp.labels == null) {
            l.add(new Check(Level.ERROR, "Label-Tabelle mit Dokument- und Labelspalte wählen (anlegen im Reiter Labels)."));
            return l;
        }
        LabelStats st = src.stats();
        if (st == null) {
            l.add(new Check(Level.WARN, "Labels werden gezählt …"));
            return l;
        }
        if (!st.numericLabels()) {
            l.add(new Check(Level.ERROR, "Labelspalte " + sp.labels.labelCol + " ist " + st.labelType + " – SA_TRAIN_MODEL verlangt NUMBER "
                    + "(sonst DRG-50504). Im Reiter Labels eine Label-Tabelle anlegen und mit „Aus Spalte …“ füllen."));
            return l;
        }
        if (st.docType != null && !"NUMBER".equals(st.docType)) {
            l.add(new Check(Level.WARN, "Dokumentspalte " + sp.labels.docCol + " der Labels ist " + st.docType + " – geprüft ist das Training "
                    + "nur mit NUMBER wie beim Schlüssel."));
        }
        long tp = st.trainPos, tn = st.trainNeg, tu = sp.neutral ? st.trainNeu : 0;
        String part = sp.holdout > 0 ? "im Trainingsteil " : "";
        if (tp == 0 || tn == 0) {
            l.add(new Check(Level.ERROR, "Beide Klassen nötig: " + part + tp + " positiv, " + tn + " negativ. Mit nur einer Klasse baut "
                    + "SA_TRAIN_MODEL ohne Fehler ein unbrauchbares Modell."));
        } else {
            l.add(new Check(Level.OK, "Trainiert werden " + tp + " positiv, " + tn + " negativ" + (sp.neutral ? ", " + tu + " neutral" : "")
                    + (sp.holdout > 0 ? " – " + (st.pos + st.neg + (sp.neutral ? st.neu : 0) - tp - tn - tu) + " bleiben für die Auswertung." : ".")));
            double ratio = (double) tp / (tp + tn);
            if (ratio < 0.4 || ratio > 0.6) {
                l.add(new Check(Level.WARN, String.format(Locale.GERMANY, "Unausgewogen: %.0f %% positiv – das Modell neigt zur größeren Klasse.", ratio * 100)));
            }
            if (tp < 10 || tn < 10) l.add(new Check(Level.WARN, "Wenige Beispiele (unter 10 je Klasse) – die Werte werden wackelig."));
        }
        if (st.other > 0) l.add(new Check(Level.WARN, st.other + " Labels mit anderen Werten als 0/1/2 bleiben draußen (sonst DRG-50505)."));
        if (!sp.neutral && st.neu > 0) l.add(new Check(Level.OK, st.neu + " neutrale bleiben draußen (Einstellung oben)."));
        if (st.orphans > 0) l.add(new Check(Level.WARN, st.orphans + " Labels gehören zu keinem Dokument der Quelle – sie zählen nicht."));
        if (st.dupes > 0) l.add(new Check(Level.WARN, st.dupes + " Dokumente haben mehrere Labels."));
        if (sp.holdout > 0 && st.pos + st.neg - tp - tn < 4) {
            l.add(new Check(Level.WARN, "Der Holdout enthält kaum Dokumente – die Auswertung wird wenig aussagen."));
        }
        return l;
    }

    // ================================================================== Training

    private void train() {
        if (running) return;
        TrainSpec sp = spec();
        for (Check c : checks(sp)) {
            if (c.level == Level.ERROR) {
                FDialogs.info(this, "Training", c.text.replaceAll("<[^>]+>", ""));
                return;
            }
        }
        if (sp.replace != null && !FDialogs.confirm(this, "Neu trainieren und ersetzen", "Der Klassifizierer " + sp.replace.name
                + " wird neu trainiert: erst unter " + CtxSentimentTrainDao.TEST_NAME + "; gelingt das, wird das Original gelöscht und unter seinem "
                + "Namen neu trainiert. Scheitert das zweite Training, steht " + CtxSentimentTrainDao.TEST_NAME + " als Ersatz bereit.", "Ersetzen", true)) {
            return;
        }
        running = true;
        update();
        progress.setText("Training läuft …");
        StudioContext.get().run("Sentiment-Training " + sp.target(), () -> new CtxSentimentTrainDao(StudioContext.get().getSession())
                .train(sp, step -> SwingUtilities.invokeLater(() -> progress.setText(step + " …"))), r -> {
            running = false;
            SentimentSettings.Trained t = new SentimentSettings.Trained();
            t.index = sp.source.index;
            t.table = sp.labels.table;
            t.docCol = sp.labels.docCol;
            t.labelCol = sp.labels.labelCol;
            t.holdout = sp.holdout;
            t.neutral = sp.neutral;
            t.pref = sp.pref;
            t.created = new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date());
            t.pos = r.pos;
            t.neg = r.neg;
            t.neu = r.neu;
            host.settings().setTrained(r.name, t);
            progress.setText("<html><font color='#2ECC8F'>Fertig:</font> " + r.name + " · " + r.pos + " positiv, " + r.neg + " negativ"
                    + (r.neu > 0 ? ", " + r.neu + " neutral" : "") + (r.model != null ? " · Modell " + r.model : "") + " · "
                    + String.format(Locale.GERMANY, "%.1f s", r.millis / 1000.0) + "</html>");
            nameTouched = false;
            checkedName = null;
            host.reloadClassifiers(r.name, () -> host.showTab(host.tab("Auswertung")));
        }, err -> {
            running = false;
            update();
            progress.setText("<html><font color='#E04058'>Gescheitert:</font> " + EntityTab.esc(err.getMessage()) + "</html>");
            host.reloadClassifiers(null, null);
        });
    }

    /** Namensprüfung wie im DAO (dort paketintern). */
    static final class CtxClassifyDaoNames {
        private CtxClassifyDaoNames() { }

        static boolean valid(String n) {
            return n != null && n.matches("[A-Z][A-Z0-9_$#]{0,29}");
        }
    }
}
