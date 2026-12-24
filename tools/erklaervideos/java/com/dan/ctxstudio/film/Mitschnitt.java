package com.dan.ctxstudio.film;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Rectangle;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.sql.Connection;
import java.sql.Driver;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicProgressBarUI;

import com.dan.ctxstudio.app.CtxStudio;
import com.dan.ctxstudio.app.MainFrame;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxCatalogDao;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.dal.CtxDashboardDao;
import com.dan.ctxstudio.dal.CtxDocDao;
import com.dan.ctxstudio.dal.CtxEntityDao;
import com.dan.ctxstudio.dal.CtxIndexDao;
import com.dan.ctxstudio.dal.CtxIndexDetailDao;
import com.dan.ctxstudio.dal.CtxPreferenceDao;
import com.dan.ctxstudio.dal.CtxQueryDao;
import com.dan.ctxstudio.dal.CtxSectionGroupDao;
import com.dan.ctxstudio.dal.CtxSentimentDao;
import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.dal.CtxStoplistDao;
import com.dan.ctxstudio.dal.CtxThesDao;
import com.dan.ctxstudio.dal.DriverLoader;
import com.dan.ctxstudio.dal.Jdbc;
import com.dan.ctxstudio.dal.ProfileStore;
import com.dan.ctxstudio.model.ConnectionProfile;
import com.dan.ctxstudio.model.CtxIndexInfo;
import com.dan.ctxstudio.model.CtxIndexType;
import com.dan.ctxstudio.model.CtxPreference;
import com.dan.ctxstudio.model.DocRow;
import com.dan.ctxstudio.model.DocSource;
import com.dan.ctxstudio.model.EntityPolicy;
import com.dan.ctxstudio.model.IndexDetail;
import com.dan.ctxstudio.model.QueryHit;
import com.dan.ctxstudio.model.RuleIndex;

/**
 * Startet CTX Studio unverändert und zeichnet auf, was die Datenbank antwortet; daraus entstehen die Erklärvideos.
 * Nach dem Verbinden mit CTX_DEMO stellt der Mitschnitt von selbst alle Fragen, die in den Folgen vorkommen, und
 * nimmt dazu die Beispieltabellen mit. Er liest nur; geschrieben wird allein CTXS_EXPLAIN, wie bei jedem „Explain“.
 * Aufruf: tools\erklaervideos\mitschnitt.cmd, für die Folgen E08 bis E10 danach mitschnitt_staffel3.cmd ({@link MitschnittStaffel3}).
 */
public final class Mitschnitt {

    static final String BENUTZER = "CTX_DEMO";

    /** Abfragen für die Folgen „Suchen im Query-Labor“, „Dokumente“ und „Thesaurus“. */
    static final String[] ABFRAGEN = {
        "leuchtturm", "insel", "hafen", "leuchtturm AND insel", "leuchtturm AND hafen", "leuchtturm AND (insel OR hafen)", "leuchtturm NOT insel",
        "leuchtturm ACCUM insel", "leuchtturm*3 ACCUM insel", "NEAR((leuchtturm, insel), 5)", "NEAR((leuchtturm, insel), 10)", "?leuchtrum",
        "FUZZY(leuchtrum, 60, 100, W)", "?leuchturm", "FUZZY(leuchturm, 60, 100, W)", "$leuchtturm", "leucht%", "(leuchtturm) > 5", "SYN(leuchtturm, KUESTE)", "NT(seezeichen, 1, KUESTE)",
        "NT(schiff, 2, KUESTE)", "schiff", "sturmflut", "mandränke", "SYN(sturmflut, KUESTE)", "sturm OR wind OR nebel", "sturm", "fähre", "deich", "nebel"};
    private static final List<String> SUCHINDIZES = List.of("ORT_DOSSIER_IX", "MELDUNG_IX", "LEUCHTTURM_IX", "SAGE_IX", "ORT_TEXT_IX", "DOKUMENT_IX");

    private final Aufnahme aufnahme;
    private final MainFrame fenster;
    private final JLabel zeile = new JLabel("Bitte im Studio mit " + BENUTZER + " verbinden.");
    private final JLabel zaehler = new JLabel(" ");
    private final JProgressBar balken = new JProgressBar();
    private final JFrame anzeige = new JFrame("Mitschnitt für die Erklärvideos");
    private final boolean staffel3;
    private boolean gelaufen;
    private CtxSession sitzung;
    private Connection c;

    private Mitschnitt(Aufnahme aufnahme, MainFrame fenster, boolean staffel3) {
        this.staffel3 = staffel3;
        this.aufnahme = aufnahme;
        this.fenster = fenster;
        zeile.setFont(zeile.getFont().deriveFont(Font.BOLD, 15f));
        zeile.setForeground(new Color(0xF4EBD6));
        zaehler.setForeground(new Color(0xB7C4CE));
        JLabel[] alle = {zeile, zaehler};
        javax.swing.JPanel p = new javax.swing.JPanel(new BorderLayout(0, 8));
        p.setBackground(new Color(0x0B1A28));
        p.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        balken.setUI(new BasicProgressBarUI());
        balken.setBorderPainted(false);
        balken.setBackground(new Color(0x1D3346));
        balken.setForeground(new Color(0xE3B34C));
        balken.setPreferredSize(new Dimension(100, 10));
        p.add(alle[0], BorderLayout.NORTH);
        javax.swing.JPanel mitte = new javax.swing.JPanel(new BorderLayout());
        mitte.setOpaque(false);
        mitte.add(balken, BorderLayout.NORTH);
        p.add(mitte, BorderLayout.CENTER);
        p.add(alle[1], BorderLayout.SOUTH);
        anzeige.setContentPane(p);
        anzeige.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        anzeige.setAlwaysOnTop(true);
        anzeige.setSize(new Dimension(560, 140));
        Rectangle r = fenster.getGraphicsConfiguration().getBounds();
        anzeige.setLocation(r.x + r.width - 600, r.y + r.height - 240);
        anzeige.setVisible(true);
        StudioContext.get().addSessionListener(this::verbunden);
    }

    public static void main(String[] args) throws Exception {
        File ziel = new File(args.length > 0 ? args[0] : "tools/erklaervideos/daten/mitschnitt.jsonl");
        boolean staffel3 = args.length > 1 && "staffel3".equals(args[1]);
        Aufnahme a = new Aufnahme(ziel);
        treiberEinhaengen(a);
        SwingUtilities.invokeLater(() -> {
            CtxStudio.installDefaults();
            MainFrame f = new MainFrame();
            CtxStudio.registerModules(f);
            f.show("home");
            f.setExtendedState(f.getExtendedState() | Frame.MAXIMIZED_BOTH);
            f.setVisible(true);
            new Mitschnitt(a, f, staffel3);
        });
    }

    /** Das Programm holt sich seinen Treiber aus dem Vorrat von DriverLoader; dort liegt danach der mit Mitschnitt. */
    @SuppressWarnings("unchecked")
    static void treiberEinhaengen(Aufnahme a) throws Exception {
        Set<String> wege = new LinkedHashSet<>(List.of(""));
        for (ConnectionProfile p : new ProfileStore().load()) {
            wege.add(p.getDriverJar() == null ? "" : p.getDriverJar().trim());
        }
        Field f = DriverLoader.class.getDeclaredField("CACHE");
        f.setAccessible(true);
        Map<String, Driver> vorrat = (Map<String, Driver>) f.get(null);
        for (String w : wege) {
            try {
                Driver echt = DriverLoader.load(w);
                synchronized (DriverLoader.class) {
                    vorrat.put(w, a.treiber(echt));
                }
            } catch (Exception e) {
                System.err.println("Treiber „" + w + "“: " + e.getMessage());
            }
        }
    }

    // ------------------------------------------------------------------ Ablauf

    private void verbunden(CtxSession s) {
        if (gelaufen) {
            return;
        }
        if (s == null) {
            aufnahme.verwerfen();
            zeile.setText("Bitte im Studio mit " + BENUTZER + " verbinden.");
            return;
        }
        if (!BENUTZER.equalsIgnoreCase(s.getUser())) {
            zeile.setText("Das ist " + s.getUser() + ". Bitte trennen und mit " + BENUTZER + " verbinden.");
            return; // was von diesem Benutzer kam, wird beim Trennen verworfen
        }
        try {
            aufnahme.freigeben();
        } catch (IOException e) {
            zeile.setText("Datei nicht schreibbar: " + aufnahme.datei());
            return;
        }
        gelaufen = true;
        sitzung = s;
        c = s.getConnection();
        Thread t = new Thread(this::aufnehmen, "mitschnitt");
        t.setDaemon(true);
        t.start();
    }

    private void aufnehmen() {
        long t0 = System.currentTimeMillis();
        aufnahme.notiz("benutzer", sitzung.getUser() + " · " + sitzung.getDbVersion() + " · Oracle Text " + sitzung.getCtxVersion());
        List<Abschnitt> abschnitte = staffel3 ? new MitschnittStaffel3(this, sitzung).abschnitte() : abschnitte();
        SwingUtilities.invokeLater(() -> balken.setMaximum(abschnitte.size()));
        for (int i = 0; i < abschnitte.size(); i++) {
            abschnitt(i, abschnitte.get(i));
        }
        long sekunden = (System.currentTimeMillis() - t0) / 1000;
        aufnahme.notiz("ende", aufnahme.anzahl() + " Antworten in " + sekunden + " s");
        System.out.println("Fertig: " + aufnahme.anzahl() + " Antworten, " + aufnahme.fehler() + " davon Fehlermeldungen, " + sekunden + " s");
        SwingUtilities.invokeLater(() -> {
            balken.setValue(balken.getMaximum());
            zeile.setText("Fertig. Du kannst das Studio jetzt schließen.");
            zaehler.setText(String.format(Locale.GERMANY, "%,d Antworten, %.1f MB in %s", aufnahme.anzahl(), aufnahme.datei().length() / 1048576.0, aufnahme.datei().getName()));
        });
    }

    private List<Abschnitt> abschnitte() {
        List<CtxIndexInfo> indizes = new ArrayList<>();
        return List.of(
                new Abschnitt("Alle Module öffnen", () -> module("index", "prefs", "query", "docs", "thes", "classify", "textanalyse", "dashboard", "home")),
                new Abschnitt("Indizes", () -> indizes(indizes)),
                new Abschnitt("Abfragen im Query-Labor", () -> abfragen(indizes)),
                new Abschnitt("Dokumente", () -> dokumente(indizes)),
                new Abschnitt("Preferences", this::preferences),
                new Abschnitt("Thesaurus", this::thesaurus),
                new Abschnitt("Klassifikation und Textanalyse", this::analyse),
                new Abschnitt("Dashboard", () -> dashboard(indizes)),
                new Abschnitt("Beispieltabellen", this::tabellen));
    }

    interface Teil {
        void los() throws Exception;
    }

    record Abschnitt(String name, Teil teil) {
    }

    private void abschnitt(int fertig, Abschnitt a) {
        aufnahme.notiz("abschnitt", a.name());
        SwingUtilities.invokeLater(() -> {
            zeile.setText("Mitschnitt läuft: " + a.name());
            balken.setValue(fertig);
        });
        versuch(a.name(), a.teil());
    }

    void notiz(String art, String text) {
        aufnahme.notiz(art, text);
    }

    /** Ab hier steht auch in der Datei, was schon einmal gleich gefragt und beantwortet wurde. */
    void vergessen() {
        aufnahme.vergessen();
    }

    /** Ein Fehler in einem Teil hält die übrigen nicht auf; er steht ohnehin im Mitschnitt. */
    void versuch(String was, Teil teil) {
        try {
            teil.los();
        } catch (Throwable t) {
            Throwable u = t.getCause() != null && t instanceof java.util.concurrent.ExecutionException ? t.getCause() : t;
            System.err.println(was + ": " + String.valueOf(u.getMessage()).lines().findFirst().orElse(u.toString()));
        }
        SwingUtilities.invokeLater(() -> zaehler.setText(String.format(Locale.GERMANY, "%,d Antworten, zuletzt: %s", aufnahme.anzahl(), was)));
    }

    /** Alle Aufrufe laufen auf dem Datenbank-Thread des Programms, wie sonst auch. */
    <T> T db(Callable<T> c) throws Exception {
        return sitzung.submit(c).get();
    }

    /** Wartet, bis das Programm nichts mehr nachlädt. */
    private void ruhe() throws Exception {
        for (int ruhig = 0, vorher = -1; ruhig < 4;) {
            Thread.sleep(150);
            db(() -> null);
            SwingUtilities.invokeAndWait(() -> { });
            int jetzt = aufnahme.anzahl();
            ruhig = jetzt == vorher ? ruhig + 1 : 0;
            vorher = jetzt;
        }
    }

    // ------------------------------------------------------------------ Teile

    void module(String... kennungen) throws Exception {
        ruhe();
        for (String id : kennungen) {
            versuch("Modul " + id, () -> {
                SwingUtilities.invokeAndWait(() -> fenster.show(id));
                ruhe();
            });
        }
    }

    private void indizes(List<CtxIndexInfo> liste) throws Exception {
        CtxIndexDao d = new CtxIndexDao(sitzung);
        liste.addAll(db(d::listIndexes));
        for (CtxIndexInfo i : liste) {
            versuch(i.name + " Objekte", () -> db(() -> d.indexObjects(i.name)));
            versuch(i.name + " Attribute", () -> db(() -> d.indexValues(i.name)));
            versuch(i.name + " Skript", () -> db(() -> i.policy ? d.createPolicyScript(i.name) : d.createIndexScript(i.name)));
            versuch(i.name + " Beschreibung", () -> db(() -> i.policy ? d.describePolicy(i.name) : d.describeIndex(i.name)));
            if (i.policy) {
                continue;
            }
            versuch(i.name + " Fehler", () -> db(() -> d.errors(i.name)));
            versuch(i.name + " Belegung", () -> db(() -> d.segmentSummary(i.name)));
            versuch(i.name + " Größe", () -> db(() -> d.indexSize(i.name)));
            if (i.type == CtxIndexType.CONTEXT) {
                versuch(i.name + " Statistik", () -> db(() -> d.indexStats(i.name)));
                versuch(i.name + " Fragmentierung", () -> db(() -> d.fragmentation(i.name)));
            }
        }
        versuch("Fehlerliste", () -> db(() -> d.errors(null)));
    }

    private void abfragen(List<CtxIndexInfo> liste) throws Exception {
        CtxQueryDao d = new CtxQueryDao(sitzung);
        CtxCatalogDao k = new CtxCatalogDao(sitzung);
        boolean explain = db(d::explainTableExists);
        for (String name : SUCHINDIZES) {
            CtxIndexInfo i = liste.stream().filter(x -> x.name.equals(name)).findFirst().orElse(null);
            if (i == null) {
                continue;
            }
            String art = null;
            String schluessel = null;
            for (String[] s : db(() -> k.columns(i.table))) {
                if (s[0].equals(i.column)) {
                    art = s[1];
                }
                String n = s[0].toUpperCase();
                if (schluessel == null && (n.equals("ID") || n.endsWith("_ID") || n.contains("TITLE") || n.contains("TITEL") || n.contains("NAME"))) {
                    schluessel = s[0]; // so wählt auch das Query-Labor vor
                }
            }
            String typ = art;
            String key = schluessel;
            for (String q : ABFRAGEN) {
                List<QueryHit> treffer = new ArrayList<>();
                versuch(name + ": " + q, () -> treffer.addAll(db(() -> d.contains(i.table, i.column, typ, key, i.name, q, 100, true))));
                versuch(name + " gezählt: " + q, () -> db(() -> d.countHits(i.name, q)));
                for (QueryHit h : treffer.subList(0, Math.min(20, treffer.size()))) {
                    versuch(name + " hervorgehoben: " + q, () -> db(() -> d.markup(i.name, h.rowid, q)));
                }
                if (explain) {
                    versuch(name + " Explain: " + q, () -> db(() -> d.explain(i.name, q)));
                }
            }
        }
    }

    private void dokumente(List<CtxIndexInfo> liste) {
        CtxDocDao d = new CtxDocDao(sitzung);
        for (CtxIndexInfo i : liste) {
            if (i.policy || i.type != CtxIndexType.CONTEXT) {
                continue;
            }
            versuch(i.name + " Dokumente", () -> {
                DocSource s = db(() -> d.source(i));
                List<DocRow> zeilen = db(() -> d.list(s, null, false, 0, 50)).rows;
                versuch(i.name + " Probleme", () -> db(() -> d.list(s, null, true, 0, 50)));
                if (!SUCHINDIZES.contains(i.name)) {
                    return;
                }
                for (String q : new String[] {"leuchtturm", "sturmflut", "SYN(sturmflut, KUESTE)"}) {
                    versuch(i.name + " gefiltert: " + q, () -> db(() -> d.list(s, q, false, 0, 50)));
                }
                for (DocRow z : zeilen.subList(0, Math.min(12, zeilen.size()))) {
                    versuch(i.name + " Dokument " + z.key, () -> {
                        db(() -> d.byRowid(s, z.rowid));
                        db(() -> d.filter(i.name, z.rowid, true));
                        db(() -> d.filter(i.name, z.rowid, false));
                        db(() -> d.tokens(i.name, z.rowid));
                        for (String q : new String[] {"leuchtturm", "sturmflut"}) {
                            db(() -> d.markup(i.name, z.rowid, q, true));
                            db(() -> d.highlight(i.name, z.rowid, q));
                            db(() -> d.snippet(i.name, z.rowid, q, new CtxDocDao.SnippetOptions()));
                        }
                    });
                }
            });
        }
    }

    private void preferences() throws Exception {
        CtxPreferenceDao d = new CtxPreferenceDao(sitzung);
        for (CtxPreference p : db(d::catalog)) {
            versuch(p.name, () -> db(() -> d.values(p.owner, p.name)));
            if ("MULTI_LEXER".equals(p.object)) {
                versuch(p.name + " Sprachen", () -> db(() -> d.subLexers(p.owner, p.name)));
            }
        }
        CtxStoplistDao s = new CtxStoplistDao(sitzung);
        for (CtxPreference p : db(s::catalog)) {
            versuch(p.name, () -> db(() -> s.entries(p.owner, p.name, p.object)));
        }
        CtxSectionGroupDao g = new CtxSectionGroupDao(sitzung);
        for (CtxPreference p : db(g::catalog)) {
            versuch(p.name, () -> db(() -> g.sections(p.owner, p.name)));
        }
    }

    private void thesaurus() throws Exception {
        CtxThesDao d = new CtxThesDao(sitzung);
        for (CtxThesDao.Info t : db(d::thesauri)) {
            versuch(t.name, () -> db(() -> d.load(t.name)));
        }
        for (String begriff : new String[] {"SCHIFF", "SEGELSCHIFF", "SEEZEICHEN", "LEUCHTTURM", "STURMFLUT", "MANDRÄNKE", "WATT", "WIKINGER"}) {
            for (String op : new String[] {"SYN", "PT", "BT", "NT", "RT", "TT"}) {
                versuch(op + " " + begriff, () -> {
                    for (int stufe = 1; stufe <= (CtxThesDao.hasLevel(op) ? 3 : 1); stufe++) {
                        int n = stufe;
                        db(() -> d.expand(op, begriff, n, null, "KUESTE"));
                    }
                });
            }
        }
    }

    private void analyse() throws Exception {
        CtxClassifyDao d = new CtxClassifyDao(sitzung);
        List<CtxClassifyDao.Source> quellen = db(d::sources);
        List<String> texte = new ArrayList<>();
        for (CtxClassifyDao.Source q : quellen) {
            versuch("Beispiele aus " + q.index, () -> {
                for (String[] z : db(() -> d.sampleDocs(q, null, 12))) {
                    if (q.directText() && texte.size() < 24) {
                        String t = db(() -> d.docText(q, z[0]));
                        if (t != null && !t.isBlank()) {
                            texte.add(t);
                        }
                    }
                }
            });
        }
        for (RuleIndex r : db(d::ruleIndexes)) {
            versuch(r.index + " Regeln", () -> db(() -> d.rules(r)));
            versuch(r.index + " Kategorien", () -> db(() -> d.categoryIds(r)));
            versuch(r.index + " Fehler", () -> db(() -> d.ruleErrors(r.index)));
            for (String t : texte) {
                versuch(r.index + " MATCHES", () -> db(() -> d.matches(r, t)));
            }
        }
        for (String[] t : db(d::clusterResults)) {
            versuch("Cluster " + t[0], () -> db(() -> d.loadClusters(t[0], t[1])));
        }
        CtxEntityDao e = new CtxEntityDao(sitzung);
        for (EntityPolicy p : db(e::policies)) {
            versuch(p.name, () -> {
                db(() -> e.rules(p.name));
                db(() -> e.stops(p.name));
            });
        }
        CtxSentimentDao s = new CtxSentimentDao(sitzung);
        versuch("Sentiment", () -> db(s::classifiers));
        for (CtxClassifyDao.Source q : quellen) {
            versuch("Stimmung " + q.index, () -> db(() -> s.docs(q, null, 50)));
        }
    }

    private void dashboard(List<CtxIndexInfo> liste) throws Exception {
        CtxDashboardDao d = new CtxDashboardDao(sitzung);
        versuch("Übersicht", () -> db(d::overview));
        List<String> namen = liste.stream().filter(i -> !i.policy).map(i -> i.name).toList();
        versuch("Größen", () -> db(() -> {
            d.sizes(namen, (n, g) -> { });
            return null;
        }));
        for (int tage : new int[] {7, 30, 90}) {
            versuch("Fehler in " + tage + " Tagen", () -> db(() -> d.errorTrend(tage)));
        }
        CtxIndexDetailDao e = new CtxIndexDetailDao(sitzung);
        for (String n : namen) {
            versuch(n + " im Detail", () -> {
                IndexDetail i = db(() -> e.describe(n));
                db(() -> e.types(i, null));
                for (CtxIndexDetailDao.Metric m : CtxIndexDetailDao.Metric.values()) {
                    versuch(n + " Tokens", () -> db(() -> e.top(i, null, m, null, 20, null)));
                    versuch(n + " Tokens", () -> db(() -> e.top(i, null, m, 0, 20, null)));
                }
                versuch(n + " Statistik", () -> db(() -> e.stats(i, null)));
            });
        }
    }

    /** Die Texte der Beispiele selbst, höchstens 500 Zeilen je Tabelle; ohne die Tabellen, die Oracle Text gehören. */
    private void tabellen() throws Exception {
        List<String> namen = db(() -> Jdbc.query(c, "SELECT table_name FROM user_tables WHERE table_name NOT LIKE 'DR$%' AND table_name NOT LIKE 'DM$%' "
                + "AND table_name NOT LIKE 'CTXS\\_%' ESCAPE '\\' AND nested = 'NO' AND secondary = 'N' ORDER BY table_name", rs -> rs.getString(1)));
        for (String t : namen) {
            versuch("Tabelle " + t, () -> db(() -> Jdbc.query(c, "SELECT * FROM \"" + t + "\" WHERE ROWNUM <= 500", rs -> null)));
        }
    }
}
