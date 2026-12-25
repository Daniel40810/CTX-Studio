package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.app.DocumentOpener;
import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.dal.CtxSentimentDao;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.LabelSource;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.LabeledDoc;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.Show;
import com.dan.ctxstudio.dal.Jdbc;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.SentimentClassifier;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Label-Werkbank: Dokumente einer Quelle mit ihrem Label (1 positiv, 2 negativ, 0 neutral) aus einer Label-Tabelle.
 * Labels setzen per Knopf oder Taste 1/2/0/Entf, Vorschläge des Standard- bzw. gewählten Klassifizierers übernehmen,
 * Werte einer Textspalte zuordnen („Aus Spalte …“). Alles bleibt Entwurf, bis „Speichern“ es per MERGE schreibt.
 */
final class SentimentLabelsTab extends SentimentTab {

    private static final Integer[] MAX = {100, 250, 500, 1000};

    private final LabelSourcePanel src;
    private final FComboBox<Show> show = new FComboBox<>(Show.values());
    private final FComboBox<Integer> max = new FComboBox<>(MAX);
    private final FTextField filter = new FTextField("", 16);
    private final FButton loadBtn = new FButton("Laden", FGlyph.REFRESH, FButtonVariant.GHOST);
    private final FButton posBtn = new FButton("1 positiv", null, FButtonVariant.GHOST);
    private final FButton negBtn = new FButton("2 negativ", null, FButtonVariant.GHOST);
    private final FButton neuBtn = new FButton("0 neutral", null, FButtonVariant.GHOST);
    private final FButton clearBtn = new FButton("", FGlyph.TRASH, FButtonVariant.GHOST);
    private final FButton suggestBtn = new FButton("Vorschläge", FGlyph.CHART, FButtonVariant.GHOST);
    private final FButton applyBtn = new FButton("Übernehmen", FGlyph.CHECK, FButtonVariant.GHOST);
    private final FButton columnBtn = new FButton("Aus Spalte …", FGlyph.TREE, FButtonVariant.GHOST);
    private final FButton saveBtn = new FButton("Speichern", FGlyph.SAVE, FButtonVariant.SUCCESS);
    private final FButton discardBtn = new FButton("Verwerfen", FGlyph.CLOSE, FButtonVariant.GHOST);
    private final JLabel info = FLabel.dim(" ");
    private final FRowTableModel model = new FRowTableModel("Schlüssel", "Vorschau", "Label", "Vorschlag")
            .types(String.class, String.class, String.class, Double.class);
    private final FTable table = new FTable(model);

    private List<LabeledDoc> docs = new ArrayList<>();
    /** Entwurf: Schlüssel → Label (null = Label entfernen). */
    private final Map<String, Integer> draft = new LinkedHashMap<>();
    private final Map<String, Double> suggestions = new HashMap<>();
    private String suggestedBy;
    private boolean running;
    private int seq;

    SentimentLabelsTab(Host host) {
        super(host);
        src = new LabelSourcePanel(host, true);
        src.setListener(this::labelsChanged);
        max.setSelectedItem(250);
        show.setToolTipText("Welche Dokumente zeigen");
        max.setToolTipText("Höchstens so viele Dokumente (nach Schlüssel)");
        filter.setPlaceholder("Filter auf Alias d");
        filter.setToolTipText("WHERE-Bedingung auf die Basistabelle (Alias d)");
        filter.addActionListener(e -> load());
        show.addActionListener(e -> load());
        loadBtn.addActionListener(e -> load());
        posBtn.setToolTipText("Gewählte Dokumente positiv (1) – Taste 1");
        negBtn.setToolTipText("Gewählte Dokumente negativ (2) – Taste 2");
        neuBtn.setToolTipText("Gewählte Dokumente neutral (0) – Taste 0");
        clearBtn.setToolTipText("Label der gewählten Dokumente entfernen – Taste Entf");
        posBtn.addActionListener(e -> setSelected(1));
        negBtn.addActionListener(e -> setSelected(2));
        neuBtn.addActionListener(e -> setSelected(0));
        clearBtn.addActionListener(e -> setSelected(null));
        suggestBtn.setToolTipText("Die angezeigten Dokumente bewerten lassen – mit dem gewählten trainierten Klassifizierer, sonst dem Standard");
        suggestBtn.addActionListener(e -> suggest());
        applyBtn.setToolTipText("Vorschläge als Labels übernehmen: gewählte Zeilen, ohne Auswahl alle angezeigten ohne Label "
                + "(Wert > Band → positiv, < −Band → negativ, sonst neutral)");
        applyBtn.addActionListener(e -> applySuggestions());
        columnBtn.setToolTipText("Werte einer Spalte der Basistabelle (z. B. STIMMUNG = 'positiv') als Labels in den Entwurf übernehmen");
        columnBtn.addActionListener(e -> fromColumn());
        saveBtn.setToolTipText("Entwurf in die Label-Tabelle schreiben (MERGE/DELETE, eine Transaktion)");
        saveBtn.addActionListener(e -> save());
        discardBtn.addActionListener(e -> {
            draft.clear();
            refreshRows();
        });

        JPanel form = new JPanel(new FColumnLayout(4));
        form.setOpaque(false);
        form.add(src);
        JPanel r3 = new JPanel(new BorderLayout(8, 0));
        r3.setOpaque(false);
        r3.add(EntityTab.row(FLabel.dim("Zeigen"), EntityTab.width(show, 120), FLabel.dim("max."), EntityTab.width(max, 96)), BorderLayout.WEST);
        r3.add(filter, BorderLayout.CENTER);
        r3.add(loadBtn, BorderLayout.EAST);
        FToolbar tb = new FToolbar();
        tb.setLayout(new FWrapLayout(FlowLayout.LEFT, 6, 4));
        tb.add(posBtn);
        tb.add(negBtn);
        tb.add(neuBtn);
        tb.add(clearBtn);
        tb.separator();
        tb.add(suggestBtn);
        tb.add(applyBtn);
        tb.add(columnBtn);
        tb.separator();
        tb.add(saveBtn);
        tb.add(discardBtn);
        form.add(r3);
        form.add(tb);

        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.getColumnModel().getColumn(2).setCellRenderer(new LabelRenderer());
        table.getColumnModel().getColumn(3).setCellRenderer(new FSentimentBarRenderer());
        int[] w = {80, 260, 90, 150};
        for (int i = 0; i < w.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(w[i]);
        bindKey(KeyEvent.VK_1, 1);
        bindKey(KeyEvent.VK_NUMPAD1, 1);
        bindKey(KeyEvent.VK_2, 2);
        bindKey(KeyEvent.VK_NUMPAD2, 2);
        bindKey(KeyEvent.VK_0, 0);
        bindKey(KeyEvent.VK_NUMPAD0, 0);
        bindKey(KeyEvent.VK_DELETE, null);
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) open();
            }
        });
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        JPanel result = new JPanel(new BorderLayout(0, 6));
        result.setOpaque(false);
        result.add(info, BorderLayout.NORTH);
        result.add(table.wrap(), BorderLayout.CENTER);
        // die Tabelle ist die Arbeitsfläche: bei wenig Höhe scrollt der Reiter als Ganzes, statt sie auf drei Zeilen zu drücken
        result.setPreferredSize(new Dimension(100, 330));
        FScrollColumn content = new FScrollColumn(new BorderLayout(0, 6));
        content.add(form, BorderLayout.NORTH);
        content.add(result, BorderLayout.CENTER);
        add(content.scroller(), BorderLayout.CENTER);
        updateButtons();
    }

    private void bindKey(int code, Integer label) {
        String name = "label-" + code;
        table.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(code, 0), name);
        table.getActionMap().put(name, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { setSelected(label); }
        });
    }

    // ================================================================== SentimentTab

    @Override String title() { return "Labels"; }

    @Override
    void sourcesChanged() {
        draft.clear();
        suggestions.clear();
        src.sourcesChanged(null);
    }

    @Override
    void shown() {
        if (docs.isEmpty() && src.labels() != null && !running) load();
    }

    @Override
    String script() {
        LabelSource l = src.labels();
        CtxClassifyDao.Source s = src.source();
        if (s == null) return "-- Keine Quelle (CONTEXT-Index mit Basistabelle).";
        if (l == null) {
            return "-- Label-Tabelle für " + s.table + " – „Neu …“ legt sie so an:\n"
                    + CtxSentimentTrainDao.createLabelTableScript(s.table + "_SA_LBL", s.numericKey() ? "NUMBER" : "VARCHAR2(…)");
        }
        StringBuilder b = new StringBuilder();
        if (!draft.isEmpty()) {
            b.append("-- Entwurf: ").append(draft.size()).append(" Änderungen – „Speichern“ führt aus (eine Transaktion):\n");
            int n = 0;
            for (Map.Entry<String, Integer> e : draft.entrySet()) {
                if (n++ == 40) {
                    b.append("-- … und ").append(draft.size() - 40).append(" weitere\n");
                    break;
                }
                String k = numericKey() ? e.getKey() : Jdbc.lit(e.getKey());
                if (e.getValue() == null) b.append("DELETE FROM ").append(l.table).append(" WHERE ").append(l.docCol).append(" = ").append(k).append(";\n");
                else b.append("MERGE INTO ").append(l.table).append(" t USING (SELECT ").append(k).append(" k, ").append(e.getValue())
                        .append(" v FROM dual) s\n   ON (t.").append(l.docCol).append(" = s.k)\n WHEN MATCHED THEN UPDATE SET t.").append(l.labelCol)
                        .append(" = s.v\n WHEN NOT MATCHED THEN INSERT (").append(l.docCol).append(", ").append(l.labelCol).append(") VALUES (s.k, s.v);\n");
            }
            return b.append("COMMIT;\n").toString();
        }
        return b.append("-- Verteilung der Labels (1 positiv, 2 negativ, 0 neutral)\nSELECT ").append(l.labelCol).append(", COUNT(*)\n  FROM ")
                .append(l.table).append("\n GROUP BY ").append(l.labelCol).append("\n ORDER BY 1;\n\n-- Dokumente ohne Label\nSELECT COUNT(*)\n  FROM ")
                .append(s.table).append(" d\n WHERE NOT EXISTS (SELECT 1 FROM ").append(l.table).append(" l WHERE l.").append(l.docCol)
                .append(" = d.").append(s.key).append(");\n").toString();
    }

    @Override
    String scriptHint() {
        return draft.isEmpty() ? "Label-Tabelle" : draft.size() + " Änderungen im Entwurf";
    }

    // ================================================================== Laden

    private boolean numericKey() {
        CtxSentimentTrainDao.LabelStats st = src.stats();
        if (st != null && st.docType != null) return "NUMBER".equals(st.docType);
        CtxClassifyDao.Source s = src.source();
        return s != null && s.numericKey();
    }

    private void labelsChanged() {
        if (!draft.isEmpty() && !discardAsk()) return;
        draft.clear();
        suggestions.clear();
        suggestedBy = null;
        docs = new ArrayList<>();
        model.clear();
        CtxSentimentTrainDao.LabelStats st = src.stats();
        if (src.labels() != null && st != null) load();
        else if (src.labels() == null) info.setText(" ");
        updateButtons();
        host.scriptChanged();
    }

    private boolean discardAsk() {
        return FDialogs.confirm(this, "Entwurf verwerfen", draft.size() + " Label-Änderungen sind noch nicht gespeichert. Verwerfen?", "Verwerfen", true);
    }

    private void load() {
        CtxClassifyDao.Source s = src.source();
        LabelSource l = src.labels();
        if (s == null || s.key == null || running || !StudioContext.get().isConnected()) return;
        Show sh = (Show) show.getSelectedItem();
        String f = filter.getText().trim();
        int n = (Integer) max.getSelectedItem();
        int my = ++seq;
        info.setText("lädt …");
        StudioContext.get().run("Dokumente mit Labels", () -> new CtxSentimentTrainDao(StudioContext.get().getSession()).docs(s, l, sh, f, n), d -> {
            if (my != seq) return;
            docs = d;
            refreshRows();
        }, err -> {
            if (my != seq) return;
            info.setText("<html><font color='#E04058'>Nicht möglich:</font> " + EntityTab.esc(err.getMessage()) + "</html>");
        });
    }

    private Integer effective(LabeledDoc d) {
        return draft.containsKey(d.key) ? draft.get(d.key) : d.label;
    }

    private void refreshRows() {
        List<Object[]> rows = new ArrayList<>();
        for (LabeledDoc d : docs) {
            String p = d.preview == null ? "(Text über Datastore)" : d.preview.replaceAll("\\s+", " ");
            rows.add(new Object[]{d.key, p, name(effective(d)), suggestions.get(d.key)});
        }
        int[] sel = table.getSelectedRows();
        model.setRows(rows);
        for (int r : sel) if (r < table.getRowCount()) table.addRowSelectionInterval(r, r);
        StringBuilder b = new StringBuilder("<html>").append(docs.size()).append(" Dokumente");
        if (src.labels() == null) b.append(" · <font color='#F0A030'>keine Label-Tabelle</font>");
        if (!draft.isEmpty()) b.append(" · <font color='#F0A030'>").append(draft.size()).append(" Änderungen im Entwurf</font>");
        if (suggestedBy != null) b.append(" <font color='#8A9AAA'>· Vorschläge: ").append(EntityTab.esc(suggestedBy)).append("</font>");
        b.append("<br><font color='#8595A4'>Tasten 1 / 2 / 0 / Entf setzen das Label der gewählten Zeilen · Doppelklick öffnet das Dokument</font>");
        info.setText(b.append("</html>").toString());
        updateButtons();
        host.scriptChanged();
    }

    private static String name(Integer label) {
        if (label == null) return "–";
        switch (label) {
            case 1: return "positiv";
            case 2: return "negativ";
            case 0: return "neutral";
            default: return "? " + label;
        }
    }

    private void updateButtons() {
        boolean editable = src.labels() != null && (src.stats() == null || src.stats().numericLabels()) && !running;
        boolean sel = table.getSelectedRowCount() > 0;
        for (FButton b : new FButton[]{posBtn, negBtn, neuBtn, clearBtn}) b.setEnabled(editable && sel);
        suggestBtn.setEnabled(!docs.isEmpty() && !running);
        applyBtn.setEnabled(editable && !suggestions.isEmpty());
        columnBtn.setEnabled(editable && src.source() != null);
        saveBtn.setEnabled(editable && !draft.isEmpty());
        discardBtn.setEnabled(!draft.isEmpty() && !running);
        saveBtn.setText(draft.isEmpty() ? "Speichern" : "Speichern (" + draft.size() + ")");
    }

    // ================================================================== Bearbeiten

    private void setSelected(Integer label) {
        if (src.labels() == null) return;
        for (int v : table.getSelectedRows()) {
            LabeledDoc d = docs.get(table.convertRowIndexToModel(v));
            put(d, label);
        }
        refreshRows();
    }

    private void put(LabeledDoc d, Integer label) {
        if (Objects.equals(d.label, label)) draft.remove(d.key);
        else draft.put(d.key, label);
    }

    private SentimentClassifier suggester() {
        SentimentClassifier k = host.classifier();
        return k != null && !k.standard() ? k : SentimentClassifier.STANDARD;
    }

    private void suggest() {
        CtxClassifyDao.Source s = src.source();
        if (s == null || docs.isEmpty() || running) return;
        SentimentClassifier k = suggester();
        if (k.standard() && !autoLexer(s)) {
            FDialogs.info(this, "Vorschläge", s.index + " hat keinen AUTO_LEXER – der Standard-Klassifizierer kann hier nicht bewerten. "
                    + "Einen trainierten Klassifizierer links wählen.");
            return;
        }
        List<String> rids = new ArrayList<>();
        for (LabeledDoc d : docs) rids.add(d.rowid);
        List<LabeledDoc> list = docs;
        running = true;
        updateButtons();
        int my = ++seq;
        StudioContext.get().run("Vorschläge (" + k.label() + ")", () -> new CtxSentimentDao(StudioContext.get().getSession())
                .score(s.index, rids, null, k, m -> SwingUtilities.invokeLater(() -> info.setText(m))), r -> {
            running = false;
            if (my != seq || list != docs) {
                updateButtons();
                return;
            }
            suggestions.clear();
            for (int i = 0; i < r.size(); i++) if (r.get(i).scores[0] != null) suggestions.put(list.get(i).key, r.get(i).scores[0]);
            suggestedBy = k.label();
            refreshRows();
        }, err -> {
            running = false;
            updateButtons();
            info.setText("<html><font color='#E04058'>Vorschläge gescheitert:</font> " + EntityTab.esc(err.getMessage()) + "</html>");
        });
    }

    private void applySuggestions() {
        int band = host.settings().band();
        int[] sel = table.getSelectedRows();
        int n = 0;
        if (sel.length > 0) {
            for (int v : sel) n += apply(docs.get(table.convertRowIndexToModel(v)), band);
        } else {
            for (LabeledDoc d : docs) if (effective(d) == null) n += apply(d, band);
        }
        refreshRows();
        if (n == 0) FDialogs.info(this, "Vorschläge übernehmen", "Nichts übernommen – keine passenden Zeilen mit Vorschlag.");
    }

    private int apply(LabeledDoc d, int band) {
        Double v = suggestions.get(d.key);
        if (v == null) return 0;
        put(d, v > band ? 1 : v < -band ? 2 : 0);
        return 1;
    }

    private void open() {
        int m = table.getSelectedModelRow();
        DocumentOpener o = host.opener();
        CtxClassifyDao.Source s = src.source();
        if (m < 0 || m >= docs.size() || o == null || s == null) return;
        o.open(s.index, docs.get(m).rowid, "");
    }

    private void save() {
        LabelSource l = src.labels();
        if (l == null || draft.isEmpty() || running) return;
        Map<String, Integer> todo = new LinkedHashMap<>(draft);
        boolean num = numericKey();
        running = true;
        updateButtons();
        StudioContext.get().run("Labels speichern", () -> new CtxSentimentTrainDao(StudioContext.get().getSession()).save(l, todo, num), n -> {
            running = false;
            draft.keySet().removeAll(todo.keySet());
            StudioContext.get().status(n + " Labels in " + l.table + " gespeichert");
            src.refreshStats();
            load();
        }, err -> {
            running = false;
            updateButtons();
            FDialogs.error(this, "Labels speichern", "Nichts gespeichert (zurückgerollt).\n\n" + err.getMessage());
        });
    }

    // ================================================================== Aus Spalte

    private void fromColumn() {
        CtxClassifyDao.Source s = src.source();
        if (s == null) return;
        StudioContext.get().run("Spalten von " + s.table, () -> new CtxSentimentTrainDao(StudioContext.get().getSession()).columns(s.table), cols -> {
            List<String> names = new ArrayList<>();
            for (String[] c : cols) {
                if (c[0].equals(s.key) || c[0].equals(s.text) || c[1] == null) continue;
                if (c[1].contains("CHAR") || "NUMBER".equals(c[1])) names.add(c[0]);
            }
            if (names.isEmpty()) {
                FDialogs.info(this, "Aus Spalte", "Die Basistabelle " + s.table + " hat keine passende Spalte (Text oder Zahl).");
                return;
            }
            String guess = null;
            for (String n : names) if (guess == null && n.matches(".*(STIMM|SENT|LABEL|BEWERT|KAT).*")) guess = n;
            pickColumn(s, names, guess != null ? guess : names.get(0));
        });
    }

    private void pickColumn(CtxClassifyDao.Source s, List<String> names, String col) {
        StudioContext.get().run("Werte von " + col, () -> new CtxSentimentTrainDao(StudioContext.get().getSession()).distinctValues(s, col, 30),
                values -> showMapping(s, names, col, values));
    }

    private void showMapping(CtxClassifyDao.Source s, List<String> names, String col, List<String[]> values) {
        FDialog d = new FDialog(SwingUtilities.getWindowAncestor(this), "Labels aus Spalte übernehmen");
        d.setLogo(FGlyph.TREE);
        FComboBox<String> colBox = new FComboBox<>(names.toArray(new String[0]));
        colBox.setSelectedItem(col);
        String[] choices = {"– ignorieren", "1 positiv", "2 negativ", "0 neutral"};
        List<FComboBox<String>> maps = new ArrayList<>();
        Forms f = new Forms();
        f.caption("Spalte von " + s.table);
        f.add("Spalte", colBox);
        f.caption("Wert → Label");
        for (String[] v : values) {
            FComboBox<String> m = new FComboBox<>(choices);
            m.setSelectedIndex(guess(v[0]));
            maps.add(m);
            f.add(v[0] + "  (" + v[1] + ")", m);
        }
        if (values.size() >= 30) f.full(FLabel.dim("Nur die 30 häufigsten Werte – andere werden ignoriert."));
        f.full(FLabel.dim("<html><div style='width:360px'>Übernimmt die Zuordnung für alle Dokumente mit diesem Wert in den Entwurf – "
                + "gespeichert wird erst mit „Speichern“. Vorhandene Labels werden dabei überschrieben.</div></html>"));
        d.getBody().add(f.panel());
        d.addOkCancel("In den Entwurf");
        colBox.addActionListener(e -> {
            String c = (String) colBox.getSelectedItem();
            if (c != null && !c.equals(col)) {
                d.dispose();
                pickColumn(s, names, c);
            }
        });
        if (!d.showDialog()) return;
        Map<String, Integer> mapping = new HashMap<>();
        for (int i = 0; i < values.size(); i++) {
            int sel = maps.get(i).getSelectedIndex();
            if (sel > 0) mapping.put(values.get(i)[0], sel == 1 ? 1 : sel == 2 ? 2 : 0);
        }
        if (mapping.isEmpty()) return;
        StudioContext.get().run("Werte von " + col + " übernehmen", () -> new CtxSentimentTrainDao(StudioContext.get().getSession()).columnValues(s, col), m -> {
            Map<String, Integer> current = new HashMap<>();
            for (LabeledDoc x : docs) current.put(x.key, x.label);
            int n = 0;
            for (Map.Entry<String, String> e : m.entrySet()) {
                Integer lbl = mapping.get(e.getValue());
                if (lbl == null) continue;
                // ohne geladenes Original: Entwurf setzen (Speichern macht MERGE – gleiche Labels kosten nichts)
                if (current.containsKey(e.getKey()) && Objects.equals(current.get(e.getKey()), lbl)) draft.remove(e.getKey());
                else draft.put(e.getKey(), lbl);
                n++;
            }
            refreshRows();
            StudioContext.get().status(n + " Labels aus " + col + " im Entwurf");
        });
    }

    private static int guess(String v) {
        String s = v.trim().toLowerCase(Locale.ROOT);
        if (s.equals("1") || s.startsWith("pos") || s.contains("gut") || s.contains("good")) return 1;
        if (s.equals("2") || s.startsWith("neg") || s.contains("schlecht") || s.contains("bad")) return 2;
        if (s.equals("0") || s.startsWith("neutr")) return 3;
        return 0;
    }

    // ================================================================== Darstellung

    private final class LabelRenderer extends FTableStyler.StripeRenderer {
        LabelRenderer() {
            new FTableStyler().super();
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, value, sel, focus, row, col);
            int m = t.convertRowIndexToModel(row);
            boolean changed = m < docs.size() && draft.containsKey(docs.get(m).key);
            String v = value == null ? "" : value.toString();
            if (!sel) {
                l.setForeground(v.equals("positiv") ? FTheme.OK : v.equals("negativ") ? FTheme.ERROR : v.equals("neutral") ? FTheme.TEXT_DIM : FTheme.TEXT_MUTED);
            }
            l.setFont(changed ? t.getFont().deriveFont(Font.BOLD | Font.ITALIC) : t.getFont());
            l.setText(changed ? v + "  •" : v);
            l.setToolTipText(changed ? "geändert – noch nicht gespeichert" : null);
            return l;
        }
    }
}
