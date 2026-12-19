package com.dan.ctxstudio.modules.classify;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.RuleIndex;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;

/**
 * Training-Assistent für CTX_CLS.TRAIN: Dokumentquelle (CONTEXT-Index), Tabelle mit den bekannten Kategorien,
 * Verfahren (Regeln oder SVM) mit vorhandener oder neuer Classifier-Preference, Ergebnistabelle und optional
 * ein neuer CTXRULE-Index – oder „neu trainieren und ersetzen“. Ein Holdout hält reproduzierbar einen Teil der
 * Dokumente für die Auswertung zurück (ORA_HASH des Schlüssels). Danach geht es direkt zur Auswertung.
 */
final class TrainTab extends ClassifyTab {

    private static final String STANDARD = "(Standard)";
    private static final String NEW_PREF = "Neue Preference …";

    private final FComboBox<CtxClassifyDao.Source> source = new FComboBox<>();
    private final FComboBox<String> catTable = new FComboBox<>();
    private final FComboBox<String> catDoc = new FComboBox<>();
    private final FComboBox<String> catCat = new FComboBox<>();
    private final FRadioButton rules = new FRadioButton("Regeln");
    private final FRadioButton svm = new FRadioButton("SVM");
    private final FComboBox<String> pref = new FComboBox<>();
    private final FTextField prefName = new FTextField("", 18);
    private final AttrModel attrModel = new AttrModel();
    private final FTable attrTable = new FTable(attrModel);
    private final JPanel prefPanel = new JPanel(new BorderLayout(0, 4));
    private final FRadioButton targetNew = new FRadioButton("Neue Tabelle");
    private final FRadioButton targetReplace = new FRadioButton("Ersetzen");
    private final FTextField resultTable = new FTextField("", 18);
    private final FCheckBox withIndex = new FCheckBox("CTXRULE-Index");
    private final FTextField indexName = new FTextField("", 18);
    private final FComboBox<RuleIndex> replace = new FComboBox<>();
    private final FCheckBox holdout = new FCheckBox("Holdout");
    private final JSpinner holdoutPct = new JSpinner(new SpinnerNumberModel(20, 5, 50, 5));
    private final FButton runBtn = new FButton("Trainieren", FGlyph.PLAY, FButtonVariant.PRIMARY);
    private final JLabel progress = FLabel.dim(" ");
    private final JLabel catInfo = FLabel.dim(" ");

    private List<String> tables = new ArrayList<>();
    private List<RuleIndex> classifiers = new ArrayList<>();
    private final Map<String, List<String[]>> attrCache = new HashMap<>();
    private boolean adjusting;
    private boolean nameTouched;
    private boolean catTouched;
    private boolean running;

    TrainTab(Host host) {
        super(host);
        ButtonGroup g1 = new ButtonGroup();
        g1.add(rules);
        g1.add(svm);
        rules.setSelected(true);
        ButtonGroup g2 = new ButtonGroup();
        g2.add(targetNew);
        g2.add(targetReplace);
        targetNew.setSelected(true);
        for (AbstractButton b : new AbstractButton[]{rules, svm, targetNew, targetReplace, withIndex, holdout}) b.setOpaque(false);
        withIndex.setSelected(true);
        holdout.setSelected(true);
        rules.setToolTipText("RULE_CLASSIFIER: lesbare Regeln (Abfragen mit Konfidenz) – lassen sich danach im Reiter „Regeln“ bearbeiten");
        svm.setToolTipText("SVM_CLASSIFIER: Support Vector Machine – meist genauer, aber ein binäres Modell; braucht eine SVM_CLASSIFIER-Preference");
        holdout.setToolTipText("Prozent der Dokumente für die Auswertung zurückhalten: einen festen Anteil der Dokumente (über ORA_HASH des Schlüssels) nicht trainieren, sondern nur auswerten");
        holdoutPct.setToolTipText("Anteil der Dokumente für die Auswertung in Prozent");
        withIndex.setToolTipText("Neuer Index auf der Ergebnistabelle. Gleich einen CTXRULE-Index auf die Ergebnistabelle legen – erst damit wird daraus ein Klassifikator für MATCHES");
        targetReplace.setToolTipText("Neuer Klassifikator unter temporärem Namen; erst wenn er fertig ist, wird der alte gelöscht und der neue umbenannt");
        resultTable.setToolTipText("Neue Tabelle für das Ergebnis von CTX_CLS.TRAIN");
        prefName.setPlaceholder("Name der neuen Preference");

        DocumentListener dl = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { changed(); }
            @Override public void removeUpdate(DocumentEvent e) { changed(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        };
        resultTable.getDocument().addDocumentListener(dl);
        indexName.getDocument().addDocumentListener(dl);
        prefName.getDocument().addDocumentListener(dl);
        resultTable.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyTyped(java.awt.event.KeyEvent e) { nameTouched = true; }
        });
        source.addActionListener(e -> { if (!adjusting) { suggestNames(); if (!catTouched) guessCatTable(); changed(); } });
        catTable.addActionListener(e -> { if (!adjusting) { catTouched = true; catTablePicked(); } });
        catDoc.addActionListener(e -> changed());
        catCat.addActionListener(e -> changed());
        rules.addActionListener(e -> methodChanged());
        svm.addActionListener(e -> methodChanged());
        pref.addActionListener(e -> { if (!adjusting) prefPicked(); });
        targetNew.addActionListener(e -> targetChanged());
        targetReplace.addActionListener(e -> targetChanged());
        replace.addActionListener(e -> changed());
        withIndex.addActionListener(e -> changed());
        holdout.addActionListener(e -> changed());
        holdoutPct.addChangeListener(e -> changed());
        runBtn.addActionListener(e -> train());

        Forms2 f = new Forms2();
        f.caption("Dokumente und bekannte Kategorien");
        f.row("Quelle", width(source, 260));
        f.row("Kategorien", width(catTable, 260));
        f.row("Spalten", FLabel.dim("Dokument"), width(catDoc, 130), FLabel.dim("Kategorie"), width(catCat, 130));
        f.row("", catInfo);
        f.caption("Verfahren");
        f.row("", rules, svm);
        f.row("Preference", width(pref, 260));
        attrTable.getColumnModel().getColumn(0).setPreferredWidth(150);
        attrTable.getColumnModel().getColumn(1).setPreferredWidth(90);
        attrTable.getColumnModel().getColumn(2).setPreferredWidth(90);
        prefPanel.setOpaque(false);
        JPanel pn = new JPanel(new BorderLayout(8, 0));
        pn.setOpaque(false);
        pn.add(FLabel.dim("Name"), BorderLayout.WEST);
        pn.add(prefName, BorderLayout.CENTER);
        prefPanel.add(pn, BorderLayout.NORTH);
        FScrollPane sp = attrTable.wrap();
        sp.setPreferredSize(new Dimension(400, 150));
        prefPanel.add(sp, BorderLayout.CENTER);
        prefPanel.add(FLabel.dim("Nur ausgefüllte Werte werden gesetzt."), BorderLayout.SOUTH);
        f.row("", prefPanel);
        f.caption("Ergebnis");
        f.row("", targetNew, width(resultTable, 220));
        f.row("", withIndex, width(indexName, 220));
        f.row("", targetReplace, width(replace, 220));
        f.row("", holdout, width(holdoutPct, 64), FLabel.dim("% für die Auswertung"));
        f.row("", runBtn, progress);
        JPanel body = f.panel();
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.add(body, BorderLayout.NORTH);
        FScrollPane scroll = new FScrollPane(wrap);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setOpaque(false);
        scroll.setOpaque(false);
        add(scroll, BorderLayout.CENTER);
        methodChanged();
        targetChanged();
    }

    // -------------------------------------------------------------- Laden

    @Override
    void sourcesChanged() {
        adjusting = true;
        CtxClassifyDao.Source d = host.defaultSource();
        fillSources(source, host.sources(), d == null ? null : d.index);
        adjusting = false;
        StudioContext.get().run("Tabellen und Preferences laden", () -> new Object[]{host.dao().tables(),
                host.dao().classifierPrefs("RULE_CLASSIFIER"), host.dao().classifierPrefs("SVM_CLASSIFIER")}, r -> {
            @SuppressWarnings("unchecked") List<String> t = (List<String>) r[0];
            tables = t;
            prefCache.put("RULE_CLASSIFIER", castList(r[1]));
            prefCache.put("SVM_CLASSIFIER", castList(r[2]));
            adjusting = true;
            Object keep = catTable.getSelectedItem();
            catTable.removeAllItems();
            for (String x : t) catTable.addItem(x);
            if (catTouched && keep != null && t.contains(keep.toString())) catTable.setSelectedItem(keep);
            adjusting = false;
            if (catTouched && keep != null && t.contains(keep.toString())) catTablePicked();
            else guessCatTable();
            fillPrefs();
            suggestNames();
        });
    }

    private final Map<String, List<String>> prefCache = new HashMap<>();

    @SuppressWarnings("unchecked")
    private static List<String> castList(Object o) { return (List<String>) o; }

    /** Liste der Klassifikatoren für „Ersetzen“. */
    void setClassifiers(List<RuleIndex> l) {
        classifiers = l;
        Object keep = replace.getSelectedItem();
        replace.removeAllItems();
        for (RuleIndex r : l) replace.addItem(r);
        if (keep != null) for (RuleIndex r : l) if (r.index.equals(keep.toString())) replace.setSelectedItem(r);
        targetReplace.setEnabled(!l.isEmpty());
        if (l.isEmpty()) targetNew.setSelected(true);
        targetChanged();
    }

    @Override
    void classifierChanged() {
        RuleIndex ri = host.current();
        if (ri != null) for (int i = 0; i < replace.getItemCount(); i++) if (replace.getItemAt(i).index.equals(ri.index)) replace.setSelectedIndex(i);
        host.scriptChanged(this);
    }

    /** Tabelle mit den bekannten Kategorien raten: QUELLE_…KATEGORIE… vor allem, keine Regel- oder Cluster-Tabellen. */
    private void guessCatTable() {
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        Set<String> ruleTables = new HashSet<>();
        for (RuleIndex r : classifiers) ruleTables.add(r.table);
        String best = null;
        int bestScore = 0;
        for (String t : tables) {
            int sc = 0;
            if (s != null && t.startsWith(s.table + "_")) sc += 4;
            if (t.contains("KATEGORIE") || t.contains("CATEG") || t.contains("LABEL")) sc += 2;
            else if (t.contains("KLASS") || t.contains("CLASS")) sc += 1;
            if (ruleTables.contains(t) || t.startsWith("CLUSTER") || (s != null && t.equals(s.table))) sc -= 10;
            if (sc > bestScore) { bestScore = sc; best = t; }
        }
        adjusting = true;
        if (best != null) catTable.setSelectedItem(best);
        else if (catTable.getItemCount() > 0) catTable.setSelectedIndex(0);
        adjusting = false;
        catTablePicked();
    }

    private void catTablePicked() {
        String t = (String) catTable.getSelectedItem();
        catDoc.removeAllItems();
        catCat.removeAllItems();
        catInfo.setText(" ");
        if (t == null) return;
        StudioContext.get().run("Spalten von " + t, () -> new Object[]{host.dao().columns(t),
                com.dan.ctxstudio.dal.Jdbc.count(StudioContext.get().getSession().getConnection(), "SELECT COUNT(*) FROM " + t)}, r -> {
            if (!t.equals(catTable.getSelectedItem())) return;
            @SuppressWarnings("unchecked") List<String[]> cs = (List<String[]>) r[0];
            String gDoc = null, gCat = null;
            for (String[] c : cs) {
                if (!"NUMBER".equals(c[1]) && (c[1] == null || !c[1].contains("CHAR"))) continue;
                catDoc.addItem(c[0]);
                if ("NUMBER".equals(c[1])) catCat.addItem(c[0]);
                String n = c[0];
                if (gDoc == null && (n.contains("DOC") || n.contains("DOK") || n.contains("MELDUNG") || n.contains("TEXT"))) gDoc = n;
                if (gCat == null && "NUMBER".equals(c[1]) && (n.contains("CAT") || n.contains("KAT") || n.contains("KLASSE"))) gCat = n;
            }
            if (gDoc != null) catDoc.setSelectedItem(gDoc);
            if (gCat != null) catCat.setSelectedItem(gCat);
            else if (catCat.getItemCount() > 1) catCat.setSelectedIndex(1);
            catInfo.setText(r[1] + " Zuordnungen in " + t);
            changed();
        });
    }

    private void methodChanged() {
        fillPrefs();
        suggestNames();
        changed();
    }

    private void fillPrefs() {
        String obj = svm.isSelected() ? "SVM_CLASSIFIER" : "RULE_CLASSIFIER";
        adjusting = true;
        Object keep = pref.getSelectedItem();
        pref.removeAllItems();
        if (!svm.isSelected()) pref.addItem(STANDARD);
        for (String p : prefCache.getOrDefault(obj, Collections.emptyList())) pref.addItem(p);
        pref.addItem(NEW_PREF);
        if (keep != null) pref.setSelectedItem(keep);
        if (pref.getSelectedItem() == null || (svm.isSelected() && STANDARD.equals(pref.getSelectedItem()))) pref.setSelectedIndex(0);
        adjusting = false;
        prefPicked();
    }

    private void prefPicked() {
        boolean isNew = NEW_PREF.equals(pref.getSelectedItem());
        prefPanel.setVisible(isNew);
        if (isNew) {
            String obj = svm.isSelected() ? "SVM_CLASSIFIER" : "RULE_CLASSIFIER";
            if (prefName.getText().trim().isEmpty() || prefName.getText().startsWith("KLASSE_")) {
                prefName.setText(svm.isSelected() ? "KLASSE_SVM_PREF" : "KLASSE_REGEL_PREF");
            }
            List<String[]> cached = attrCache.get(obj);
            if (cached != null) attrModel.set(cached);
            else StudioContext.get().run("Attribute von " + obj, () -> host.dao().objectAttributes(obj), l -> {
                attrCache.put(obj, l);
                if (obj.equals(svm.isSelected() ? "SVM_CLASSIFIER" : "RULE_CLASSIFIER")) attrModel.set(l);
            });
        }
        revalidate();
        changed();
    }

    private void targetChanged() {
        boolean n = targetNew.isSelected();
        resultTable.setEnabled(n);
        withIndex.setEnabled(n);
        indexName.setEnabled(n && withIndex.isSelected());
        replace.setEnabled(!n);
        changed();
    }

    private void suggestNames() {
        if (nameTouched) return;
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        String base = "KLASSE_" + (s == null ? "NEU" : s.table) + (svm.isSelected() ? "_SVM" : "_REGEL");
        if (base.length() > 27) base = base.substring(0, 27);
        String t = base;
        Set<String> used = new HashSet<>(tables);
        Set<String> usedIdx = new HashSet<>();
        for (RuleIndex r : classifiers) usedIdx.add(r.index);
        for (int i = 2; used.contains(t) || usedIdx.contains(ixName(t)); i++) t = base + "_" + i;
        adjusting = true;
        resultTable.setText(t);
        indexName.setText(ixName(t));
        adjusting = false;
    }

    private static String ixName(String t) {
        String n = t + "_IX";
        return n.length() > 30 ? n.substring(0, 30) : n;
    }

    private void changed() {
        indexName.setEnabled(targetNew.isSelected() && withIndex.isSelected());
        if (!adjusting) host.scriptChanged(this);
    }

    // -------------------------------------------------------------- Ausführen

    private CtxClassifyDao.TrainSpec spec() {
        CtxClassifyDao.TrainSpec s = new CtxClassifyDao.TrainSpec();
        s.source = (CtxClassifyDao.Source) source.getSelectedItem();
        s.catTable = (String) catTable.getSelectedItem();
        s.catDoc = (String) catDoc.getSelectedItem();
        s.catCat = (String) catCat.getSelectedItem();
        s.svm = svm.isSelected();
        Object p = pref.getSelectedItem();
        if (NEW_PREF.equals(p)) {
            s.pref = prefName.getText().trim().toUpperCase(Locale.ROOT);
            s.newPrefAttributes = attrModel.values();
        } else if (p != null && !STANDARD.equals(p)) {
            s.pref = p.toString();
        }
        s.holdout = holdout.isSelected() ? (Integer) holdoutPct.getValue() : 0;
        if (targetReplace.isSelected() && replace.getSelectedItem() != null) {
            RuleIndex r = (RuleIndex) replace.getSelectedItem();
            s.replace = r;
            s.replaceModel = host.settings().svmModel(r.table);
            s.resultTable = r.table;
            s.indexName = r.index;
            s.createIndex = true;
        } else {
            s.resultTable = resultTable.getText().trim().toUpperCase(Locale.ROOT);
            s.createIndex = withIndex.isSelected();
            s.indexName = s.createIndex ? indexName.getText().trim().toUpperCase(Locale.ROOT) : null;
        }
        return s;
    }

    private String problem(CtxClassifyDao.TrainSpec s) {
        if (s.source == null) return "Keine Dokumentquelle (CONTEXT-Index) gewählt.";
        if (s.source.key == null) return "Der Index " + s.source.index + " hat keine Schlüsselspalte.";
        if (s.catTable == null || s.catDoc == null || s.catCat == null) return "Tabelle mit den bekannten Kategorien und ihre Spalten wählen.";
        if (s.catDoc.equals(s.catCat)) return "Dokument- und Kategoriespalte müssen verschieden sein.";
        if (s.svm && s.pref == null) return "Für SVM eine SVM_CLASSIFIER-Preference wählen oder neu anlegen.";
        if (s.newPrefAttributes != null && !s.pref.matches("[A-Z][A-Z0-9_$#]{0,29}")) return "Ungültiger Name für die neue Preference.";
        if (s.newPrefAttributes != null && prefCache.values().stream().anyMatch(l -> l.contains(s.pref))) return "Die Preference " + s.pref + " gibt es schon.";
        if (s.replace == null) {
            if (!s.resultTable.matches("[A-Z][A-Z0-9_$#]{0,29}")) return "Ungültiger Tabellenname.";
            if (tables.contains(s.resultTable)) return "Die Tabelle " + s.resultTable + " gibt es schon.";
            if (s.createIndex && (s.indexName == null || !s.indexName.matches("[A-Z][A-Z0-9_$#]{0,29}"))) return "Ungültiger Indexname.";
        }
        return null;
    }

    private void train() {
        if (running) return;
        CtxClassifyDao.TrainSpec s = spec();
        String p = problem(s);
        if (p != null) {
            FDialogs.info(this, "Trainieren", p);
            return;
        }
        if (s.replace != null) {
            String txt = "Der Klassifikator " + s.replace.index + " wird neu trainiert. Erst wenn der neue unter temporärem Namen fertig ist, werden "
                    + "Index " + s.replace.index + " und Tabelle " + s.replace.table + " gelöscht und der neue umbenannt.";
            if (s.replace.isSvm() || s.svm) {
                txt += s.replaceModel != null ? "\n\nDas alte SVM-Modell " + s.replaceModel + " wird mit gelöscht."
                        : s.replace.isSvm() ? "\n\nDas Mining-Modell des alten SVM-Klassifikators hat nicht das Studio angelegt – es bleibt liegen." : "";
            }
            if (!s.replace.isSvm() && !s.replace.classifier.equals("SVM_CLASSIFIER")) txt += "\n\nHandgeschriebene Regeln in " + s.replace.table + " gehen dabei verloren.";
            if (!FDialogs.confirm(this, "Neu trainieren und ersetzen", txt, "Ersetzen", true)) return;
        }
        running = true;
        runBtn.setEnabled(false);
        progress.setText("Training läuft …");
        StudioContext.get().run("Training " + s.resultTable, () -> host.dao().train(s, step -> SwingUtilities.invokeLater(() -> progress.setText(step + " …"))), r -> {
            running = false;
            runBtn.setEnabled(true);
            if (s.svm) host.settings().setSvmModel(r.table, r.model);
            else host.settings().setSvmModel(r.table, null);
            if (s.newPrefAttributes != null) {
                // neue Preference ab jetzt als vorhandene anbieten
                prefCache.computeIfAbsent(s.svm ? "SVM_CLASSIFIER" : "RULE_CLASSIFIER", k -> new ArrayList<>()).add(s.pref);
                fillPrefs();
                pref.setSelectedItem(s.pref);
            }
            progress.setText("<html><font color='#2ECC8F'>Fertig:</font> " + r.rows + " Zeilen in " + r.table + (r.index != null ? ", Index " + r.index : "")
                    + (r.model != null ? ", Modell " + r.model : "") + " (" + r.millis + " ms)</html>");
            nameTouched = false;
            if (r.index == null) {
                tables.add(r.table);
                suggestNames();
                FDialogs.info(this, "Training", "Das Ergebnis liegt in " + r.table + ". Ohne CTXRULE-Index ist es noch kein Klassifikator für MATCHES."
                        + (r.model != null ? "\n\nDas Mining-Modell " + r.model + " bleibt bestehen, bis ein Index darauf angelegt und wieder gelöscht wird." : ""));
                return;
            }
            ClassifySettings.Eval e = new ClassifySettings.Eval();
            e.source = s.source.index;
            e.fromColumn = false;
            e.mapTable = s.catTable;
            e.mapDoc = s.catDoc;
            e.mapCat = s.catCat;
            e.filter = s.holdout > 0 ? "MOD(ORA_HASH(d." + s.source.key + "), 100) < " + s.holdout : "";
            host.settings().setEval(r.index, e);
            String[] names = s.replace != null ? host.settings().names(s.replace.index) : null;
            if (names != null) host.settings().setNames(r.index, names);
            host.reload(r.index, () -> {
                suggestNames();
                host.showEvaluation(true);
            });
        }, err -> {
            running = false;
            runBtn.setEnabled(true);
            progress.setText("<html><font color='#E04058'>Fehlgeschlagen</font> – neue Objekte wurden entfernt.</html>");
            FDialogs.error(this, "Training", err);
        });
    }

    @Override
    String script() {
        CtxClassifyDao.TrainSpec s = spec();
        String p = problem(s);
        if (p != null && (s.source == null || s.catTable == null || s.catDoc == null || s.catCat == null)) return "-- Training: " + p;
        String sc = CtxClassifyDao.trainScript(s);
        return p == null ? sc : "-- Hinweis: " + p + "\n\n" + sc;
    }

    @Override
    String hint() {
        return "CTX_CLS.TRAIN" + (holdout.isSelected() ? " mit Holdout " + holdoutPct.getValue() + " %" : "");
    }

    // -------------------------------------------------------------- Attribute der neuen Preference

    private final class AttrModel extends AbstractTableModel {
        private final List<String[]> rows = new ArrayList<>();
        private final Map<String, String> values = new LinkedHashMap<>();

        void set(List<String[]> l) {
            rows.clear();
            rows.addAll(l);
            values.keySet().retainAll(names());
            fireTableDataChanged();
            changed();
        }

        private Set<String> names() {
            Set<String> s = new HashSet<>();
            for (String[] r : rows) s.add(r[0]);
            return s;
        }

        Map<String, String> values() {
            Map<String, String> m = new LinkedHashMap<>();
            for (String[] r : rows) {
                String v = values.get(r[0]);
                if (v != null && !v.trim().isEmpty()) m.put(r[0], v.trim());
            }
            return m;
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return 3; }
        @Override public String getColumnName(int c) { return c == 0 ? "Attribut" : c == 1 ? "Wert" : "Standard"; }
        @Override public boolean isCellEditable(int r, int c) { return c == 1; }

        @Override
        public Object getValueAt(int r, int c) {
            String[] row = rows.get(r);
            return c == 0 ? row[0] : c == 1 ? values.get(row[0]) : row[1];
        }

        @Override
        public void setValueAt(Object v, int r, int c) {
            values.put(rows.get(r)[0], v == null ? null : v.toString());
            fireTableCellUpdated(r, c);
            changed();
        }
    }

    /** Formular mit Beschriftung links und einer Zeile Felder rechts. */
    private static final class Forms2 {
        private final JPanel panel = new JPanel(new GridBagLayout());
        private int row;

        Forms2() { panel.setOpaque(false); }

        void caption(String text) {
            JLabel l = FLabel.caption(text);
            l.setBorder(BorderFactory.createEmptyBorder(row == 0 ? 0 : 10, 0, 4, 0));
            GridBagConstraints g = new GridBagConstraints();
            g.gridx = 0;
            g.gridy = row++;
            g.gridwidth = 2;
            g.anchor = GridBagConstraints.WEST;
            panel.add(l, g);
        }

        void row(String label, JComponent... cs) {
            GridBagConstraints l = new GridBagConstraints();
            l.gridx = 0;
            l.gridy = row;
            l.anchor = GridBagConstraints.WEST;
            l.insets = new Insets(0, 0, 6, 12);
            panel.add(FLabel.dim(label), l);
            GridBagConstraints f = new GridBagConstraints();
            f.gridx = 1;
            f.gridy = row++;
            f.anchor = GridBagConstraints.WEST;
            f.weightx = 1;
            f.insets = new Insets(0, 0, 6, 0);
            panel.add(cs.length == 1 && cs[0] instanceof JPanel ? cs[0] : ClassifyTab.row(cs), f);
        }

        JPanel panel() { return panel; }
    }
}
