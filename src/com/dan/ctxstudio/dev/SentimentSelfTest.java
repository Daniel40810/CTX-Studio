package com.dan.ctxstudio.dev;

import com.dan.ctxstudio.dal.*;
import com.dan.ctxstudio.model.ConnectionProfile;
import com.dan.ctxstudio.model.CtxIndexInfo;
import com.dan.ctxstudio.model.SentimentClassifier;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import javax.swing.*;

/**
 * Selbsttest Stufe F2b1 (Sentiment) gegen die Testdaten {@code CTXS_PRUEF_SA*} aus {@code sql/f2b_sentiment}: ruft den
 * echten DAO-Code auf (Erkennen, Bewerten mit festgelegter Sprache, Themen, trainierter Klassifizierer, Filter der
 * internen Indizes, Live-SQL-Skripte, Löschen) und vergleicht mit den Werten der Prüfungen 2/3/7.
 * <p>
 * Start in NetBeans: Datei wählen, Run File (Umschalt+F6). Das Passwort fragt ein Dialog ab; es wird nicht gespeichert.
 * Bericht: {@code logs/ctx_f2b1_selbsttest.txt}. Trainiert und löscht dabei den Wegwerf-Klassifizierer
 * {@code CTXS_PRUEF_SA_WEG}; {@code CTXS_PRUEF_SA_DOKU} bleibt unverändert.
 */
public final class SentimentSelfTest {

    private static final String IX = "CTXS_PRUEF_SA_IX";
    private static final String IX_B = "CTXS_PRUEF_SA_B_IX";
    private static final String DOKU = "CTXS_PRUEF_SA_DOKU";
    private static final String WEG = "CTXS_PRUEF_SA_WEG";

    /** Gesamtwerte des Standard-Klassifizierers, jede Sprache richtig (Prüfung 7, L0/M1/M3). */
    private static final Map<Integer, Integer> EXP = map(101, 26, 102, 62, 103, 51, 104, 58, 105, -41, 106, -70, 107, -75, 108, -5,
            109, 25, 110, 26, 111, 28, 112, -44, 201, 81, 202, -82, 203, 63, 204, -100);
    /** Thema ferry unter AMERICAN (Prüfung 2, A1); übrige englische Dokumente 0. */
    private static final Map<Integer, Integer> EXP_FERRY = map(101, 41, 105, -43, 109, 25, 110, 26, 111, 31, 112, -39);
    /** Trainierter Klassifizierer CTXS_PRUEF_SA_DOKU, englische Testdokumente (Prüfung 3, B1). */
    private static final Map<Integer, Integer> EXP_DOKU = map(101, 86, 102, 77, 103, 81, 104, 79, 105, -70, 106, -82, 107, -75, 108, -84,
            109, -38, 110, 52, 111, 93, 112, -84);

    private static PrintWriter out;
    private static int ok, bad;

    private SentimentSelfTest() { }

    public static void main(String[] args) throws Exception {
        File log = new File("logs", "ctx_f2b1_selbsttest.txt");
        log.getAbsoluteFile().getParentFile().mkdirs();
        out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(log), StandardCharsets.UTF_8), true);
        line("F2b1 Selbsttest Sentiment – " + new java.util.Date());
        ConnectionProfile p = null;
        for (ConnectionProfile x : new ProfileStore().load()) {
            if (p == null || "CTX_DEMO".equalsIgnoreCase(x.getUser()) && !"CTX_DEMO".equalsIgnoreCase(p.getUser())) p = x;
        }
        if (p == null) {
            bad("Kein Verbindungsprofil in ~/.ctxstudio/profiles.properties");
            finish(log);
            return;
        }
        info("Profil " + p.getName() + ": " + p.toJdbcUrl() + " als " + p.getUser());
        char[] pw = askPassword(p);
        if (pw == null) {
            bad("Abgebrochen – kein Passwort eingegeben");
            finish(log);
            return;
        }
        try (CtxSession s = CtxSession.open(p, new String(pw))) {
            Arrays.fill(pw, ' ');
            run(s);
        } catch (Throwable t) {
            bad("Abbruch: " + t);
            t.printStackTrace(out);
        }
        finish(log);
    }

    private static char[] askPassword(ConnectionProfile p) throws Exception {
        final char[][] res = new char[1][];
        SwingUtilities.invokeAndWait(() -> {
            JPasswordField f = new JPasswordField(20);
            JPanel panel = new JPanel(new java.awt.BorderLayout(0, 6));
            panel.add(new JLabel("<html>F2b1-Selbsttest: Passwort für <b>" + p.getUser() + "</b><br>" + p.toJdbcUrl() + "</html>"),
                    java.awt.BorderLayout.NORTH);
            panel.add(f, java.awt.BorderLayout.CENTER);
            JOptionPane pane = new JOptionPane(panel, JOptionPane.QUESTION_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
            JDialog d = pane.createDialog("CTX Studio – Selbsttest");
            d.setAlwaysOnTop(true);
            d.addWindowFocusListener(new java.awt.event.WindowAdapter() {
                @Override public void windowGainedFocus(java.awt.event.WindowEvent e) { f.requestFocusInWindow(); }
            });
            d.setVisible(true);
            Object v = pane.getValue();
            if (v instanceof Integer && (Integer) v == JOptionPane.OK_OPTION) res[0] = f.getPassword();
            d.dispose();
        });
        return res[0];
    }

    private static void finish(File log) {
        line("");
        line("Ergebnis: " + ok + " OK, " + bad + " Fehler");
        out.close();
        System.out.println("Bericht: " + log.getAbsolutePath());
        System.exit(bad == 0 ? 0 : 1);
    }

    // ================================================================== Ablauf

    private static void run(CtxSession s) throws Exception {
        Connection c = s.getConnection();
        if (!"CTX_DEMO".equalsIgnoreCase(s.getUser())) {
            bad("Angemeldet als " + s.getUser() + " – der Test erwartet CTX_DEMO");
            return;
        }
        ok("Verbunden als " + s.getUser() + ", " + s.getDbVersion());
        CtxSentimentDao d = new CtxSentimentDao(s);
        String[] nls0 = nls(c);
        info("NLS vorher: " + String.join(" / ", nls0));

        section("1 Klassifizierer erkennen");
        List<SentimentClassifier> ks = d.classifiers();
        for (SentimentClassifier k : ks) info(k.name + " · " + k.rsIndex + " · Modell " + k.model + " · " + k.lexer + " · " + k.created);
        SentimentClassifier doku = find(ks, DOKU);
        check(doku != null, DOKU + " erkannt");
        if (doku != null) {
            check(("DR$" + DOKU + "$RS").equals(doku.rsIndex), "interner Index " + doku.rsIndex);
            check(doku.model != null && doku.model.startsWith("DRM$"), "Modell zugeordnet: " + doku.model);
            check("BASIC_LEXER".equals(doku.lexer), "Lexer des Klassifizierers: " + doku.lexer + " (trainiert auf " + IX_B + ")");
        }
        Map<String, String> lx = d.lexers();
        check("AUTO_LEXER".equals(lx.get(IX)), IX + " hat " + lx.get(IX));
        check("BASIC_LEXER".equals(lx.get(IX_B)), IX_B + " hat " + lx.get(IX_B));

        section("2 interne DR$…$RS-Indizes ausgeblendet");
        long raw = Jdbc.count(c, "SELECT COUNT(*) FROM ctx_user_indexes WHERE idx_name LIKE 'DR$%$RS'");
        info("in CTX_USER_INDEXES: " + raw + " interne Indizes");
        List<String> names = new ArrayList<>();
        for (CtxIndexInfo i : new CtxIndexDao(s).listIndexes()) names.add(i.name);
        checkNoInternal("Index-Manager/Dokumente/Query-Labor (listIndexes)", names, raw);
        List<CtxClassifyDao.Source> sources = new CtxClassifyDao(s).sources();
        names = new ArrayList<>();
        for (CtxClassifyDao.Source x : sources) names.add(x.index);
        checkNoInternal("Quellen (Klassifikation, Textanalyse)", names, raw);
        checkNoInternal("Stoplist-Ziele", new CtxStoplistDao(s).targetIndexes(), raw);
        checkNoInternal("Thesaurus-Indizes", new CtxThesDao(s).contextIndexes(), raw);
        names = new ArrayList<>();
        for (String[] x : new CtxSectionGroupDao(s).targetIndexes()) names.add(x[0]);
        checkNoInternal("Section-Group-Ziele", names, raw);
        names = new ArrayList<>();
        for (String[] x : new CtxPreferenceDao(s).multiLexerIndexes()) names.add(x[0]);
        checkNoInternal("MULTI_LEXER-Indizes", names, raw);

        CtxClassifyDao.Source src = null, srcB = null;
        for (CtxClassifyDao.Source x : sources) {
            if (IX.equals(x.index)) src = x;
            if (IX_B.equals(x.index)) srcB = x;
        }
        check(src != null && srcB != null, "Quellen " + IX + " und " + IX_B + " vorhanden");
        if (src == null || srcB == null) return;
        List<CtxSentimentDao.Doc> docs = d.docs(src, "d.rolle = 'TEST'", 50);
        check(docs.size() == 16, "Testdokumente: " + docs.size() + " (erwartet 16)");
        List<String> rids = new ArrayList<>();
        Map<String, Integer> idOf = new HashMap<>();
        for (CtxSentimentDao.Doc x : docs) {
            rids.add(x.rowid);
            idOf.put(x.rowid, Integer.valueOf(x.key));
        }
        String rid101 = rowidOf(docs, 101), rid105 = rowidOf(docs, 105);

        section("3 Kontrolle: Sitzung absichtlich auf Deutsch festlegen (Ursache der 0-Werte)");
        setNls(c, "NLS_LANGUAGE", "GERMAN");
        Double pinV = raw(c, IX, rid101, "ferry");
        restore(c, nls0);
        Double v101 = raw(c, IX, rid101, null);
        info("Thema-Aufruf unter GERMAN (" + pinV + "), danach 101 ohne Festlegen = " + v101 + " (erwartet 0 – englisch in deutscher Sitzung)");

        section("4 Standard-Klassifizierer gesamt, Sprache je Dokument festgelegt");
        long t0 = System.currentTimeMillis();
        List<CtxSentimentDao.Scored> r = d.score(IX, rids, null, SentimentClassifier.STANDARD, null);
        info(rids.size() + " Dokumente in " + (System.currentTimeMillis() - t0) + " ms");
        compare(r, idOf, EXP, 0, true);
        checkNls(c, nls0, "NLS nach dem Bewerten wie vorher");

        section("5 Standard mit Thema ferry");
        r = d.score(IX, rids, Collections.singletonList("ferry"), SentimentClassifier.STANDARD, null);
        Map<Integer, Integer> expF = new TreeMap<>();
        for (int id = 101; id <= 112; id++) expF.put(id, EXP_FERRY.containsKey(id) ? EXP_FERRY.get(id) : 0);
        compare(r, idOf, expF, 0, true);
        checkNls(c, nls0, "NLS nach dem Bewerten mit Thema wie vorher");

        section("6 mehrere Themen in einem Aufruf (wie Reiter Analyse): Gesamt + ferry");
        r = d.score(IX, Arrays.asList(rid101, rid105), Arrays.asList(null, "ferry"), SentimentClassifier.STANDARD, null);
        check(eq(r.get(0).scores[0], 26) && eq(r.get(0).scores[1], 41), "101: " + Arrays.toString(r.get(0).scores) + " (erwartet [26, 41])");
        check(eq(r.get(1).scores[0], -41) && eq(r.get(1).scores[1], -43), "105: " + Arrays.toString(r.get(1).scores) + " (erwartet [-41, -43])");

        section("7 trainierter Klassifizierer " + DOKU);
        if (doku != null) {
            List<CtxSentimentDao.Doc> docsB = d.docs(srcB, "d.rolle = 'TEST'", 50);
            List<String> ridsB = new ArrayList<>();
            Map<String, Integer> idOfB = new HashMap<>();
            for (CtxSentimentDao.Doc x : docsB) {
                ridsB.add(x.rowid);
                idOfB.put(x.rowid, Integer.valueOf(x.key));
            }
            info("auf " + IX_B + " (BASIC_LEXER):");
            r = d.score(IX_B, ridsB, null, doku, null);
            compare(r, idOfB, EXP_DOKU, 0, false);
            info("auf " + IX + " (AUTO_LEXER) – gleiche Werte erwartet:");
            r = d.score(IX, rids, null, doku, null);
            compare(r, idOf, EXP_DOKU, 0, false);
        }

        section("8 Standard auf BASIC_LEXER-Index");
        try {
            d.score(IX_B, Collections.singletonList(rid101), null, SentimentClassifier.STANDARD, null);
            bad("keine Meldung – erwartet LexerProblem");
        } catch (CtxSentimentDao.LexerProblem e) {
            ok("verständliche Meldung statt DRG-11155: " + e.getMessage());
        }

        section("9 Live-SQL-Skripte ausgeführt");
        List<String> lines = runScript(c, CtxSentimentDao.scoreScript(src, "d.rolle = 'TEST'", 50, null, SentimentClassifier.STANDARD));
        int good = 0;
        for (String l : lines) {
            String[] a = l.split("[ ():]+");
            if (a.length >= 3 && EXP.containsKey(Integer.valueOf(a[0])) && EXP.get(Integer.valueOf(a[0])).toString().equals(a[a.length - 1])
                    && a[1].equals(Integer.parseInt(a[0]) < 200 ? "american" : "german")) good++;
            else info("  " + l);
        }
        check(good == 16, "Skript Reiter Test (Standard): " + good + "/16 Zeilen wie erwartet");
        lines = runScript(c, CtxSentimentDao.docScript(IX, rid101, Arrays.asList(null, "ferry"), SentimentClassifier.STANDARD));
        check(lines.equals(Arrays.asList("Gesamt (american): 26", "ferry (american): 41")), "Skript Reiter Analyse (Standard): " + lines);
        if (doku != null) {
            lines = runScript(c, CtxSentimentDao.scoreScript(srcB, "d.rolle = 'TEST' AND d.id < 200", 50, null, doku));
            good = 0;
            for (String l : lines) {
                String[] a = l.split(": ");
                if (a.length == 2 && EXP_DOKU.get(Integer.valueOf(a[0])).toString().equals(a[1])) good++;
                else info("  " + l);
            }
            check(good == 12, "Skript Reiter Test (" + DOKU + "): " + good + "/12 Zeilen wie erwartet");
        }
        checkNls(c, nls0, "NLS nach den Skripten wie vorher");

        section("10 Löschen: Wegwerf-Klassifizierer " + WEG + " trainieren und löschen");
        try {
            dropTest(c, d);
        } catch (SQLException e) {
            bad("Löschtest abgebrochen: " + e.getMessage());
        }
        check(find(d.classifiers(), DOKU) != null, DOKU + " unverändert vorhanden");
        checkNls(c, nls0, "NLS am Ende wie am Anfang");
    }

    private static void dropTest(Connection c, CtxSentimentDao d) throws SQLException {
        long t0;
        SentimentClassifier old = find(d.classifiers(), WEG);
        if (old != null) {
            info("Rest aus einem früheren Lauf – wird zuerst gelöscht");
            d.drop(old);
        }
        t0 = System.currentTimeMillis();
        Jdbc.plsql(c, "BEGIN ctx_cls.sa_train_model(clsfier_name => '" + WEG + "', index_name => '" + IX_B + "', docid => 'ID', "
                + "cattab => 'CTXS_PRUEF_SA_LBL_12', catdocid => 'DOC_ID', catid => 'K'); END;");
        info("trainiert in " + (System.currentTimeMillis() - t0) + " ms");
        SentimentClassifier weg = find(d.classifiers(), WEG);
        check(weg != null && weg.model != null, "erkannt: " + (weg == null ? "nein" : weg.rsIndex + ", " + weg.model));
        if (weg != null) {
            int purged = d.drop(weg);
            info("SA_DROP_MODEL + " + purged + " Einträge aus dem Papierkorb entfernt");
            String m = weg.model == null ? "DRM$-" : weg.model;
            long left = Jdbc.count(c, "SELECT COUNT(*) FROM user_objects WHERE object_name IN (?, ?, ?) "
                    + "OR object_name LIKE ? ESCAPE '\\' OR object_name LIKE ? ESCAPE '\\'",
                    WEG, "DR$" + WEG + "$RS", m, "DR$DR$" + WEG.replace("_", "\\_") + "$RS$%", "DM$__" + m);
            long bin = Jdbc.count(c, "SELECT COUNT(*) FROM user_recyclebin WHERE original_name = ? "
                    + "OR original_name LIKE ? ESCAPE '\\' OR original_name LIKE ? ESCAPE '\\'",
                    WEG, "DR$DR$" + WEG.replace("_", "\\_") + "$RS$%", "DM$__" + m);
            check(left == 0, "keine Objekte mehr (Tabelle, Index, Modell, DM$/DR$-Tabellen): " + left);
            check(bin == 0, "Papierkorb leer für " + WEG + ": " + bin);
            check(find(d.classifiers(), WEG) == null, "nicht mehr in der Liste");
        }
    }

    // ================================================================== Hilfen

    private static void compare(List<CtxSentimentDao.Scored> r, Map<String, Integer> idOf, Map<Integer, Integer> exp, int j, boolean standard) {
        int good = 0, total = 0;
        StringBuilder rest = new StringBuilder();
        for (CtxSentimentDao.Scored x : r) {
            int id = idOf.get(x.rowid);
            Double v = x.scores[j];
            if (!exp.containsKey(id)) {
                rest.append(' ').append(id).append('=').append(v == null ? x.errors[j] : fmt(v)).append(x.used == null ? "" : "/" + x.used);
                continue;
            }
            total++;
            boolean langOk = !standard || (id < 200 ? "american" : "german").equals(x.used);
            if (eq(v, exp.get(id)) && langOk) good++;
            else bad("  " + id + ": " + (v == null ? x.errors[j] : fmt(v)) + " als " + x.used + " (erkannt " + x.detected + "), erwartet "
                    + exp.get(id) + (standard ? " als " + (id < 200 ? "american" : "german") : ""));
        }
        check(good == total, good + "/" + total + " wie erwartet");
        if (rest.length() > 0) info("ohne Sollwert:" + rest);
    }

    private static void checkNoInternal(String what, List<String> names, long raw) {
        int n = 0;
        for (String x : names) if (x != null && x.startsWith("DR$") && x.endsWith("$RS")) n++;
        check(n == 0, what + ": " + names.size() + " Einträge, davon intern " + n + (raw > 0 ? "" : " (keine internen in der DB – nicht aussagekräftig)"));
    }

    private static String rowidOf(List<CtxSentimentDao.Doc> docs, int id) {
        for (CtxSentimentDao.Doc x : docs) if (String.valueOf(id).equals(x.key)) return x.rowid;
        throw new IllegalStateException("Dokument " + id + " fehlt");
    }

    private static SentimentClassifier find(List<SentimentClassifier> ks, String name) {
        for (SentimentClassifier k : ks) if (name.equals(k.name)) return k;
        return null;
    }

    private static String[] nls(Connection c) throws SQLException {
        return Jdbc.single(c, "SELECT MAX(DECODE(parameter, 'NLS_LANGUAGE', value)), MAX(DECODE(parameter, 'NLS_DATE_LANGUAGE', value)), "
                + "MAX(DECODE(parameter, 'NLS_SORT', value)) FROM nls_session_parameters",
                rs -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3)});
    }

    private static void checkNls(Connection c, String[] before, String what) throws SQLException {
        String[] now = nls(c);
        check(Arrays.equals(before, now), what + ": " + String.join(" / ", now));
    }

    private static void setNls(Connection c, String par, String val) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute("ALTER SESSION SET " + par + " = '" + val.replace("'", "") + "'");
        }
    }

    private static void restore(Connection c, String[] v) throws SQLException {
        setNls(c, "NLS_LANGUAGE", v[0]);
        setNls(c, "NLS_DATE_LANGUAGE", v[1]);
        setNls(c, "NLS_SORT", v[2]);
    }

    private static Double raw(Connection c, String index, String rowid, String topic) throws SQLException {
        try (CallableStatement cs = c.prepareCall("BEGIN ctx_doc.set_key_type('ROWID'); "
                + "? := ctx_doc.sentiment_aggregate(index_name => ?, textkey => ?, topic => ?); END;")) {
            cs.registerOutParameter(1, Types.NUMERIC);
            cs.setString(2, index);
            cs.setString(3, rowid);
            cs.setString(4, topic);
            cs.execute();
            double v = cs.getDouble(1);
            return cs.wasNull() ? null : v;
        }
    }

    /** Führt ein Live-SQL-Skript aus (ohne Kopfkommentar und abschließendes /) und liefert die DBMS_OUTPUT-Zeilen. */
    private static List<String> runScript(Connection c, String script) throws SQLException {
        StringBuilder body = new StringBuilder();
        boolean head = true;
        for (String l : script.split("\n")) {
            if (head && l.startsWith("--")) continue;
            head = false;
            if (l.trim().equals("/")) continue;
            body.append(l).append('\n');
        }
        try (Statement st = c.createStatement()) {
            st.execute("BEGIN dbms_output.enable(NULL); END;");
            st.execute(body.toString());
        }
        List<String> lines = new ArrayList<>();
        try (CallableStatement cs = c.prepareCall("BEGIN dbms_output.get_line(?, ?); END;")) {
            cs.registerOutParameter(1, Types.VARCHAR);
            cs.registerOutParameter(2, Types.INTEGER);
            for (int i = 0; i < 1000; i++) {
                cs.execute();
                if (cs.getInt(2) != 0) break;
                lines.add(cs.getString(1));
            }
        }
        try (Statement st = c.createStatement()) {
            st.execute("BEGIN dbms_output.disable; END;");
        }
        return lines;
    }

    private static boolean eq(Double v, int exp) {
        return v != null && Math.round(v) == exp && Math.abs(v - exp) < 0.001;
    }

    private static String fmt(Double v) {
        return v == Math.rint(v) ? String.valueOf(v.longValue()) : String.valueOf(v);
    }

    private static Map<Integer, Integer> map(int... kv) {
        Map<Integer, Integer> m = new TreeMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    private static void section(String s) {
        line("");
        line("=== " + s);
    }

    private static void check(boolean cond, String s) {
        if (cond) ok(s);
        else bad(s);
    }

    private static void ok(String s) {
        ok++;
        line("OK  " + s);
    }

    private static void bad(String s) {
        bad++;
        line("!!  " + s);
    }

    private static void info(String s) {
        line("--  " + s);
    }

    private static void line(String s) {
        System.out.println(s);
        if (out != null) out.println(s);
    }
}
