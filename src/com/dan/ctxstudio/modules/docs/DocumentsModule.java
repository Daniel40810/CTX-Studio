package com.dan.ctxstudio.modules.docs;

import com.dan.ctxstudio.app.DocumentOpener;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.app.StudioModule;
import com.dan.ctxstudio.dal.*;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.icons.FIcon;
import com.dan.ctxstudio.model.*;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Dokumente (Stufe D1): Basistabelle eines CONTEXT-Index blättern – mit Status je Zeile (indexiert, ausstehend,
 * Fehler, nicht im Index) – und je Dokument CTX_DOC.FILTER, MARKUP, HIGHLIGHT, SNIPPET und TOKENS.
 * Rechts Steckbrief des Index und das Live-SQL des aktuellen Reiters.
 */
public class DocumentsModule implements StudioModule {

    private static final int PAGE = 200;
    private static final String ALL_ROWS = "Alle Zeilen";
    private static final String PROBLEMS = "Nur Probleme";

    private final JPanel view = new JPanel(new BorderLayout());
    private final FComboBox<CtxIndexInfo> indexCombo = new FComboBox<>();
    private final FTextField queryField = new FTextField("", 14);
    private final FCheckBox filterList = new FCheckBox("Liste filtern");
    private final FComboBox<String> statusCombo = new FComboBox<>(new String[]{ALL_ROWS, PROBLEMS});
    private final FRowTableModel listModel = new FRowTableModel("Status", "Schlüssel", "Vorschau", "Score")
            .types(String.class, String.class, String.class, Integer.class);
    private final FTable listTable = new FTable(listModel);
    private final JLabel listInfo = FLabel.dim("Bitte zuerst verbinden.");
    private final FButton moreBtn = new FButton("Weitere laden", FGlyph.PLUS, FButtonVariant.GHOST);
    private final FGlassPanel docCard = new FGlassPanel("Dokument", FGlyph.DOCUMENT);
    private final JTabbedPane tabs = FTabbedPaneUI.create();
    private final JEditorPane profile = DocView.htmlPane();
    private final FCodeEditor liveSql = new FCodeEditor();

    private final TextTab textTab = new TextTab(this);
    private final MarkupTab markupTab = new MarkupTab(this);
    private final HighlightTab highlightTab = new HighlightTab(this);
    private final SnippetTab snippetTab = new SnippetTab(this);
    private final TokensTab tokensTab = new TokensTab(this);
    private final AnalysisTab analysisTab = new AnalysisTab(this);
    private final List<DocTab> allTabs = Arrays.asList(textTab, markupTab, highlightTab, snippetTab, tokensTab, analysisTab);

    private final List<DocRow> rows = new ArrayList<>();
    private DocSource source;
    private DocRequest current;
    private String query = "";
    private int seq;
    private int listSeq;
    private boolean adjusting;
    private long total;
    /** Wartet auf den Index/die Liste: aus Query-Labor oder Fehlerliste geöffnetes Dokument. */
    private String pendingIndex;
    private String pendingRowid;
    private BiConsumer<String, String> queryOpener;

    private volatile String plainKey;
    private volatile String plainText;

    public DocumentsModule() {
        view.setOpaque(false);
        view.setBorder(new EmptyBorder(16, 18, 12, 18));
        view.add(header(), BorderLayout.NORTH);

        FSplitPane right = new FSplitPane(JSplitPane.VERTICAL_SPLIT, profileCard(), sqlCard());
        right.setResizeWeight(0.55);
        right.setInitialRatio(0.55);
        FSplitPane inner = new FSplitPane(JSplitPane.HORIZONTAL_SPLIT, documentCard(), right);
        inner.setResizeWeight(1.0);
        FSplitPane outer = new FSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCard(), inner);
        outer.setResizeWeight(0.0);
        placeDividers(outer, inner);
        JPanel c = new JPanel(new BorderLayout());
        c.setOpaque(false);
        c.setBorder(new EmptyBorder(12, 0, 0, 0));
        c.add(outer, BorderLayout.CENTER);
        view.add(c, BorderLayout.CENTER);
        clearAll("Bitte zuerst verbinden.");
    }

    /**
     * Beide Teiler beim ersten Anzeigen nacheinander setzen: erst links die Liste (450 px), dann rechts
     * Steckbrief/Live-SQL (340 px). Einzeln per invokeLater gesetzt, rechnet der innere sonst mit einer
     * veralteten Breite.
     */
    private void placeDividers(FSplitPane outer, FSplitPane inner) {
        final boolean[] done = {false};
        view.addHierarchyListener(e -> {
            if (done[0] || (e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) == 0 || !view.isShowing()) return;
            SwingUtilities.invokeLater(() -> {
                if (done[0] || outer.getWidth() <= 0) return;
                done[0] = true;
                outer.setDividerLocation(Math.min(400, outer.getWidth() * 3 / 10));
                outer.validate();
                inner.setDividerLocation(Math.max(360, inner.getWidth() - 300 - inner.getDividerSize()));
            });
        });
    }

    /** Verbindung zum Query-Labor: (Index, Abfrage). */
    public void setQueryOpener(BiConsumer<String, String> opener) {
        this.queryOpener = opener;
    }

    /** Für andere Module: so öffnet man ein Dokument hier. */
    public DocumentOpener opener(Consumer<String> navigator) {
        return (index, rowid, q) -> {
            navigator.accept(getId());
            open(index, rowid, q);
        };
    }

    // ================================================================== Aufbau

    private JComponent header() {
        JPanel h = new JPanel(new BorderLayout());
        h.setOpaque(false);
        JPanel t = new JPanel(new BorderLayout(0, 2));
        t.setOpaque(false);
        t.add(FLabel.hero("Dokumente"), BorderLayout.NORTH);
        t.add(FLabel.dim("CTX_DOC — was Oracle Text in einem Dokument sieht: Filter, Markup, Highlight, Snippet, Tokens, Analyse"), BorderLayout.CENTER);
        h.add(t, BorderLayout.WEST);
        FToolbar tb = new FToolbar();
        FButton toQuery = new FButton("Im Query-Labor", FGlyph.QUERY, FButtonVariant.GHOST);
        toQuery.setToolTipText("Index und Abfrage im Query-Labor öffnen");
        toQuery.addActionListener(e -> {
            if (queryOpener != null && source != null) queryOpener.accept(source.index, queryField.getText().trim());
        });
        FButton reload = new FButton("", FGlyph.REFRESH, FButtonVariant.GHOST);
        reload.setToolTipText("Indexliste und Dokumente neu laden");
        reload.addActionListener(e -> loadIndexes());
        tb.add(toQuery);
        tb.add(reload);
        h.add(tb, BorderLayout.EAST);
        return h;
    }

    private JComponent listCard() {
        FGlassPanel card = new FGlassPanel("Dokumente", FGlyph.INDEX);
        card.setMinimumSize(new Dimension(260, 200));
        indexCombo.addActionListener(e -> { if (!adjusting) indexChanged(); });
        queryField.setPlaceholder("Abfrage (CONTAINS), Enter sucht");
        queryField.setToolTipText("Wird für Markup, Highlight und Snippet verwendet – und filtert die Liste, wenn „Liste filtern“ an ist");
        queryField.addActionListener(e -> search());
        FButton go = new FButton("Suchen", FGlyph.SEARCH, FButtonVariant.PRIMARY);
        go.setToolTipText("Abfrage übernehmen (Enter im Feld genügt auch)");
        go.addActionListener(e -> search());
        filterList.setSelected(true);
        filterList.setOpaque(false);
        filterList.setToolTipText("Nur Dokumente zeigen, die die Abfrage treffen (nach Score sortiert)");
        filterList.addActionListener(e -> search());
        statusCombo.setToolTipText("Nur Zeilen, die ausstehen, Fehler haben oder nicht im Index sind");
        statusCombo.addActionListener(e -> { if (!adjusting) reloadList(null); });

        JPanel q = new JPanel(new BorderLayout(6, 0));
        q.setOpaque(false);
        q.add(queryField, BorderLayout.CENTER);
        q.add(go, BorderLayout.EAST);
        JPanel opts = new JPanel(new BorderLayout(8, 0));
        opts.setOpaque(false);
        opts.add(filterList, BorderLayout.WEST);
        opts.add(statusCombo, BorderLayout.CENTER);
        JPanel top = new JPanel(new GridLayout(3, 1, 0, 6));
        top.setOpaque(false);
        top.add(indexCombo);
        top.add(q);
        top.add(opts);
        top.setBorder(new EmptyBorder(0, 0, 8, 0));
        card.add(top, BorderLayout.NORTH);

        listTable.getColumnModel().getColumn(0).setCellRenderer(new FStatusBadgeRenderer());
        listTable.getColumnModel().getColumn(0).setPreferredWidth(128);
        listTable.getColumnModel().getColumn(0).setMinWidth(124);
        listTable.getColumnModel().getColumn(0).setMaxWidth(140);
        listTable.getColumnModel().getColumn(1).setPreferredWidth(76);
        listTable.getColumnModel().getColumn(2).setPreferredWidth(250);
        listTable.getColumnModel().getColumn(3).setPreferredWidth(56);
        listTable.getColumnModel().getColumn(3).setMaxWidth(66);
        listTable.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting() && !adjusting) selectionChanged(); });
        card.add(listTable.wrap(), BorderLayout.CENTER);

        moreBtn.setVisible(false);
        moreBtn.addActionListener(e -> loadMore());
        JPanel south = new JPanel(new BorderLayout(6, 0));
        south.setOpaque(false);
        south.setBorder(new EmptyBorder(8, 2, 0, 0));
        south.add(listInfo, BorderLayout.CENTER);
        south.add(moreBtn, BorderLayout.EAST);
        card.add(south, BorderLayout.SOUTH);
        return card;
    }

    private JComponent documentCard() {
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT); // eine Zeile, auch wenn es eng wird
        for (DocTab t : allTabs) tabs.addTab(t.title(), t.view);
        tabs.setToolTipTextAt(0, "CTX_DOC.FILTER – Text nach Datastore und Filter");
        tabs.setToolTipTextAt(1, "CTX_DOC.MARKUP – Dokument mit hervorgehobenen Treffern");
        tabs.setToolTipTextAt(2, "CTX_DOC.HIGHLIGHT – Fundstellen als Offset/Länge");
        tabs.setToolTipTextAt(3, "CTX_DOC.SNIPPET – Kurzauszug rund um die Treffer");
        tabs.setToolTipTextAt(4, "CTX_DOC.TOKENS – Wörter, wie der Lexer sie bildet");
        tabs.setToolTipTextAt(5, "Sprache, Stämme, Nominalphrasen, Wortarten, Entitäten, Sentiment – für das Dokument oder eigenen Text");
        tabs.addChangeListener(e -> ensureVisible());
        docCard.add(tabs, BorderLayout.CENTER);
        docCard.setMinimumSize(new Dimension(360, 200)); // breite Werkzeugleisten dürfen die Teiler nicht blockieren
        return docCard;
    }

    private JComponent profileCard() {
        FGlassPanel card = new FGlassPanel("Steckbrief", FGlyph.INDEX);
        card.setMinimumSize(new Dimension(200, 120));
        card.add(new FScrollPane(profile), BorderLayout.CENTER);
        return card;
    }

    private JComponent sqlCard() {
        FGlassPanel card = new FGlassPanel("Live-SQL", FGlyph.SCRIPT);
        liveSql.setEditable(false);
        card.add(liveSql.wrap(), BorderLayout.CENTER);
        FToolbar tb = new FToolbar();
        FButton copy = new FButton("Kopieren", FGlyph.EXPORT, FButtonVariant.GHOST);
        copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(liveSql.getText()), null));
        tb.add(copy);
        tb.add(FLabel.dim("läuft so auch in der SQL-Konsole (DBMS_OUTPUT)"));
        card.add(tb, BorderLayout.SOUTH);
        return card;
    }

    // ================================================================== Ablauf

    private StudioContext ctx() { return StudioContext.get(); }

    CtxDocDao dao() { return new CtxDocDao(ctx().getSession()); }

    private void loadIndexes() {
        if (!ctx().isConnected()) return;
        final String keep = pendingIndex != null ? pendingIndex : source != null ? source.index : null;
        ctx().run("Indizes für Dokumente", () -> new CtxIndexDao(ctx().getSession()).listIndexes(), list -> {
            adjusting = true;
            indexCombo.removeAllItems();
            CtxIndexInfo select = null;
            for (CtxIndexInfo i : list) {
                if (i.policy || i.type != CtxIndexType.CONTEXT) continue; // CTX_DOC arbeitet mit CONTEXT-Indizes
                indexCombo.addItem(i);
                if (i.name.equals(keep)) select = i;
            }
            if (select != null) indexCombo.setSelectedItem(select);
            adjusting = false;
            if (indexCombo.getItemCount() == 0) clearAll("Keine CONTEXT-Indizes im Schema.");
            else indexChanged();
        });
    }

    private void indexChanged() {
        final CtxIndexInfo i = (CtxIndexInfo) indexCombo.getSelectedItem();
        if (i == null) return;
        if (pendingIndex != null && !pendingIndex.equals(i.name)) pendingRowid = null;
        pendingIndex = null;
        query = queryField.getText().trim(); // Feldinhalt gilt, auch wenn noch nicht mit Enter bestätigt
        source = null;
        rows.clear();
        listModel.clear();
        select(null);
        listInfo.setText("lädt …");
        ctx().run("Dokumentquelle " + i.name, () -> dao().source(i), s -> {
            if (indexCombo.getSelectedItem() != i) return;
            source = s;
            updateProfile();
            reloadList(pendingRowid);
        }, err -> {
            listInfo.setText("Nicht lesbar: " + DocView.shortError(err));
            profile.setText(DocView.error(DocView.shortError(err)));
        });
    }

    private void search() {
        query = queryField.getText().trim();
        if (source == null) return;
        if (filterList.isSelected() || listFiltered) reloadList(current == null ? null : current.rowid());
        else refreshDocument();
    }

    /** Liste wird gerade mit einer Abfrage gefiltert (dann muss sie beim Ausschalten neu geladen werden). */
    private boolean listFiltered;

    private void reloadList(final String selectRowid) {
        if (source == null) return;
        final DocSource s = source;
        final String q = filterList.isSelected() ? query : "";
        final boolean problems = PROBLEMS.equals(statusCombo.getSelectedItem());
        final int ls = ++listSeq;
        listInfo.setText("lädt …");
        ctx().run("Dokumente von " + s.index, () -> {
            CtxDocDao.Page p = dao().list(s, q, problems, 0, PAGE);
            DocRow extra = null;
            if (selectRowid != null && p.rows.stream().noneMatch(r -> r.rowid.equals(selectRowid))) extra = dao().byRowid(s, selectRowid);
            return new Object[]{p, extra};
        }, res -> {
            if (ls != listSeq || source != s) return;
            CtxDocDao.Page p = (CtxDocDao.Page) res[0];
            DocRow extra = (DocRow) res[1];
            listFiltered = !q.isEmpty();
            rows.clear();
            if (extra != null) rows.add(extra);
            rows.addAll(p.rows);
            total = p.total;
            fillTable();
            pendingRowid = null;
            int sel = 0;
            if (selectRowid != null) {
                for (int k = 0; k < rows.size(); k++) if (rows.get(k).rowid.equals(selectRowid)) sel = k;
            }
            if (rows.isEmpty()) select(null);
            else {
                int v = listTable.convertRowIndexToView(sel);
                listTable.getSelectionModel().setSelectionInterval(v, v);
                listTable.scrollRectToVisible(listTable.getCellRect(v, 0, true));
            }
        }, err -> {
            if (ls != listSeq) return;
            listInfo.setText("Fehler: " + DocView.shortError(err));
            rows.clear();
            listModel.clear();
            select(null);
        });
    }

    private void loadMore() {
        if (source == null) return;
        final DocSource s = source;
        final String q = filterList.isSelected() ? query : "";
        final boolean problems = PROBLEMS.equals(statusCombo.getSelectedItem());
        final int offset = rows.size();
        final int ls = listSeq;
        ctx().run("Weitere Dokumente", () -> dao().list(s, q, problems, offset, PAGE), p -> {
            if (ls != listSeq || source != s) return;
            rows.addAll(p.rows);
            total = p.total;
            adjusting = true;
            int sel = listTable.getSelectedRow();
            fillTable();
            if (sel >= 0) listTable.getSelectionModel().setSelectionInterval(sel, sel);
            adjusting = false;
        });
    }

    private void fillTable() {
        List<Object[]> data = new ArrayList<>();
        for (DocRow r : rows) data.add(new Object[]{r.status, r.displayKey(), r.displayPreview(), r.score});
        boolean wasAdjusting = adjusting;
        adjusting = true;
        listModel.setRows(data);
        adjusting = wasAdjusting;
        String what = listFiltered ? "Treffer" : PROBLEMS.equals(statusCombo.getSelectedItem()) ? "Problemzeilen" : "Zeilen";
        listInfo.setText(rows.isEmpty() ? "Keine " + what + "."
                : String.format("%,d von %,d %s", Math.min(rows.size(), total), total, what));
        moreBtn.setVisible(rows.size() < total);
    }

    private void selectionChanged() {
        int r = listTable.getSelectedModelRow();
        select(r < 0 || r >= rows.size() ? null : rows.get(r));
    }

    private void select(DocRow row) {
        seq++;
        current = row == null || source == null ? null : new DocRequest(source, row, query, seq);
        for (DocTab t : allTabs) {
            t.documentChanged();
            t.invalidate();
        }
        docCard.setTitle(row == null ? "Dokument" : "Dokument " + row.displayKey()
                + (row.label != null && !row.label.trim().isEmpty() ? "  ·  " + DocView.collapse(row.label) : ""));
        updateProfile();
        ensureVisible();
    }

    /** Neue Abfrage für dasselbe Dokument: Reiter neu laden. */
    private void refreshDocument() {
        if (current == null) return;
        seq++;
        current = new DocRequest(current.source, current.row, query, seq);
        ensureVisible();
    }

    private void ensureVisible() {
        Component c = tabs.getSelectedComponent();
        for (DocTab t : allTabs) if (t.view == c) t.ensure(current);
    }

    // ================================================================== für die Reiter

    <T> void run(DocTab tab, DocRequest r, String what, Callable<T> task, Consumer<T> ok) {
        ctx().run(what, task, v -> {
            if (r.seq == seq) ok.accept(v);
        }, err -> {
            if (r.seq == seq) tab.failed(err);
        });
    }

    /** Wie {@link #run}, aber ohne Bindung an ein Dokument (Analyse mit eigenem Text). */
    <T> void runFree(DocTab tab, String what, Callable<T> task, Consumer<T> ok) {
        ctx().run(what, task, ok, tab::failed);
    }

    void refreshTab(DocTab tab) {
        tab.invalidate();
        if (tabs.getSelectedComponent() == tab.view) tab.ensure(current);
    }

    void setLiveSql(String s) {
        liveSql.setText(s);
        liveSql.setCaretPosition(0);
    }

    String cachedPlain(DocRequest r) {
        String k = r.index() + "|" + r.rowid();
        return k.equals(plainKey) ? plainText : null;
    }

    void cachePlain(DocRequest r, String text) {
        plainText = text;
        plainKey = r.index() + "|" + r.rowid();
    }

    /** Fundstelle aus Highlight im Reiter Text zeigen. */
    void showInText(long offset1, long length) {
        if (current == null) return;
        tabs.setSelectedComponent(textTab.view);
        textTab.reveal(current, offset1, length);
        textTab.ensure(current);
    }

    /** Token aus dem Reiter Tokens als Abfrage übernehmen und im Markup zeigen. */
    void searchFor(String q) {
        queryField.setText(q);
        query = q;
        tabs.setSelectedComponent(markupTab.view);
        if (filterList.isSelected()) reloadList(current == null ? null : current.rowid());
        else refreshDocument();
    }

    // ================================================================== Öffnen von außen

    /** Dokument eines Index öffnen (aus Query-Labor oder Fehlerliste); Abfrage darf null sein. */
    public void open(String index, String rowid, String q) {
        queryField.setText(q == null ? "" : q);
        query = queryField.getText().trim();
        pendingIndex = index;
        pendingRowid = rowid;
        CtxIndexInfo sel = (CtxIndexInfo) indexCombo.getSelectedItem();
        if (sel != null && sel.name.equals(index) && source != null) {
            pendingIndex = null;
            reloadList(rowid);
            return;
        }
        for (int k = 0; k < indexCombo.getItemCount(); k++) {
            if (indexCombo.getItemAt(k).name.equals(index)) {
                indexCombo.setSelectedIndex(k); // löst indexChanged aus
                return;
            }
        }
        loadIndexes(); // Liste noch nicht geladen
    }

    // ================================================================== Steckbrief

    private void updateProfile() {
        DocSource s = source;
        if (s == null) {
            profile.setText(DocView.message(ctx().isConnected() ? "Index wählen." : "Bitte zuerst verbinden."));
            return;
        }
        StringBuilder b = new StringBuilder();
        b.append("<h3>Index ").append(DocView.esc(s.index)).append("</h3>");
        row(b, "Tabelle", "<code>" + DocView.esc(s.table + "." + s.column) + "</code> " + DocView.esc(nvl(s.columnType)));
        row(b, "Schlüssel", s.pk.isEmpty() ? "ROWID (kein Primärschlüssel)" : DocView.esc(String.join(", ", s.pk)));
        if (s.labelColumn != null) row(b, "Bezeichnung", DocView.esc(s.labelColumn));
        row(b, "Datastore", DocView.esc(s.datastore()) + "<br><span class='dim'>" + DocView.esc(s.datastoreHint()) + "</span>");
        for (String[] v : s.values) {
            if (!"DATASTORE".equals(v[0]) && !"FILTER".equals(v[0])) continue;
            row(b, "", "<span class='dim'>" + DocView.esc(v[1].toLowerCase()) + " = </span>" + DocView.esc(v[2]));
        }
        for (String cls : new String[]{"FILTER", "LEXER", "SECTION_GROUP", "WORDLIST", "STOPLIST", "STORAGE"}) {
            String o = s.objects.get(cls);
            if (o != null) row(b, label(cls), DocView.esc(o));
        }
        if (s.partitions > 0) row(b, "Partitionen", s.partitions + " (lokal partitioniert)");
        b.append("<h3>Bestand</h3>");
        row(b, "Zeilen", String.format("%,d", s.rows));
        row(b, "im Index", String.format("%,d", s.indexed) + (s.indexed < s.rows ? " <span class='warn'>(" + String.format("%,d", s.rows - s.indexed) + " fehlen)</span>" : ""));
        row(b, "ausstehend", s.pending > 0 ? "<span class='warn'>" + String.format("%,d", s.pending) + "</span> – Sync im Index-Manager" : "0");
        row(b, "Fehler", s.errors > 0 ? "<span class='err'>" + String.format("%,d", s.errors) + "</span>" : "0");
        DocRequest r = current;
        if (r != null) {
            DocRow d = r.row;
            b.append("<h3>Dokument</h3>");
            row(b, "Schlüssel", DocView.esc(d.displayKey()));
            row(b, "ROWID", "<code>" + DocView.esc(d.rowid) + "</code>");
            row(b, "Status", statusHtml(d.status));
            if (d.size != null) row(b, "Größe", String.format("%,d", d.size) + ("BLOB".equalsIgnoreCase(s.columnType) ? " Bytes" : " Zeichen"));
            if (d.score != null) row(b, "Score", String.valueOf(d.score));
            if (d.errorText != null) row(b, "Fehlertext", "<span class='err'>" + DocView.esc(d.errorText) + "</span>");
            if (DocRow.MISSING.equals(d.status)) {
                b.append("<p class='dim'>Die Zeile steht nicht in der DOCID-Tabelle des Index. Häufig fehlt ein Sync, "
                        + "oder das Dokument wurde beim Indizieren übersprungen.</p>");
            }
        }
        profile.setText(DocView.html(b.toString()));
        profile.setCaretPosition(0);
    }

    private static String statusHtml(String st) {
        String cls = DocRow.ERROR.equals(st) ? "err" : DocRow.PENDING.equals(st) ? "warn" : DocRow.MISSING.equals(st) ? "mag" : "ok";
        return "<span class='" + cls + "'>" + DocView.esc(st) + "</span>";
    }

    /** Eintrag untereinander (Bezeichnung klein darüber) – passt auch in die schmale rechte Spalte. */
    private static void row(StringBuilder b, String k, String v) {
        if (k.isEmpty()) b.append("<div class='v2'>").append(v).append("</div>");
        else b.append("<div class='k'>").append(DocView.esc(k.toUpperCase())).append("</div><div class='v'>").append(v).append("</div>");
    }

    private static String label(String cls) {
        switch (cls) {
            case "SECTION_GROUP": return "Section Group";
            case "WORDLIST": return "Wordlist";
            case "STOPLIST": return "Stoplist";
            case "STORAGE": return "Storage";
            case "LEXER": return "Lexer";
            default: return "Filter";
        }
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private void clearAll(String msg) {
        source = null;
        rows.clear();
        listModel.clear();
        listInfo.setText(msg);
        moreBtn.setVisible(false);
        select(null);
        profile.setText(DocView.message(msg));
    }

    // ================================================================== StudioModule

    @Override public String getId() { return "docs"; }
    @Override public String getTitle() { return "Dokumente"; }
    @Override public FIcon getGlyph() { return FGlyph.DOCUMENT; }
    @Override public JComponent getView() { return view; }

    @Override
    public void sessionChanged(CtxSession s) {
        adjusting = true;
        indexCombo.removeAllItems();
        adjusting = false;
        plainKey = null;
        plainText = null;
        analysisTab.sessionReset();
        clearAll(s == null ? "Bitte zuerst verbinden." : "lädt …");
        if (s != null) loadIndexes();
    }

    @Override
    public void shown() {
        if (ctx().isConnected() && indexCombo.getItemCount() == 0) loadIndexes();
    }
}
