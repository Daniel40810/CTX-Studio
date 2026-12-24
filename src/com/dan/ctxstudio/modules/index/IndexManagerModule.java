package com.dan.ctxstudio.modules.index;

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
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Index-Manager: alle Oracle-Text-Indizes des Schemas mit Status, Pending, Fehlern;
 * Sync/Optimize/Rebuild/Drop, Wizard, Reports (DDL, Describe, Size, Stats) und Wartungsjobs.
 */
public class IndexManagerModule implements StudioModule {

    private final JPanel view = new JPanel(new BorderLayout());
    private final IndexTableModel model = new IndexTableModel();
    private final FTable table = new FTable(model);
    private final FScoreBarRenderer pendingRenderer = new FScoreBarRenderer(1);
    private final JLabel summary = FLabel.dim("Nicht verbunden.");

    // Detail
    private final JLabel detailTitle = FLabel.title("Kein Index gewählt");
    private final JLabel detailSub = FLabel.dim(" ");
    private final FStatCard cardDocs = new FStatCard(FGlyph.DOCUMENT, "Dokumente");
    private final FStatCard cardPending = new FStatCard(FGlyph.SYNC, "Pending");
    private final FStatCard cardErrors = new FStatCard(FGlyph.WARNING, "Fehler");
    private final FLiquidGauge pendingGauge = new FLiquidGauge();
    private final FLiquidGauge fragGauge = new FLiquidGauge();
    private final FRowTableModel objectsModel = new FRowTableModel("Klasse", "Objekt / Attribut", "Wert");
    private final FCodeEditor ddlEditor = new FCodeEditor();
    private final JTextArea describeText = monoArea();
    private final JTextArea sizeText = monoArea();
    private final FRowTableModel errorModel = new FRowTableModel("Zeitpunkt", "Textkey", "Fehler");
    private final FRowTableModel jobModel = new FRowTableModel("Job", "Aktion", "Intervall", "Aktiv", "Status", "Letzter Lauf", "Nächster Lauf");
    private final FTable jobTable = new FTable(jobModel);
    private final JTabbedPane tabs = FTabbedPaneUI.create();
    private final List<FButton> indexActions = new ArrayList<>();
    private CtxIndexInfo current;
    /** Von außen gewünschter Index (Dashboard), wird nach dem nächsten Laden gewählt. */
    private String pendingSelect;
    /** Index, für den nach dem Laden der Dialog Optimieren aufgehen soll (vom Dashboard). */
    private String pendingOptimize;
    private com.dan.ctxstudio.app.DocumentOpener documentOpener;
    private final JLabel ddlHint = FLabel.dim("CTX_REPORT.CREATE_INDEX_SCRIPT — inkl. aller Preferences");

    public IndexManagerModule() {
        view.setOpaque(false);
        view.setBorder(new EmptyBorder(16, 18, 12, 18));
        view.add(header(), BorderLayout.NORTH);

        table.getColumnModel().getColumn(1).setCellRenderer(new FStatusBadgeRenderer());
        table.getColumnModel().getColumn(3).setCellRenderer(new FStatusBadgeRenderer());
        table.getColumnModel().getColumn(5).setCellRenderer(pendingRenderer);
        int[] widths = {170, 90, 200, 110, 80, 130, 60, 120};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) select();
        });
        FGlassPanel listCard = new FGlassPanel("Indizes", FGlyph.INDEX);
        listCard.add(table.wrap(), BorderLayout.CENTER);
        listCard.add(summary, BorderLayout.SOUTH);
        summary.setBorder(new EmptyBorder(8, 2, 0, 0));

        FSplitPane split = new FSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCard, detail());
        split.setResizeWeight(0.55);
        split.setInitialRatio(0.56);
        JPanel c = new JPanel(new BorderLayout());
        c.setOpaque(false);
        c.setBorder(new EmptyBorder(12, 0, 0, 0));
        c.add(split, BorderLayout.CENTER);
        view.add(c, BorderLayout.CENTER);
        updateActions();
    }

    private static JTextArea monoArea() {
        JTextArea a = new JTextArea();
        a.setEditable(false);
        a.setFont(FTheme.mono(12f));
        a.setBackground(new Color(0x0B0F14));
        a.setForeground(FTheme.TEXT);
        a.setCaretColor(FTheme.TEAL);
        a.setMargin(new Insets(8, 10, 8, 10));
        return a;
    }

    private JComponent header() {
        JPanel h = new JPanel(new BorderLayout());
        h.setOpaque(false);
        JPanel t = new JPanel(new BorderLayout(0, 2));
        t.setOpaque(false);
        t.add(FLabel.hero("Index-Manager"), BorderLayout.NORTH);
        t.add(FLabel.dim("CONTEXT · CTXCAT · CTXRULE — anlegen, synchronisieren, optimieren, überwachen"), BorderLayout.CENTER);
        h.add(t, BorderLayout.WEST);
        FToolbar tb = new FToolbar();
        tb.add(button("Neu", FGlyph.PLUS, FButtonVariant.PRIMARY, false, this::create));
        tb.add(button("Aktualisieren", FGlyph.REFRESH, FButtonVariant.GHOST, false, this::reload));
        tb.separator();
        tb.add(button("Sync", FGlyph.SYNC, FButtonVariant.GHOST, true, this::sync));
        tb.add(button("Optimieren", FGlyph.OPTIMIZE, FButtonVariant.GHOST, true, this::optimize));
        tb.add(button("Rebuild", FGlyph.REBUILD, FButtonVariant.GHOST, true, this::rebuild));
        tb.add(button("Planen", FGlyph.CLOCK, FButtonVariant.GHOST, true, this::schedule));
        tb.add(button("Löschen", FGlyph.TRASH, FButtonVariant.DANGER, true, this::drop));
        h.add(tb, BorderLayout.EAST);
        return h;
    }

    private FButton button(String text, FIcon g, FButtonVariant v, boolean needsIndex, Runnable r) {
        FButton b = new FButton(text, g, v);
        b.addActionListener(e -> r.run());
        if (needsIndex) indexActions.add(b);
        return b;
    }

    private JComponent detail() {
        FGlassPanel card = new FGlassPanel();
        JPanel head = new JPanel(new BorderLayout(0, 2));
        head.setOpaque(false);
        head.add(detailTitle, BorderLayout.NORTH);
        head.add(detailSub, BorderLayout.CENTER);
        head.setBorder(new EmptyBorder(4, 4, 8, 4));
        card.add(head, BorderLayout.NORTH);

        // Übersicht
        JPanel over = new JPanel(new BorderLayout(0, 12));
        over.setOpaque(false);
        JPanel cards = new JPanel(new GridLayout(1, 3, 10, 0));
        cards.setOpaque(false);
        cardErrors.setAccent(FTheme.ERROR);
        cardPending.setAccent(FTheme.WARN);
        cards.add(cardDocs);
        cards.add(cardPending);
        cards.add(cardErrors);
        JPanel gauges = new JPanel(new GridLayout(2, 1, 0, 8));
        gauges.setOpaque(false);
        pendingGauge.setLabel("Pending-Anteil");
        pendingGauge.setWarnThreshold(0.2);
        fragGauge.setLabel("Fragmentierung ($I)");
        fragGauge.setWarnThreshold(0.5);
        fragGauge.setValueText("nicht gemessen");
        gauges.add(pendingGauge);
        JPanel fragRow = new JPanel(new BorderLayout(8, 0));
        fragRow.setOpaque(false);
        fragRow.add(fragGauge, BorderLayout.CENTER);
        FButton measure = button("Messen", FGlyph.SEARCH, FButtonVariant.GHOST, true, this::measureFragmentation);
        JPanel mWrap = new JPanel(new GridBagLayout());
        mWrap.setOpaque(false);
        mWrap.add(measure);
        fragRow.add(mWrap, BorderLayout.EAST);
        gauges.add(fragRow);
        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.setOpaque(false);
        top.add(cards, BorderLayout.NORTH);
        top.add(gauges, BorderLayout.CENTER);
        over.add(top, BorderLayout.NORTH);
        FTable objTable = new FTable(objectsModel);
        objTable.getColumnModel().getColumn(0).setPreferredWidth(110);
        objTable.getColumnModel().getColumn(1).setPreferredWidth(170);
        JPanel objWrap = new JPanel(new BorderLayout(0, 6));
        objWrap.setOpaque(false);
        objWrap.add(FLabel.caption("Preferences & Attribute"), BorderLayout.NORTH);
        objWrap.add(objTable.wrap(), BorderLayout.CENTER);
        over.add(objWrap, BorderLayout.CENTER);
        tabs.addTab("Übersicht", over);

        // DDL
        JPanel ddl = new JPanel(new BorderLayout(0, 6));
        ddl.setOpaque(false);
        ddlEditor.setEditable(false);
        ddl.add(ddlEditor.wrap(), BorderLayout.CENTER);
        FToolbar dt = new FToolbar();
        FButton copy = new FButton("Kopieren", FGlyph.EXPORT, FButtonVariant.GHOST);
        copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(ddlEditor.getText()), null));
        dt.add(copy);
        dt.add(ddlHint);
        ddl.add(dt, BorderLayout.SOUTH);
        tabs.addTab("DDL", ddl);

        tabs.addTab("Beschreibung", new FScrollPane(describeText));

        JPanel size = new JPanel(new BorderLayout(0, 6));
        size.setOpaque(false);
        size.add(new FScrollPane(sizeText), BorderLayout.CENTER);
        FToolbar st = new FToolbar();
        st.add(button("Index-Statistik (INDEX_STATS)", FGlyph.CHART, FButtonVariant.GHOST, true, this::indexStats));
        st.add(FLabel.dim("kann bei großen Indizes lange dauern"));
        size.add(st, BorderLayout.SOUTH);
        tabs.addTab("Größe", size);

        FTable errTable = new FTable(errorModel);
        errTable.getColumnModel().getColumn(0).setPreferredWidth(140);
        errTable.getColumnModel().getColumn(1).setPreferredWidth(140);
        errTable.getColumnModel().getColumn(2).setPreferredWidth(400);
        errTable.setToolTipText("Doppelklick öffnet das Dokument im Modul Dokumente");
        errTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() != 2 || documentOpener == null || current == null) return;
                int r = errTable.getSelectedModelRow();
                Object key = r < 0 ? null : errorModel.getRow(r)[1];
                if (key != null) documentOpener.open(current.name, key.toString(), null);
            }
        });
        tabs.addTab("Fehler", errTable.wrap());

        JPanel jobs = new JPanel(new BorderLayout(0, 6));
        jobs.setOpaque(false);
        jobs.add(jobTable.wrap(), BorderLayout.CENTER);
        jobTable.getColumnModel().getColumn(3).setCellRenderer(new FStatusBadgeRenderer());
        jobTable.getColumnModel().getColumn(4).setCellRenderer(new FStatusBadgeRenderer());
        FToolbar jt = new FToolbar();
        jt.setLayout(new FWrapLayout(FlowLayout.LEFT, 6, 4)); // in der schmalen Detailspalte passen die vier Knöpfe nicht in eine Zeile
        jt.add(button("Neuer Job", FGlyph.PLUS, FButtonVariant.GHOST, true, this::schedule));
        FButton run = new FButton("Jetzt ausführen", FGlyph.PLAY, FButtonVariant.GHOST);
        run.addActionListener(e -> jobAction("run"));
        FButton toggle = new FButton("Aktiv an/aus", FGlyph.GEAR, FButtonVariant.GHOST);
        toggle.addActionListener(e -> jobAction("toggle"));
        FButton del = new FButton("Job löschen", FGlyph.TRASH, FButtonVariant.DANGER);
        del.addActionListener(e -> jobAction("drop"));
        jt.add(run);
        jt.add(toggle);
        jt.add(del);
        jobs.add(jt, BorderLayout.SOUTH);
        tabs.addTab("Jobs", jobs);

        tabs.addChangeListener(e -> loadTab());
        card.add(tabs, BorderLayout.CENTER);
        return card;
    }

    // ------------------------------------------------------------ Laden

    private StudioContext ctx() { return StudioContext.get(); }

    private CtxIndexDao dao() { return new CtxIndexDao(ctx().getSession()); }

    public void reload() {
        if (!ctx().isConnected()) return;
        final String keep = pendingSelect != null ? pendingSelect : current == null ? null : current.name;
        pendingSelect = null;
        ctx().run("Indizes laden", () -> dao().listIndexes(), list -> {
            model.setData(list);
            pendingRenderer.setMax(model.maxPending());
            long docs = 0, pend = 0, err = 0;
            int pol = 0;
            for (CtxIndexInfo i : list) { docs += i.docCount; pend += i.pending; err += i.errors; if (i.policy) pol++; }
            summary.setText(String.format("%d Indizes%s  ·  %,d Dokumente  ·  %,d pending  ·  %,d Fehler", list.size() - pol,
                    pol > 0 ? " + " + pol + (pol == 1 ? " Policy" : " Policies") : "", docs, pend, err));
            if (keep != null) {
                for (int i = 0; i < list.size(); i++) {
                    if (list.get(i).name.equals(keep)) {
                        int v = table.convertRowIndexToView(i);
                        table.getSelectionModel().setSelectionInterval(v, v);
                        if (keep.equals(pendingOptimize)) {
                            pendingOptimize = null;
                            SwingUtilities.invokeLater(this::optimize);
                        }
                        return;
                    }
                }
            }
            if (!list.isEmpty() && table.getSelectedRow() < 0) table.getSelectionModel().setSelectionInterval(0, 0);
            if (list.isEmpty()) showIndex(null);
        });
        loadJobs();
    }

    private void select() {
        int r = table.getSelectedModelRow();
        showIndex(r < 0 ? null : model.get(r));
    }

    private void showIndex(CtxIndexInfo i) {
        current = i;
        updateActions();
        ddlEditor.setText("");
        describeText.setText("");
        sizeText.setText("");
        errorModel.clear();
        objectsModel.clear();
        fragGauge.setValue(0);
        fragGauge.setValueText("nicht gemessen");
        if (i == null) {
            detailTitle.setText("Kein Index gewählt");
            detailSub.setText(" ");
            cardDocs.setValue(0);
            cardPending.setValue(0);
            cardErrors.setValue(0);
            pendingGauge.setValue(0);
            return;
        }
        detailTitle.setText(i.name);
        detailSub.setText(i.policy ? "Policy für CTX_DOC.POLICY_*  ·  keine Indextabellen, keine Index-Aktionen"
                : i.type.indextype + "  ·  " + i.table + "." + i.column + "  ·  Sync: " + i.syncDisplay());
        ddlHint.setText(i.policy ? "CTX_REPORT.CREATE_POLICY_SCRIPT — inkl. aller Preferences"
                : "CTX_REPORT.CREATE_INDEX_SCRIPT — inkl. aller Preferences");
        cardDocs.setValue(i.docCount);
        cardDocs.setSubtitle(i.partitions > 0 ? "DocIDs in " + i.partitions + " Partitionen" : "indizierte DocIDs");
        cardPending.setValue(i.pending);
        cardPending.setSubtitle(i.pending > 0 ? "Sync empfohlen" : "aktuell");
        cardErrors.setValue(i.errors);
        cardErrors.setSubtitle(i.errors > 0 ? "siehe Reiter Fehler" : "keine");
        double ratio = i.docCount + i.pending == 0 ? 0 : (double) i.pending / (i.docCount + i.pending);
        pendingGauge.setValue(ratio);
        pendingGauge.setValueText(String.format("%.1f %%", ratio * 100));
        loadTab();
    }

    private void loadTab() {
        final CtxIndexInfo i = current;
        if (i == null || !ctx().isConnected()) return;
        int t = tabs.getSelectedIndex();
        switch (t) {
            case 0:
                ctx().run("Preferences von " + i.name, () -> {
                    List<Object[]> rows = new ArrayList<>();
                    for (String[] o : dao().indexObjects(i.name)) rows.add(new Object[]{o[0], o[1], ""});
                    for (String[] v : dao().indexValues(i.name)) rows.add(new Object[]{v[0], "  " + v[1], v[2]});
                    return rows;
                }, objectsModel::setRows, err -> SqlLog.warn("Index-Objekte nicht lesbar: " + err.getMessage()));
                break;
            case 1:
                ctx().run("DDL von " + i.name, () -> i.policy ? dao().createPolicyScript(i.name) : dao().createIndexScript(i.name), s -> {
                    ddlEditor.setText(s == null ? "" : s.trim());
                    ddlEditor.setCaretPosition(0);
                });
                break;
            case 2:
                ctx().run("Beschreibung von " + i.name, () -> i.policy ? dao().describePolicy(i.name) : dao().describeIndex(i.name), s -> {
                    describeText.setText(s);
                    describeText.setCaretPosition(0);
                });
                break;
            case 3:
                if (i.policy) { sizeText.setText("Policies haben keine Indextabellen – keine Größe."); break; }
                ctx().run("Größe von " + i.name, () -> dao().segmentSummary(i.name) + dao().indexSize(i.name), s -> {
                    sizeText.setText(s);
                    sizeText.setCaretPosition(0);
                });
                break;
            case 4:
                ctx().run("Fehler von " + i.name, () -> {
                    List<Object[]> rows = new ArrayList<>();
                    for (CtxIndexError e : dao().errors(i.name)) rows.add(new Object[]{e.timestamp, e.textKey, e.text});
                    return rows;
                }, errorModel::setRows);
                break;
            case 5:
                loadJobs();
                break;
            default:
                break;
        }
    }

    private void loadJobs() {
        if (!ctx().isConnected()) return;
        ctx().run("Wartungsjobs laden", () -> new CtxSchedulerDao(ctx().getSession()).jobs(), jobModel::setRows,
                err -> SqlLog.warn("Scheduler-Jobs nicht lesbar: " + err.getMessage()));
    }

    private void updateActions() {
        boolean on = current != null && !current.policy && ctx().isConnected();
        for (FButton b : indexActions) b.setEnabled(on);
    }

    // ------------------------------------------------------------ Aktionen

    private Window owner() { return SwingUtilities.getWindowAncestor(view); }

    private void create() {
        create(null);
    }

    /** Öffnet den Index-Wizard mit vorgewählter Preference (aus dem Preferences-Baukasten). */
    public void createWith(String prefClass, String qualified) {
        create(w -> w.preselect(prefClass, qualified));
    }

    /** Öffnet den Index-Wizard mit mehreren vorgewählten Einträgen {Klasse → OWNER.NAME} (z. B. nach „Vorlage anwenden“). */
    public void createWithAll(java.util.Map<String, String> selection) {
        create(w -> selection.forEach(w::preselect));
    }

    private void create(java.util.function.Consumer<CreateIndexWizard> prepare) {
        if (!ctx().isConnected()) { ctx().run("", () -> null, x -> { }); return; }
        ctx().run("Katalog laden", () -> {
            CtxCatalogDao c = new CtxCatalogDao(ctx().getSession());
            return new Object[]{c.tables(), c.preferencesByClass()};
        }, data -> {
            @SuppressWarnings("unchecked") List<String> tables = (List<String>) data[0];
            @SuppressWarnings("unchecked") Map<String, List<String>> prefs = (Map<String, List<String>>) data[1];
            CreateIndexWizard w = new CreateIndexWizard(owner(), tables, prefs);
            if (prepare != null) prepare.accept(w);
            if (w.showDialog()) {
                String ddl = w.getDdl();
                ctx().run("Index anlegen", () -> { dao().create(ddl); return null; }, x -> {
                    SqlLog.ok("Index angelegt.");
                    reload();
                });
            }
        });
    }

    private void sync() {
        if (current == null) return;
        final String idx = current.name;
        FTextField mem = new FTextField("", 10);
        mem.setPlaceholder("z. B. 50M");
        FTextField par = new FTextField("", 6);
        FDialog d = new FDialog(owner(), "Synchronisieren – " + idx);
        d.setLogo(FGlyph.SYNC);
        d.getBody().add(new com.dan.ctxstudio.app.Forms()
                .full(FLabel.dim(current.pending + " Zeilen ausstehend (CTX_USER_PENDING bzw. DR$…$C ab COMPATIBLE 20)"))
                .add("Memory", mem).add("Parallel", par).panel());
        d.addOkCancel("Sync starten");
        if (!d.showDialog()) return;
        int p = 0;
        try { p = par.getText().trim().isEmpty() ? 0 : Integer.parseInt(par.getText().trim()); } catch (NumberFormatException ignored) { }
        final int parallel = p;
        ctx().run("Sync " + idx, () -> { dao().sync(idx, mem.getText(), parallel); return null; }, x -> {
            SqlLog.ok("Index " + idx + " synchronisiert.");
            reload();
        });
    }

    private void optimize() {
        if (current == null) return;
        final String idx = current.name;
        OptimizeDialog d = new OptimizeDialog(owner(), idx);
        if (!d.showDialog()) return;
        ctx().run("Optimize " + idx + " (" + d.getMode() + ")", () -> {
            dao().optimize(idx, d.getMode(), d.getMaxTime(), d.getToken(), d.getTokenType());
            return null;
        }, x -> {
            SqlLog.ok("Index " + idx + " optimiert (" + d.getMode() + ").");
            reload();
        });
    }

    private void rebuild() {
        if (current == null) return;
        final String idx = current.name;
        String params = FDialogs.input(view, "Rebuild – " + idx,
                "Optionale PARAMETERS für ALTER INDEX … REBUILD (z. B. replace lexer my_lexer), leer = Standard:", "");
        if (params == null) return;
        if (!FDialogs.confirm(view, "Rebuild bestätigen", "Index " + idx + " wird komplett neu aufgebaut. "
                + "Während des Rebuilds sind Abfragen eingeschränkt. Fortfahren?", "Rebuild", true)) return;
        ctx().run("Rebuild " + idx, () -> { dao().rebuild(idx, params); return null; }, x -> {
            SqlLog.ok("Index " + idx + " neu aufgebaut.");
            reload();
        });
    }

    private void drop() {
        if (current == null) return;
        final String idx = current.name;
        if (!FDialogs.confirm(view, "Index löschen", "Index " + idx + " und alle DR$-Tabellen werden unwiderruflich gelöscht. "
                + "Das DDL kannst du vorher im Reiter DDL sichern.", "Endgültig löschen", true)) return;
        ctx().run("Drop " + idx, () -> { dao().drop(idx, false); return null; }, x -> {
            SqlLog.ok("Index " + idx + " gelöscht.");
            current = null;
            reload();
        }, err -> {
            if (FDialogs.confirm(view, "Drop fehlgeschlagen", err.getMessage() + "\n\nMit DROP INDEX … FORCE erneut versuchen?", "FORCE", true)) {
                ctx().run("Drop FORCE " + idx, () -> { dao().drop(idx, true); return null; }, x -> { current = null; reload(); });
            }
        });
    }

    private void schedule() {
        if (current == null) return;
        ScheduleDialog d = new ScheduleDialog(owner(), current.name);
        if (!d.showDialog()) return;
        ctx().run("Job " + d.getJobName() + " anlegen", () -> {
            new CtxSchedulerDao(ctx().getSession()).createJob(d.getJobName(), d.getPlsqlAction(), d.getInterval());
            return null;
        }, x -> {
            SqlLog.ok("Wartungsjob " + d.getJobName() + " angelegt.");
            tabs.setSelectedIndex(5);
            loadJobs();
        });
    }

    private void jobAction(String what) {
        int r = jobTable.getSelectedModelRow();
        if (r < 0) return;
        Object[] row = jobModel.getRow(r);
        final String job = (String) row[0];
        final boolean enabled = "TRUE".equalsIgnoreCase(String.valueOf(row[3]));
        CtxSchedulerDao s = new CtxSchedulerDao(ctx().getSession());
        if ("drop".equals(what) && !FDialogs.confirm(view, "Job löschen", "Job " + job + " löschen?", "Löschen", true)) return;
        ctx().run("Job " + job + " " + what, () -> {
            if ("run".equals(what)) s.runJob(job);
            else if ("toggle".equals(what)) s.setEnabled(job, !enabled);
            else s.dropJob(job);
            return null;
        }, x -> loadJobs());
    }

    private void measureFragmentation() {
        if (current == null) return;
        final String idx = current.name;
        fragGauge.setValueText("messe …");
        ctx().run("Fragmentierung " + idx, () -> dao().fragmentation(idx), r -> {
            long rows = r[0], tokens = r[1];
            double frag = rows == 0 ? 0 : 1.0 - (double) tokens / rows;
            fragGauge.setValue(frag);
            fragGauge.setValueText(String.format("%.0f %%  (%,d Zeilen / %,d Tokens)", frag * 100, rows, tokens));
            if (frag > 0.5) SqlLog.warn(idx + ": hohe Fragmentierung – OPTIMIZE FULL oder REBUILD empfohlen.");
        }, err -> {
            fragGauge.setValueText("nicht messbar");
            SqlLog.warn("Fragmentierung nicht messbar: " + err.getMessage());
        });
    }

    private void indexStats() {
        if (current == null) return;
        final String idx = current.name;
        sizeText.setText("INDEX_STATS läuft …");
        ctx().run("INDEX_STATS " + idx, () -> dao().indexStats(idx), s -> {
            sizeText.setText(s);
            sizeText.setCaretPosition(0);
        });
    }

    /**
     * Wählt einen Index aus (z. B. vom Dashboard). Ist er nicht in der geladenen Liste, wird er nach dem
     * nächsten Laden gewählt – beim ersten Öffnen des Moduls lädt {@link #shown()}, sonst lädt diese Methode neu.
     */
    public void openIndex(String name) {
        openIndex(name, null);
    }

    /** Wie {@link #openIndex(String)}, zusätzlich mit Reiter (Titel, z. B. „Fehler“). */
    public void openIndex(String name, String tab) {
        if (name == null) return;
        if (tab != null) {
            for (int t = 0; t < tabs.getTabCount(); t++) if (tab.equals(tabs.getTitleAt(t))) tabs.setSelectedIndex(t);
        }
        for (int i = 0; i < model.getRowCount(); i++) {
            if (!name.equals(model.get(i).name)) continue;
            int v = table.convertRowIndexToView(i);
            if (v >= 0) {
                table.getSelectionModel().setSelectionInterval(v, v);
                table.scrollRectToVisible(table.getCellRect(v, 0, true));
            }
            return;
        }
        pendingSelect = name;
        if (model.getRowCount() > 0) reload();
    }

    /** Wählt den Index und öffnet den Dialog Optimieren (vom Dashboard); ist die Liste noch leer, nach dem Laden. */
    public void optimizeIndex(String name) {
        if (name == null) return;
        pendingOptimize = name;
        openIndex(name);
        if (current != null && name.equals(current.name)) {
            pendingOptimize = null;
            SwingUtilities.invokeLater(this::optimize);
        }
    }

    // ------------------------------------------------------------ StudioModule

    /** Fehlerliste → Modul Dokumente. */
    public void setDocumentOpener(com.dan.ctxstudio.app.DocumentOpener opener) {
        this.documentOpener = opener;
    }

    @Override public String getId() { return "index"; }
    @Override public String getTitle() { return "Index-Manager"; }
    @Override public FIcon getGlyph() { return FGlyph.INDEX; }
    @Override public JComponent getView() { return view; }

    @Override
    public void sessionChanged(CtxSession s) {
        current = null;
        model.setData(Collections.emptyList());
        jobModel.clear();
        showIndex(null);
        summary.setText(s == null ? "Nicht verbunden." : "Lade …");
        if (s != null) reload();
    }

    @Override
    public void shown() {
        if (ctx().isConnected() && model.getRowCount() == 0) reload();
    }
}
