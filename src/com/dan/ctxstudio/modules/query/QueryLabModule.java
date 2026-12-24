package com.dan.ctxstudio.modules.query;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.app.StudioModule;
import com.dan.ctxstudio.dal.*;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.icons.FIcon;
import com.dan.ctxstudio.model.*;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.text.BadLocationException;
import javax.swing.tree.*;

/**
 * Query-Labor: CONTAINS/CATSEARCH-Builder mit Operator-Palette, Score-Balken, Snippets,
 * CTX_DOC.MARKUP-Vorschau, COUNT_HITS und CTX_QUERY.EXPLAIN als Baum.
 */
public class QueryLabModule implements StudioModule {

    private final JPanel view = new JPanel(new BorderLayout());
    private final FComboBox<CtxIndexInfo> indexCombo = new FComboBox<>();
    private final FComboBox<String> keyCombo = new FComboBox<>();
    private final FTextField maxRows = new FTextField("100", 5);
    private final FCheckBox snippets = new FCheckBox("Snippets");
    private final FTextField structured = new FTextField("", 14);
    private final FCodeEditor query = new FCodeEditor();
    private final FComboBox<String> history = new FComboBox<>();
    private final FRowTableModel hitModel = new FRowTableModel("Score", "Schlüssel", "Snippet / Vorschau", "ROWID")
            .types(Integer.class, String.class, String.class, String.class);
    private final FTable hitTable = new FTable(hitModel);
    private final JEditorPane markup = new JEditorPane();
    private final DefaultTreeModel explainModel = new DefaultTreeModel(new DefaultMutableTreeNode("Noch kein Explain"));
    private final JTree explainTree = new JTree(explainModel);
    private final JTabbedPane rightTabs = FTabbedPaneUI.create();
    private final JLabel resultInfo = FLabel.dim("Noch keine Abfrage.");
    private final Map<String, String> columnTypes = new HashMap<>();
    private com.dan.ctxstudio.app.DocumentOpener documentOpener;
    private final FButton openDoc = new FButton("Im Modul Dokumente", FGlyph.DOCUMENT, FButtonVariant.GHOST);
    private final List<CtxIndexInfo> indexes = new ArrayList<>();

    public QueryLabModule() {
        view.setOpaque(false);
        view.setBorder(new EmptyBorder(16, 18, 12, 18));

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        JPanel t = new JPanel(new BorderLayout(0, 2));
        t.setOpaque(false);
        t.add(FLabel.hero("Query-Labor"), BorderLayout.NORTH);
        t.add(FLabel.dim("CONTAINS bauen, testen, erklären — Strg+Enter führt aus"), BorderLayout.CENTER);
        head.add(t, BorderLayout.WEST);
        FToolbar tb = new FToolbar();
        FButton run = new FButton("Ausführen", FGlyph.PLAY, FButtonVariant.PRIMARY);
        run.addActionListener(e -> execute());
        FButton count = new FButton("Treffer zählen", FGlyph.CHART, FButtonVariant.GHOST);
        count.addActionListener(e -> countHits());
        FButton explain = new FButton("Explain", FGlyph.TREE, FButtonVariant.GHOST);
        explain.addActionListener(e -> explain());
        FButton reload = new FButton("", FGlyph.REFRESH, FButtonVariant.GHOST);
        reload.setToolTipText("Indexliste neu laden");
        reload.addActionListener(e -> loadIndexes());
        tb.add(run);
        tb.add(count);
        tb.add(explain);
        tb.add(reload);
        head.add(tb, BorderLayout.EAST);
        view.add(head, BorderLayout.NORTH);

        // Builder-Karte
        FGlassPanel builder = new FGlassPanel("Abfrage", FGlyph.QUERY);
        builder.setMinimumSize(new Dimension(200, 160)); // Teiler darf weiter nach oben
        JPanel params = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        params.setOpaque(false);
        params.add(FLabel.caption("Index"));
        indexCombo.setPreferredSize(new Dimension(260, 38));
        params.add(indexCombo);
        params.add(FLabel.caption("Schlüssel"));
        keyCombo.setPreferredSize(new Dimension(170, 38));
        params.add(keyCombo);
        params.add(FLabel.caption("Max."));
        params.add(maxRows);
        snippets.setSelected(true);
        params.add(snippets);
        params.add(FLabel.caption("CATSEARCH-Kriterium"));
        structured.setPlaceholder("z. B. order by price");
        params.add(structured);
        indexCombo.addActionListener(e -> indexChanged());

        query.setText("oracle AND text");
        JScrollPane qsp = query.wrap();
        qsp.setPreferredSize(new Dimension(400, 106));
        qsp.setMinimumSize(new Dimension(200, 60));
        query.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), "run");
        query.getActionMap().put("run", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { execute(); }
        });

        JPanel histRow = new JPanel(new BorderLayout(8, 0));
        histRow.setOpaque(false);
        histRow.add(FLabel.caption("Verlauf"), BorderLayout.WEST);
        history.addActionListener(e -> {
            if (history.getSelectedItem() != null && history.getSelectedIndex() > 0) query.setText((String) history.getSelectedItem());
        });
        history.addItem("— frühere Abfragen —");
        histRow.add(history, BorderLayout.CENTER);

        JPanel b = new JPanel(new BorderLayout(0, 8));
        b.setOpaque(false);
        b.add(params, BorderLayout.NORTH);
        JPanel mid = new JPanel(new BorderLayout(0, 6));
        mid.setOpaque(false);
        mid.add(qsp, BorderLayout.CENTER);
        mid.add(new OperatorPalette(this::insertOperator), BorderLayout.SOUTH);
        b.add(mid, BorderLayout.CENTER);
        histRow.setBorder(new EmptyBorder(10, 32, 10, 24)); // Verlauf in der Kopfzeile: mehr Platz für Treffer
        head.add(histRow, BorderLayout.CENTER);
        builder.add(b, BorderLayout.CENTER);

        // Ergebnisse
        hitTable.getColumnModel().getColumn(0).setCellRenderer(new FScoreBarRenderer(100));
        hitTable.getColumnModel().getColumn(0).setPreferredWidth(150);
        hitTable.getColumnModel().getColumn(1).setPreferredWidth(120);
        hitTable.getColumnModel().getColumn(2).setPreferredWidth(480);
        hitTable.getColumnModel().getColumn(3).setPreferredWidth(140);
        hitTable.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showMarkup(); });
        hitTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) openDocument(); }
        });
        FGlassPanel results = new FGlassPanel("Treffer", FGlyph.SEARCH);
        results.add(hitTable.wrap(), BorderLayout.CENTER);
        openDoc.setToolTipText("Ausgewählten Treffer mit Filter, Markup, Highlight, Snippet und Tokens ansehen (auch Doppelklick)");
        openDoc.addActionListener(e -> openDocument());
        JPanel south = new JPanel(new BorderLayout(8, 0));
        south.setOpaque(false);
        south.setBorder(new EmptyBorder(6, 2, 0, 0));
        south.add(resultInfo, BorderLayout.CENTER);
        south.add(openDoc, BorderLayout.EAST);
        results.add(south, BorderLayout.SOUTH);

        markup.setContentType("text/html");
        markup.setEditable(false);
        markup.setBackground(new Color(0x0B0F14));
        markup.setText(html("<p class='dim'>Treffer auswählen, um das Dokument mit Hervorhebungen (CTX_DOC.MARKUP) zu sehen.</p>"));
        explainTree.setBackground(FTheme.PANEL);
        explainTree.setRowHeight(24);
        explainTree.setCellRenderer(new ExplainRenderer());
        rightTabs.addTab("Dokument", new FScrollPane(markup));
        rightTabs.addTab("Explain", new FScrollPane(explainTree));
        FGlassPanel right = new FGlassPanel();
        right.add(rightTabs, BorderLayout.CENTER);

        FSplitPane lower = new FSplitPane(JSplitPane.HORIZONTAL_SPLIT, results, right);
        lower.setResizeWeight(0.58);
        lower.setInitialRatio(0.58);
        FSplitPane vertical = new FSplitPane(JSplitPane.VERTICAL_SPLIT, builder, lower);
        vertical.setResizeWeight(0.5); // Größenänderungen auf Abfrage und Treffer verteilen
        vertical.setInitialRatio(0.5);
        JPanel c = new JPanel(new BorderLayout());
        c.setOpaque(false);
        c.setBorder(new EmptyBorder(12, 0, 0, 0));
        c.add(vertical, BorderLayout.CENTER);
        view.add(c, BorderLayout.CENTER);
    }

    private static String html(String body) {
        return "<html><head><style>body{font-family:Segoe UI,sans-serif;font-size:12px;color:#E6EEF5;background:#0B0F14;margin:10px}"
                + ".hit{background:#00B5AD;color:#0B0F14;font-weight:bold;padding:0 2px}"
                + ".dim{color:#8A9AAA}</style></head><body>" + body + "</body></html>";
    }

    private void insertOperator(String text) {
        try {
            int caret = query.getCaretPosition();
            String sel = query.getSelectedText();
            String ins = text;
            int cursorOffset = ins.indexOf('|');
            if (sel != null && cursorOffset >= 0) {
                ins = ins.replace("|", sel);
                query.replaceSelection("");
                caret = query.getCaretPosition();
                cursorOffset = -1;
            } else {
                ins = ins.replace("|", "");
            }
            query.getDocument().insertString(caret, ins, null);
            query.setCaretPosition(caret + (cursorOffset >= 0 ? cursorOffset : ins.length()));
            query.requestFocusInWindow();
        } catch (BadLocationException ignored) {
            // nicht erwartet
        }
    }

    private StudioContext ctx() { return StudioContext.get(); }

    private void loadIndexes() {
        loadIndexes(null);
    }

    private void loadIndexes(Runnable after) {
        if (!ctx().isConnected()) return;
        ctx().run("Indizes für Query-Labor", () -> new CtxIndexDao(ctx().getSession()).listIndexes(), list -> {
            indexes.clear();
            indexes.addAll(list);
            indexCombo.removeAllItems();
            for (CtxIndexInfo i : list) if (!i.policy) indexCombo.addItem(i); // Policies: kein CONTAINS/COUNT_HITS
            if (after != null) after.run();
        });
    }

    /** Treffer → Modul Dokumente. */
    public void setDocumentOpener(com.dan.ctxstudio.app.DocumentOpener opener) {
        this.documentOpener = opener;
    }

    private void openDocument() {
        int r = hitTable.getSelectedModelRow();
        CtxIndexInfo i = (CtxIndexInfo) indexCombo.getSelectedItem();
        if (documentOpener == null || r < 0 || i == null) return;
        if (i.type != CtxIndexType.CONTEXT) {
            FDialogs.info(view, "Dokumente", "Das Modul Dokumente arbeitet mit CONTEXT-Indizes (CTX_DOC).");
            return;
        }
        documentOpener.open(i.name, (String) hitModel.getRow(r)[3], query.getText().trim());
    }

    /** Index und Abfrage von außen setzen (z. B. aus dem Modul Dokumente) und ausführen. */
    public void openQuery(String index, String q) {
        query.setText(q == null ? "" : q);
        Runnable sel = () -> {
            for (int k = 0; k < indexCombo.getItemCount(); k++) {
                if (indexCombo.getItemAt(k).name.equals(index)) {
                    indexCombo.setSelectedIndex(k);
                    break;
                }
            }
            if (!query.getText().trim().isEmpty()) SwingUtilities.invokeLater(this::execute);
        };
        if (indexCombo.getItemCount() == 0) loadIndexes(sel);
        else sel.run();
    }

    private void indexChanged() {
        CtxIndexInfo i = (CtxIndexInfo) indexCombo.getSelectedItem();
        if (i == null) return;
        resetResults("Index gewechselt – noch keine Abfrage.");
        structured.setEnabled(i.type == CtxIndexType.CTXCAT);
        ctx().run("Spalten von " + i.table, () -> new CtxCatalogDao(ctx().getSession()).columns(i.table), cols -> {
            keyCombo.removeAllItems();
            keyCombo.addItem("(keiner)");
            columnTypes.clear();
            for (String[] c : cols) {
                columnTypes.put(c[0], c[1]);
                if (!c[0].equals(i.column) && !c[1].contains("LOB")) keyCombo.addItem(c[0]);
            }
            for (String[] c : cols) {
                String n = c[0].toUpperCase();
                if (n.equals("ID") || n.endsWith("_ID") || n.contains("TITLE") || n.contains("TITEL") || n.contains("NAME")) {
                    keyCombo.setSelectedItem(c[0]);
                    break;
                }
            }
        });
    }

    private String key() {
        Object k = keyCombo.getSelectedItem();
        return k == null || k.toString().startsWith("(") ? null : k.toString();
    }

    private int max() {
        try {
            return Math.max(1, Integer.parseInt(maxRows.getText().trim()));
        } catch (NumberFormatException e) {
            return 100;
        }
    }

    private void remember(String q) {
        for (int i = 1; i < history.getItemCount(); i++) if (q.equals(history.getItemAt(i))) return;
        history.insertItemAt(q, 1);
        if (history.getItemCount() > 30) history.removeItemAt(30);
    }

    private void execute() {
        final CtxIndexInfo i = (CtxIndexInfo) indexCombo.getSelectedItem();
        final String q = query.getText().trim();
        if (i == null || q.isEmpty()) {
            FDialogs.info(view, "Query-Labor", ctx().isConnected() ? "Bitte Index wählen und Abfrage eingeben." : "Bitte zuerst verbinden.");
            return;
        }
        remember(q);
        final String key = key();
        final int max = max();
        final boolean snip = snippets.isSelected();
        final String crit = structured.getText();
        final long t0 = System.currentTimeMillis();
        ctx().run("Abfrage auf " + i.name, () -> {
            CtxQueryDao dao = new CtxQueryDao(ctx().getSession());
            if (i.type == CtxIndexType.CTXCAT) return dao.catsearch(i.table, i.column, key, q, crit, max);
            if (i.type == CtxIndexType.CTXRULE) {
                throw new IllegalStateException("CTXRULE-Indizes werden mit MATCHES abgefragt (Modul Klassifikation).");
            }
            return dao.contains(i.table, i.column, columnTypes.get(i.column), key, i.name, q, max, snip);
        }, hits -> {
            List<Object[]> rows = new ArrayList<>();
            for (QueryHit h : hits) {
                String text = h.snippet != null ? h.snippet : (h.preview == null ? "" : h.preview);
                rows.add(new Object[]{h.score, h.key, text.replaceAll("<[^>]+>", "").replaceAll("\\s+", " ").trim(), h.rowid});
            }
            hitModel.setRows(rows);
            resultInfo.setText(hits.size() + " Treffer angezeigt  ·  " + (System.currentTimeMillis() - t0) + " ms"
                    + (hits.size() >= max ? "  ·  Limit erreicht" : ""));
            if (!rows.isEmpty()) hitTable.getSelectionModel().setSelectionInterval(0, 0);
            else markup.setText(html("<p class='dim'>Keine Treffer.</p>"));
        });
    }

    private void countHits() {
        final CtxIndexInfo i = (CtxIndexInfo) indexCombo.getSelectedItem();
        final String q = query.getText().trim();
        if (i == null || q.isEmpty()) return;
        ctx().run("COUNT_HITS", () -> new CtxQueryDao(ctx().getSession()).countHits(i.name, q),
                n -> resultInfo.setText(String.format("CTX_QUERY.COUNT_HITS: %,d Treffer insgesamt", n)));
    }

    private void showMarkup() {
        int r = hitTable.getSelectedModelRow();
        final CtxIndexInfo i = (CtxIndexInfo) indexCombo.getSelectedItem();
        if (r < 0 || i == null || i.type != CtxIndexType.CONTEXT) {
            if (r >= 0) markup.setText(html("<pre>" + esc(String.valueOf(hitModel.getRow(r)[2])) + "</pre>"));
            return;
        }
        final String rowid = (String) hitModel.getRow(r)[3];
        final String q = query.getText().trim();
        rightTabs.setSelectedIndex(0);
        ctx().run("Markup", () -> new CtxQueryDao(ctx().getSession()).markup(i.name, rowid, q), doc -> {
            String body = doc == null ? "" : doc;
            String lower = body.toLowerCase();
            if (lower.contains("<body")) {
                body = body.substring(lower.indexOf('>', lower.indexOf("<body")) + 1);
                int end = body.toLowerCase().lastIndexOf("</body");
                if (end > 0) body = body.substring(0, end);
            } else if (!lower.contains("<p") && !lower.contains("<br")) {
                body = "<div style='white-space:pre-wrap'>" + body.replace("\n", "<br>") + "</div>";
            }
            int hits = body.split("class=\"hit\"", -1).length - 1;
            markup.setText(html("<p class='dim'>" + hits + " Hervorhebungen · ROWID " + rowid + "</p>" + body));
            markup.setCaretPosition(0);
        }, err -> markup.setText(html("<p style='color:#E04058'>Markup nicht möglich: " + esc(err.getMessage()) + "</p>")));
    }

    private void explain() {
        final CtxIndexInfo i = (CtxIndexInfo) indexCombo.getSelectedItem();
        final String q = query.getText().trim();
        if (i == null || q.isEmpty()) return;
        ctx().run("Explain-Tabelle prüfen", () -> new CtxQueryDao(ctx().getSession()).explainTableExists(), exists -> {
            if (!exists) {
                if (!FDialogs.confirm(view, "Explain-Tabelle anlegen",
                        "Für CTX_QUERY.EXPLAIN wird die Tabelle " + CtxQueryDao.EXPLAIN_TABLE + " in deinem Schema benötigt. Jetzt anlegen?",
                        "Anlegen", false)) return;
            }
            ctx().run("Explain", () -> {
                CtxQueryDao d = new CtxQueryDao(ctx().getSession());
                if (!exists) d.createExplainTable();
                return d.explain(i.name, q);
            }, this::showExplain);
        });
    }

    private void showExplain(List<Object[]> rows) {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("Explain: " + query.getText().trim().replaceAll("\\s+", " "));
        Map<Long, DefaultMutableTreeNode> nodes = new HashMap<>();
        for (Object[] r : rows) {
            long id = (Long) r[0], parent = (Long) r[1];
            String op = r[2] + (r[3] != null ? " (" + r[3] + ")" : "") + (r[4] != null ? "  " + r[4] : "")
                    + (r[6] != null ? "   ≈ " + r[6] : "");
            DefaultMutableTreeNode n = new DefaultMutableTreeNode(op);
            nodes.put(id, n);
            DefaultMutableTreeNode p = nodes.get(parent);
            (p == null ? root : p).add(n);
        }
        explainModel.setRoot(root);
        for (int i = 0; i < explainTree.getRowCount(); i++) explainTree.expandRow(i);
        rightTabs.setSelectedIndex(1);
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** Explain-Knoten mit Operator-Glyph. */
    static class ExplainRenderer extends DefaultTreeCellRenderer {
        ExplainRenderer() {
            setBackgroundNonSelectionColor(FTheme.PANEL);
            setBackgroundSelectionColor(FTheme.alpha(FTheme.TEAL, 120));
            setTextNonSelectionColor(FTheme.TEXT);
            setTextSelectionColor(Color.WHITE);
            setBorderSelectionColor(FTheme.TEAL);
            setFont(FTheme.FONT_MONO.deriveFont(12f));
        }

        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean sel, boolean exp, boolean leaf, int row, boolean focus) {
            super.getTreeCellRendererComponent(tree, value, sel, exp, leaf, row, focus);
            String s = String.valueOf(value);
            FIcon g = s.startsWith("Explain") ? FGlyph.QUERY : s.startsWith("WORD") || s.startsWith("EQUIVALENCE") ? FGlyph.DOCUMENT
                    : s.startsWith("NEAR") || s.startsWith("WITHIN") ? FGlyph.SEARCH : FGlyph.TREE;
            setIcon(g.asSwingIcon(16));
            return this;
        }
    }

    @Override public String getId() { return "query"; }
    /** Treffer, Dokument- und Explain-Ansicht leeren – alte Ergebnisse gehören zum vorherigen Index. */
    private void resetResults(String info) {
        hitModel.clear();
        explainModel.setRoot(new DefaultMutableTreeNode("Noch kein Explain"));
        markup.setText(html("<p class='dim'>Treffer auswählen, um das Dokument mit Hervorhebungen (CTX_DOC.MARKUP) zu sehen.</p>"));
        resultInfo.setText(info);
    }

    @Override public String getTitle() { return "Query-Labor"; }
    @Override public FIcon getGlyph() { return FGlyph.QUERY; }
    @Override public JComponent getView() { return view; }

    @Override
    public void sessionChanged(CtxSession s) {
        indexCombo.removeAllItems();
        resetResults("Noch keine Abfrage.");
        keyCombo.removeAllItems();
        if (s != null) loadIndexes();
    }

    @Override
    public void shown() {
        if (ctx().isConnected() && indexCombo.getItemCount() == 0) loadIndexes();
    }
}
