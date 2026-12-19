package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.LabelSource;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.LabelStats;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.IntSupplier;
import javax.swing.*;

/**
 * Quelle (CONTEXT-Index) und Label-Tabelle mit Dokument- und Labelspalte – gemeinsam für Labels, Training und
 * Auswertung. Merkt sich die Label-Tabelle je Quelle in den Sentiment-Einstellungen und zeigt die Verteilung.
 */
final class LabelSourcePanel extends JPanel {

    interface Listener {
        /** Quelle oder Labels geändert (auch beim Laden). */
        void changed();
    }

    private final SentimentTab.Host host;
    final FComboBox<CtxClassifyDao.Source> source = new FComboBox<>();
    private final FComboBox<String> table = new FComboBox<>();
    private final FComboBox<String> docCol = new FComboBox<>();
    private final FComboBox<String> labelCol = new FComboBox<>();
    final FButton newTable = new FButton("Neu …", FGlyph.PLUS, FButtonVariant.GHOST);
    private final JLabel statsLabel = FLabel.dim(" ");
    private Listener listener;
    private IntSupplier holdout = () -> 0;
    private List<String> tables = new ArrayList<>();
    private LabelStats stats;
    private boolean adjusting;
    private int seq;

    LabelSourcePanel(SentimentTab.Host host, boolean allowNew) {
        super();
        this.host = host;
        setOpaque(false);
        setLayout(new FColumnLayout(4));
        source.setToolTipText("Quelle: CONTEXT-Index mit Basistabelle – die Dokumente, um die es geht");
        table.setToolTipText("Label-Tabelle: je Dokument ein Label – 1 positiv, 2 negativ, 0 neutral (NUMBER)");
        docCol.setToolTipText("Spalte mit dem Schlüssel des Dokuments (wie der Schlüssel des Index)");
        labelCol.setToolTipText("Spalte mit dem Label (NUMBER: 1, 2, 0)");
        newTable.setToolTipText("Neue Label-Tabelle für diese Quelle anlegen");
        newTable.setVisible(allowNew);
        source.addActionListener(e -> { if (!adjusting) sourcePicked(); });
        table.addActionListener(e -> { if (!adjusting) tablePicked(null); });
        docCol.addActionListener(e -> { if (!adjusting) labelsPicked(); });
        labelCol.addActionListener(e -> { if (!adjusting) labelsPicked(); });
        newTable.addActionListener(e -> createTable());

        JPanel r1 = new JPanel(new BorderLayout(8, 0));
        r1.setOpaque(false);
        r1.add(EntityTab.row(FLabel.dim("Quelle"), EntityTab.width(source, 190), FLabel.dim("Labels"), EntityTab.width(table, 190), newTable),
                BorderLayout.WEST);
        JPanel r2 = new JPanel(new BorderLayout(8, 0));
        r2.setOpaque(false);
        r2.add(EntityTab.row(FLabel.dim("Dokument"), EntityTab.width(docCol, 130), FLabel.dim("Label"), EntityTab.width(labelCol, 130)),
                BorderLayout.WEST);
        add(r1);
        add(r2);
        statsLabel.setBorder(BorderFactory.createEmptyBorder(0, 2, 2, 0));
        add(statsLabel);
    }

    void setListener(Listener l) { listener = l; }

    /** Holdout-Anteil für die Zahlen „im Training“ (Reiter Training). */
    void setHoldout(IntSupplier h) { holdout = h; }

    CtxClassifyDao.Source source() { return (CtxClassifyDao.Source) source.getSelectedItem(); }

    LabelSource labels() {
        LabelSource l = new LabelSource((String) table.getSelectedItem(), (String) docCol.getSelectedItem(), (String) labelCol.getSelectedItem());
        return l.complete() ? l : null;
    }

    /** Letzte Verteilung (null = noch nicht geladen oder keine Labels gewählt). */
    LabelStats stats() { return stats; }

    // -------------------------------------------------------------- Laden

    /** Quellen neu; {@code prefer} = Index, der gewählt werden soll (oder null). */
    void sourcesChanged(String prefer) {
        adjusting = true;
        Object keep = source.getSelectedItem();
        String want = prefer != null ? prefer : keep == null ? null : keep.toString();
        source.removeAllItems();
        CtxClassifyDao.Source pick = null;
        for (CtxClassifyDao.Source s : host.sources()) {
            source.addItem(s);
            if (s.index.equals(want)) pick = s;
        }
        if (pick == null) {
            for (CtxClassifyDao.Source s : host.sources()) if (host.settings() != null && host.settings().labels(s.index) != null) { pick = s; break; }
        }
        if (pick == null) for (CtxClassifyDao.Source s : host.sources()) if (s.labeled && s.key != null) { pick = s; break; }
        if (pick != null) source.setSelectedItem(pick);
        adjusting = false;
        loadTables(null);
    }

    /** Quelle und Labels von außen setzen (z. B. Steckbrief eines Klassifizierers). */
    void select(String index, LabelSource l) {
        adjusting = true;
        for (int i = 0; i < source.getItemCount(); i++) if (source.getItemAt(i).index.equals(index)) source.setSelectedIndex(i);
        adjusting = false;
        loadTables(l);
    }

    private void sourcePicked() {
        loadTables(null);
    }

    private void loadTables(LabelSource want) {
        CtxClassifyDao.Source s = source();
        int my = ++seq;
        stats = null;
        statsLabel.setText(" ");
        if (s == null || !StudioContext.get().isConnected()) {
            fire();
            return;
        }
        LabelSource saved = want != null ? want : host.settings().labels(s.index);
        StudioContext.get().run("Label-Tabellen", () -> {
            CtxSentimentTrainDao d = new CtxSentimentTrainDao(StudioContext.get().getSession());
            List<String> t = d.tables();
            LabelSource pick = saved != null && t.contains(saved.table) ? saved : d.guessLabels(s);
            return new Object[]{t, pick};
        }, r -> {
            if (my != seq) return;
            @SuppressWarnings("unchecked") List<String> t = (List<String>) r[0];
            tables = t;
            LabelSource pick = (LabelSource) r[1];
            adjusting = true;
            table.removeAllItems();
            for (String x : t) if (!x.equals(s.table)) table.addItem(x);
            table.setSelectedItem(pick == null ? null : pick.table);
            if (pick == null) table.setSelectedIndex(-1);
            adjusting = false;
            tablePicked(pick);
        });
    }

    private void tablePicked(LabelSource want) {
        String t = (String) table.getSelectedItem();
        int my = ++seq;
        adjusting = true;
        docCol.removeAllItems();
        labelCol.removeAllItems();
        adjusting = false;
        stats = null;
        if (t == null) {
            statsLabel.setText("<html><font color='#F0A030'>Keine Label-Tabelle gewählt</font>"
                    + (newTable.isVisible() ? " – „Neu …“ legt eine an." : " – im Reiter Labels anlegen.") + "</html>");
            fire();
            return;
        }
        CtxClassifyDao.Source s = source();
        StudioContext.get().run("Spalten von " + t, () -> {
            CtxSentimentTrainDao d = new CtxSentimentTrainDao(StudioContext.get().getSession());
            return new Object[]{d.columns(t), want != null && want.table.equals(t) ? want : d.guessColumns(t, s)};
        }, r -> {
            if (my != seq) return;
            @SuppressWarnings("unchecked") List<String[]> cols = (List<String[]>) r[0];
            LabelSource g = (LabelSource) r[1];
            adjusting = true;
            for (String[] c : cols) {
                docCol.addItem(c[0]);
                labelCol.addItem(c[0]);
            }
            if (g != null) {
                docCol.setSelectedItem(g.docCol);
                labelCol.setSelectedItem(g.labelCol);
            }
            adjusting = false;
            labelsPicked();
        });
    }

    private void labelsPicked() {
        LabelSource l = labels();
        CtxClassifyDao.Source s = source();
        if (l != null && s != null) host.settings().setLabels(s.index, l);
        refreshStats();
        fire();
    }

    /** Verteilung neu zählen (nach Speichern, bei anderem Holdout). */
    void refreshStats() {
        LabelSource l = labels();
        CtxClassifyDao.Source s = source();
        int my = ++seq;
        stats = null;
        if (l == null) {
            statsLabel.setText("<html><font color='#F0A030'>Dokument- und Labelspalte wählen (verschieden)</font></html>");
            return;
        }
        statsLabel.setText("zählt …");
        int h = holdout.getAsInt();
        StudioContext.get().run("Labels zählen", () -> new CtxSentimentTrainDao(StudioContext.get().getSession()).stats(s, l, h), st -> {
            if (my != seq) return;
            stats = st;
            statsLabel.setText(describe(st));
            fire();
        }, err -> {
            if (my != seq) return;
            statsLabel.setText("<html><font color='#E04058'>Nicht lesbar:</font> " + EntityTab.esc(err.getMessage()) + "</html>");
            fire();
        });
    }

    static String describe(LabelStats st) {
        StringBuilder b = new StringBuilder("<html><font color='#2ECC8F'>").append(st.pos).append(" positiv</font> · <font color='#E04058'>")
                .append(st.neg).append(" negativ</font> · ").append(st.neu).append(" neutral");
        if (!st.numericLabels()) b.append(" · <font color='#E04058'>Labelspalte ist ").append(st.labelType).append(", nicht NUMBER</font>");
        if (st.other > 0) b.append(" · <font color='#F0A030'>").append(st.other).append(" andere Werte</font>");
        if (st.nulls > 0) b.append(" · ").append(st.nulls).append(" ohne Wert");
        if (st.orphans > 0) b.append(" · <font color='#F0A030'>").append(st.orphans).append(" ohne Dokument</font>");
        if (st.dupes > 0) b.append(" · <font color='#F0A030'>").append(st.dupes).append(" doppelt</font>");
        return b.append("</html>").toString();
    }

    private void fire() {
        if (listener != null) listener.changed();
    }

    // -------------------------------------------------------------- Neue Tabelle

    private void createTable() {
        CtxClassifyDao.Source s = source();
        if (s == null || s.key == null) {
            FDialogs.info(this, "Label-Tabelle", "Die Quelle braucht eine Schlüsselspalte.");
            return;
        }
        String base = s.table + "_SA_LBL";
        String suggest = base.length() > 30 ? base.substring(0, 30) : base;
        for (int i = 2; tables.contains(suggest); i++) suggest = base.substring(0, Math.min(base.length(), 27)) + "_" + i;
        String name = FDialogs.input(this, "Neue Label-Tabelle", "Name der Tabelle (Spalten DOC_ID wie der Schlüssel " + s.key
                + ", LABEL 0/1/2):", suggest);
        if (name == null) return;
        String n = name.trim().toUpperCase(Locale.ROOT);
        if (!n.matches("[A-Z][A-Z0-9_$#]{0,29}")) {
            FDialogs.error(this, "Neue Label-Tabelle", "Ungültiger Name: " + n);
            return;
        }
        if (tables.contains(n)) {
            FDialogs.error(this, "Neue Label-Tabelle", "Die Tabelle " + n + " gibt es schon.");
            return;
        }
        StudioContext.get().run("Label-Tabelle " + n + " anlegen", () -> {
            new CtxSentimentTrainDao(StudioContext.get().getSession()).createLabelTable(n, s);
            return null;
        }, x -> loadTables(new LabelSource(n, "DOC_ID", "LABEL")));
    }
}
