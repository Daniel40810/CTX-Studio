package com.dan.ctxstudio.modules.home;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.app.StudioModule;
import com.dan.ctxstudio.dal.*;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.icons.FIcon;
import com.dan.ctxstudio.model.CtxIndexInfo;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Startseite: Begrüßung, Umgebungscheck, Kennzahlen, Schnellstart-Kacheln. */
public class HomeModule implements StudioModule {

    private final JPanel view = new JPanel(new BorderLayout());
    private final FStatCard cIdx = new FStatCard(FGlyph.INDEX, "Indizes");
    private final FStatCard cDocs = new FStatCard(FGlyph.DOCUMENT, "Dokumente");
    private final FStatCard cPend = new FStatCard(FGlyph.SYNC, "Pending");
    private final FStatCard cErr = new FStatCard(FGlyph.WARNING, "Fehler");
    private final FRowTableModel checks = new FRowTableModel("Prüfung", "Ergebnis", "Hinweis");
    private final Consumer<String> navigate;

    public HomeModule(Consumer<String> navigate) {
        this.navigate = navigate;
        view.setOpaque(false);
        view.setBorder(new EmptyBorder(22, 26, 16, 26));

        JPanel head = new JPanel(new BorderLayout(0, 4));
        head.setOpaque(false);
        head.add(FLabel.hero("Willkommen im CTX Studio Deluxe"), BorderLayout.NORTH);
        head.add(FLabel.dim("Oracle Text Laboratory — Indizes, Preferences, Abfragen und Analyse an einem Ort."), BorderLayout.CENTER);
        view.add(head, BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout(0, 16));
        content.setOpaque(false);
        content.setBorder(new EmptyBorder(18, 0, 0, 0));
        JPanel stats = new JPanel(new GridLayout(1, 4, 12, 0));
        stats.setOpaque(false);
        cPend.setAccent(FTheme.WARN);
        cErr.setAccent(FTheme.ERROR);
        for (FStatCard c : new FStatCard[]{cIdx, cDocs, cPend, cErr}) { c.setSubtitle("nicht verbunden"); stats.add(c); }
        content.add(stats, BorderLayout.NORTH);

        JPanel lower = new JPanel(new GridLayout(1, 2, 16, 0));
        lower.setOpaque(false);
        FGlassPanel quick = new FGlassPanel("Schnellstart", FGlyph.PLAY);
        JPanel tiles = new JPanel(new GridLayout(3, 2, 10, 10));
        tiles.setOpaque(false);
        tiles.add(new Tile(FGlyph.INDEX, "Index-Manager", "Indizes anlegen, syncen, optimieren", "index"));
        tiles.add(new Tile(FGlyph.QUERY, "Query-Labor", "CONTAINS bauen, Treffer & Markup", "query"));
        tiles.add(new Tile(FGlyph.PREFERENCES, "Preferences", "Lexer, Wordlist, Stoplists", "prefs"));
        tiles.add(new Tile(FGlyph.DOCUMENT, "Dokumente", "Filter, Gist, Themes", "docs"));
        tiles.add(new Tile(FGlyph.THESAURUS, "Thesaurus", "Begriffsgraph pflegen", "thes"));
        tiles.add(new Tile(FGlyph.CONSOLE, "SQL-Konsole", "Freies SQL/PLSQL", "console"));
        quick.add(tiles, BorderLayout.CENTER);
        lower.add(quick);

        FGlassPanel env = new FGlassPanel("Umgebungscheck", FGlyph.CHECK);
        FTable t = new FTable(checks);
        t.getColumnModel().getColumn(1).setCellRenderer(new FStatusBadgeRenderer());
        t.getColumnModel().getColumn(0).setPreferredWidth(170);
        t.getColumnModel().getColumn(1).setPreferredWidth(90);
        t.getColumnModel().getColumn(2).setPreferredWidth(280);
        env.add(t.wrap(), BorderLayout.CENTER);
        lower.add(env);
        content.add(lower, BorderLayout.CENTER);
        view.add(content, BorderLayout.CENTER);
    }

    private void refresh(CtxSession s) {
        if (s == null) {
            for (FStatCard c : new FStatCard[]{cIdx, cDocs, cPend, cErr}) { c.setValue(0); c.setSubtitle("nicht verbunden"); }
            checks.clear();
            return;
        }
        StudioContext.get().run("Übersicht laden", () -> {
            List<Object[]> rows = new ArrayList<>();
            rows.add(new Object[]{"Datenbank", "OK", s.getDbVersion()});
            rows.add(new Object[]{"Oracle Text", s.isCtxAvailable() ? "OK" : "FEHLT", s.isCtxAvailable() ? "CTXSYS Version " + s.getCtxVersion() : "CTX_USER_INDEXES nicht lesbar"});
            boolean ctxapp = Jdbc.count(s.getConnection(), "SELECT COUNT(*) FROM user_role_privs WHERE granted_role = 'CTXAPP'") > 0;
            rows.add(new Object[]{"Rolle CTXAPP", ctxapp ? "OK" : "WARN", ctxapp ? "erteilt" : "GRANT CTXAPP TO " + s.getUser() + " empfohlen"});
            boolean ddl = Jdbc.count(s.getConnection(), "SELECT COUNT(*) FROM all_tab_privs WHERE table_schema = 'CTXSYS' "
                    + "AND table_name = 'CTX_DDL' AND privilege = 'EXECUTE'") > 0 || ctxapp;
            rows.add(new Object[]{"EXECUTE CTX_DDL", ddl ? "OK" : "WARN", ddl ? "verfügbar" : "GRANT EXECUTE ON CTXSYS.CTX_DDL fehlt"});
            boolean job = Jdbc.count(s.getConnection(), "SELECT COUNT(*) FROM session_privs WHERE privilege IN ('CREATE JOB', 'CREATE ANY JOB')") > 0;
            rows.add(new Object[]{"CREATE JOB", job ? "OK" : "WARN", job ? "Wartungsjobs möglich" : "für geplante Sync/Optimize nötig"});
            List<CtxIndexInfo> idx = s.isCtxAvailable() ? new CtxIndexDao(s).listIndexes() : Collections.<CtxIndexInfo>emptyList();
            return new Object[]{rows, idx};
        }, r -> {
            @SuppressWarnings("unchecked") List<Object[]> rows = (List<Object[]>) r[0];
            @SuppressWarnings("unchecked") List<CtxIndexInfo> idx = (List<CtxIndexInfo>) r[1];
            checks.setRows(rows);
            long docs = 0, pend = 0, err = 0, ctxCount = 0, pol = 0;
            for (CtxIndexInfo i : idx) {
                if (i.policy) { pol++; continue; }
                docs += i.docCount; pend += i.pending; err += i.errors;
                if (i.type.name().equals("CONTEXT")) ctxCount++;
            }
            cIdx.setValue(idx.size() - pol);
            cIdx.setSubtitle(ctxCount + " CONTEXT" + (pol > 0 ? "  ·  " + pol + (pol == 1 ? " Policy" : " Policies") : ""));
            cDocs.setValue(docs);
            cDocs.setSubtitle("über alle Indizes");
            cPend.setValue(pend);
            cPend.setSubtitle(pend > 0 ? "Sync ausstehend" : "alles synchron");
            cErr.setValue(err);
            cErr.setSubtitle(err > 0 ? "CTX_USER_INDEX_ERRORS" : "keine Fehler");
        });
    }

    /** Klickbare Glas-Kachel mit Hover-Lift. */
    private class Tile extends JComponent {
        private final FIcon glyph;
        private final String title, text, target;
        private float hover, hoverTarget;
        private final Timer timer;

        Tile(FIcon glyph, String title, String text, String target) {
            this.glyph = glyph;
            this.title = title;
            this.text = text;
            this.target = target;
            setPreferredSize(new Dimension(200, 70));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            timer = new Timer(16, e -> {
                hover += (hoverTarget - hover) * 0.22f;
                if (Math.abs(hoverTarget - hover) < 0.004f) { hover = hoverTarget; ((Timer) e.getSource()).stop(); }
                repaint();
            });
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hoverTarget = 1; timer.start(); }
                @Override public void mouseExited(MouseEvent e) { hoverTarget = 0; timer.start(); }
                @Override public void mouseClicked(MouseEvent e) { navigate.accept(target); }
            });
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            FTheme.hints(g2);
            RoundRectangle2D r = new RoundRectangle2D.Float(4, 4 - hover * 2, getWidth() - 8, getHeight() - 8, 14, 14);
            FTheme.halo(g2, r, FTheme.TEAL, hover * 0.8f);
            FTheme.glass(g2, r, hover);
            Graphics2D gi = (Graphics2D) g2.create();
            gi.translate(16, (int) (r.getY() + (r.getHeight() - 28) / 2));
            glyph.paintGlyph(gi, 28);
            gi.dispose();
            g2.setFont(FTheme.FONT_BOLD);
            g2.setColor(FTheme.TEXT);
            g2.drawString(title, 56, (int) r.getY() + 26);
            g2.setFont(FTheme.FONT_SMALL);
            g2.setColor(FTheme.TEXT_DIM);
            g2.drawString(text, 56, (int) r.getY() + 44);
            g2.dispose();
        }
    }

    @Override public String getId() { return "home"; }
    @Override public String getTitle() { return "Start"; }
    @Override public FIcon getGlyph() { return FGlyph.HOME; }
    @Override public JComponent getView() { return view; }
    @Override public void sessionChanged(CtxSession s) { refresh(s); }
}
