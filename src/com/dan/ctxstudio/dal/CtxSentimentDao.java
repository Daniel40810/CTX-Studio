package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.SentimentClassifier;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;

/**
 * Sentiment (Stufe F2b): trainierte Klassifizierer erkennen und löschen, Dokumente bewerten.
 * <p>
 * An der DB geprüft (21.3, Prüfungen 1–7): Der Standard-Klassifizierer erkennt die Sprache nur in einer frischen Sitzung
 * je Dokument. Fast jede AUTO_LEXER-Aktion (Thema, CTX_DOC.SENTIMENT, POLICY_*, CONTAINS, SNIPPET, MARKUP, Index anlegen)
 * legt die ganze Sitzung auf die gerade eingestellte NLS_LANGUAGE fest; danach werden alle Gesamtbewertungen in dieser
 * Sprache gerechnet – ein englisches Dokument in einer deutschen Sitzung bekommt 0. Das hebt nur eine neue Sitzung auf.
 * Gezielt festlegen: NLS_LANGUAGE auf die Dokumentsprache, ein Aufruf mit Dummy-Thema, NLS zurück (je Aufruf ~2 ms).
 * Die Sprache erkennt POLICY_LANGUAGES mit dem Index selbst als Policy: eine frisch angelegte AUTO_LEXER-Policy lädt beim
 * ersten Aufruf das Lexikon (gemessen 8,5 s), der Index ist geladen (20 ms).
 * Themen-Aufrufe rechnen in der aktuellen NLS_LANGUAGE. Trainierte Klassifizierer hängen weder von NLS noch von der
 * festgelegten Sprache ab.
 */
public class CtxSentimentDao {

    /** Bedingung gegen die internen Indizes trainierter Klassifizierer ({@code DR$<NAME>$RS}) – für Index-Listen. */
    public static final String NOT_CLASSIFIER_INDEX = "NOT LIKE 'DR$%$RS'";
    /** Thema, das im Text nicht vorkommt – der Aufruf legt nur die Sprache fest. */
    public static final String PIN_TOPIC = "zzqxpin";
    /** Sprachen, für die das Festlegen an der DB geprüft ist. */
    public static final Set<String> CHECKED_LANGUAGES = new HashSet<>(Arrays.asList("american", "english", "german"));
    /** Dokumente je Datenbankaufruf (Fortschritt, kurze Sperre des DB-Threads). */
    public static final int CHUNK = 40;

    /** Ergebnis für ein Dokument. */
    public static final class Scored {
        public final String rowid;
        /** Erkannte Sprache (POLICY_LANGUAGES), null bei trainierten Klassifizierern oder leerem Text. */
        public String detected;
        /** Sprache, in der bewertet wurde (festgelegt), null bei trainierten Klassifizierern. */
        public String used;
        /** Je Thema ein Wert (null = Fehler, siehe errors). */
        public final Double[] scores;
        public final String[] errors;

        Scored(String rowid, int topics) {
            this.rowid = rowid;
            scores = new Double[topics];
            errors = new String[topics];
        }

        public boolean languageChecked() {
            return used == null || CHECKED_LANGUAGES.contains(used.toLowerCase(Locale.ROOT));
        }
    }

    /** Ein Dokument einer Quelle: {ROWID, Schlüssel, Vorschau}. */
    public static final class Doc {
        public final String rowid, key, preview;

        Doc(String rowid, String key, String preview) {
            this.rowid = rowid;
            this.key = key;
            this.preview = preview;
        }
    }

    /** Standard-Klassifizierer auf einem Index ohne AUTO_LEXER (sonst DRG-11155). */
    public static final class LexerProblem extends SQLException {
        public final String lexer;

        LexerProblem(String index, String lexer) {
            super("Der Standard-Klassifizierer braucht einen Index mit AUTO_LEXER – " + index + " nutzt "
                    + (lexer == null ? "keinen erkennbaren Lexer" : lexer) + " (sonst DRG-11155). Möglich sind ein Index mit AUTO_LEXER "
                    + "oder ein trainierter Klassifizierer – der wertet jeden Index aus.");
            this.lexer = lexer;
        }
    }

    private final Connection c;

    public CtxSentimentDao(CtxSession s) {
        this.c = s.getConnection();
    }

    // ================================================================== Erkennen

    /**
     * Trainierte Klassifizierer des Schemas. Oracle führt sie in keiner View; erkannt werden sie an ihrem internen Index
     * {@code DR$<NAME>$RS} auf der gleichnamigen Tabelle, das Modell an {@code DRM$<object_id der Tabelle>}.
     */
    public List<SentimentClassifier> classifiers() throws SQLException {
        List<SentimentClassifier> out = Jdbc.query(c, "SELECT SUBSTR(i.idx_name, 4, LENGTH(i.idx_name) - 6), i.idx_name, o.object_id, "
                + "TO_CHAR(o.created, 'YYYY-MM-DD HH24:MI'), "
                + "(SELECT x.ixo_object FROM ctx_user_index_objects x WHERE x.ixo_index_name = i.idx_name AND x.ixo_class = 'LEXER') "
                + "FROM ctx_user_indexes i JOIN user_objects o ON o.object_name = SUBSTR(i.idx_name, 4, LENGTH(i.idx_name) - 6) "
                + "AND o.object_type = 'TABLE' WHERE i.idx_name LIKE 'DR$%$RS' ORDER BY 1", rs -> {
                    SentimentClassifier k = new SentimentClassifier(rs.getString(1));
                    k.rsIndex = rs.getString(2);
                    k.model = "DRM$" + rs.getLong(3);
                    k.created = rs.getString(4);
                    k.lexer = rs.getString(5);
                    return k;
                });
        if (out.isEmpty()) return out;
        Set<String> models = new HashSet<>();
        try {
            models.addAll(Jdbc.query(c, "SELECT model_name FROM user_mining_models WHERE model_name LIKE 'DRM$%'", rs -> rs.getString(1)));
        } catch (SQLException e) {
            SqlLog.warn("USER_MINING_MODELS nicht lesbar – Modelle der Sentiment-Klassifizierer bleiben offen: " + e.getMessage());
            return out;
        }
        for (SentimentClassifier k : out) if (!models.contains(k.model)) k.model = null;
        return out;
    }

    /** Lexer je Index (auch Policies): Index → AUTO_LEXER, BASIC_LEXER … */
    public Map<String, String> lexers() throws SQLException {
        Map<String, String> m = new HashMap<>();
        for (String[] r : Jdbc.query(c, "SELECT ixo_index_name, ixo_object FROM ctx_user_index_objects WHERE ixo_class = 'LEXER'",
                rs -> new String[]{rs.getString(1), rs.getString(2)})) m.put(r[0], r[1]);
        return m;
    }

    /** Lexer-Objekt eines Index (AUTO_LEXER, BASIC_LEXER …). */
    public String lexerOf(String index) throws SQLException {
        return Jdbc.single(c, "SELECT ixo_object FROM ctx_user_index_objects WHERE ixo_index_name = ? AND ixo_class = 'LEXER'",
                rs -> rs.getString(1), index);
    }

    /** Wirft {@link LexerProblem}, wenn der Standard-Klassifizierer auf diesem Index nicht rechnen kann. */
    public void requireAutoLexer(String index) throws SQLException {
        String lx = lexerOf(index);
        if (!"AUTO_LEXER".equals(lx)) throw new LexerProblem(index, lx);
    }

    // ================================================================== Löschen

    /**
     * CTX_CLS.SA_DROP_MODEL und danach die Reste im Papierkorb (SA_DROP_MODEL löscht ohne PURGE): die Tabelle, die
     * Tabellen des internen Index und die {@code DM$}-Tabellen des Modells. Liefert die Zahl der entfernten Papierkorb-Einträge.
     */
    public int drop(SentimentClassifier k) throws SQLException {
        if (k == null || k.standard()) throw new SQLException("Den Standard-Klassifizierer kann man nicht löschen.");
        if (!CtxClassifyDao.validName(k.name)) throw new SQLException("Ungültiger Name: " + k.name);
        Jdbc.plsql(c, "BEGIN ctx_cls.sa_drop_model(" + Jdbc.lit(k.name) + "); END;");
        String like = likeEscape(k.name);
        StringBuilder q = new StringBuilder("SELECT object_name, original_name FROM user_recyclebin WHERE type = 'TABLE' AND (original_name = ? "
                + "OR original_name LIKE ? ESCAPE '\\'");
        List<Object> p = new ArrayList<>(Arrays.asList(k.name, "DR$DR$" + like + "$RS$%"));
        if (k.model != null) {
            q.append(" OR original_name LIKE ? ESCAPE '\\'");
            p.add("DM$__" + likeEscape(k.model));
        }
        q.append(") ORDER BY droptime DESC");
        int n = 0;
        for (String[] r : Jdbc.query(c, q.toString(), rs -> new String[]{rs.getString(1), rs.getString(2)}, p.toArray())) {
            try {
                Jdbc.execute(c, "PURGE TABLE \"" + r[0].replace("\"", "") + "\"");
                n++;
            } catch (SQLException e) {
                SqlLog.warn("Papierkorb " + r[1] + ": " + e.getMessage());
            }
        }
        SqlLog.ok("Sentiment-Klassifizierer " + k.name + " gelöscht" + (n > 0 ? ", " + n + " Reste aus dem Papierkorb entfernt" : ""));
        return n;
    }

    public static String dropScript(SentimentClassifier k) {
        String like = likeEscape(k.name);
        return "-- Trainierten Sentiment-Klassifizierer löschen\n-- SA_DROP_MODEL entfernt Tabelle, internen Index " + k.rsIndex
                + " und Modell " + (k.model == null ? "DRM$…" : k.model) + ",\n-- aber ohne PURGE. Die Reste im Papierkorb danach gezielt:\n"
                + "BEGIN\n  ctx_cls.sa_drop_model(" + Jdbc.lit(k.name) + ");\nEND;\n/\n\n"
                + "BEGIN\n  FOR r IN (SELECT object_name FROM user_recyclebin\n             WHERE type = 'TABLE'\n"
                + "               AND (original_name = " + Jdbc.lit(k.name) + "\n                    OR original_name LIKE "
                + Jdbc.lit("DR$DR$" + like + "$RS$%") + " ESCAPE '\\'"
                + (k.model == null ? "" : "\n                    OR original_name LIKE " + Jdbc.lit("DM$__" + likeEscape(k.model)) + " ESCAPE '\\'")
                + ")) LOOP\n    EXECUTE IMMEDIATE 'PURGE TABLE \"' || r.object_name || '\"';\n  END LOOP;\nEND;\n/";
    }

    private static String likeEscape(String s) {
        return s.replace("\\", "\\\\").replace("_", "\\_").replace("%", "\\%");
    }

    // ================================================================== Dokumente

    /** Dokumente einer Basistabelle: ROWID, Schlüssel (oder ROWID), Vorschau; Filter als WHERE auf Alias d. */
    public List<Doc> docs(CtxClassifyDao.Source s, String filter, int max) throws SQLException {
        String key = s.key == null ? "ROWIDTOCHAR(d.ROWID)" : "TO_CHAR(d." + need(s.key) + ")";
        String order = s.key == null ? "d.ROWID" : "d." + s.key;
        String sql = "SELECT ROWIDTOCHAR(d.ROWID), " + key + ", " + s.previewExpr("d", 160) + " FROM " + need(s.table) + " d"
                + (filter == null || filter.trim().isEmpty() ? "" : " WHERE " + filter) + " ORDER BY " + order
                + " FETCH FIRST " + Math.max(1, max) + " ROWS ONLY";
        return Jdbc.query(c, sql, rs -> new Doc(rs.getString(1), rs.getString(2), rs.getString(3)));
    }

    // ================================================================== Bewerten

    /**
     * Bewertet Dokumente (ROWIDs) eines Index. {@code topics}: je Eintrag ein Thema, null oder leer = Gesamtbewertung;
     * eine leere Liste heißt nur Gesamt. Beim Standard-Klassifizierer wird die Sprache je Dokument erkannt und je
     * Sprachgruppe festgelegt; danach steht NLS wieder wie vorher. Fortschritt optional.
     */
    public List<Scored> score(String index, List<String> rowids, List<String> topics, SentimentClassifier cls,
                              Consumer<String> progress) throws SQLException {
        if (rowids.isEmpty()) return new ArrayList<>();
        List<String> ts = topics == null || topics.isEmpty() ? Collections.singletonList((String) null) : topics;
        boolean standard = cls == null || cls.standard();
        if (standard) requireAutoLexer(index);
        SqlLog.query((standard ? "Sentiment (Standard, Sprache je Dokument festgelegt)" : "Sentiment (" + cls.name + ")") + " auf " + index
                + ": " + rowids.size() + " Dokumente × " + ts.size() + (ts.size() == 1 ? " Wert" : " Werte"));
        StringBuilder tj = new StringBuilder();
        for (int j = 0; j < ts.size(); j++) {
            String t = ts.get(j);
            if (j > 0) tj.append('\n');
            if (t != null) tj.append(t.replace('\n', ' ').replace('\r', ' ').trim());
        }
        List<Scored> out = new ArrayList<>();
        for (int from = 0; from < rowids.size(); from += CHUNK) {
            List<String> part = rowids.subList(from, Math.min(rowids.size(), from + CHUNK));
            if (progress != null) progress.accept("Sentiment: " + from + " / " + rowids.size() + " Dokumente …");
            out.addAll(standard ? chunkStandard(index, part, tj.toString(), ts.size()) : chunkTrained(index, part, tj.toString(), ts.size(), cls.name));
        }
        return out;
    }

    private List<Scored> chunkTrained(String index, List<String> rowids, String topics, int nt, String cls) throws SQLException {
        String block = trainedBlock();
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.setString(1, String.join("\n", rowids));
            cs.setString(2, topics);
            cs.setString(3, index);
            cs.setString(4, cls);
            cs.registerOutParameter(5, Types.CLOB);
            cs.execute();
            return parse(rowids, nt, Jdbc.clobToString(cs.getClob(5)));
        }
    }

    private List<Scored> chunkStandard(String index, List<String> rowids, String topics, int nt) throws SQLException {
        String block = standardBlock();
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.setString(1, String.join("\n", rowids));
            cs.setString(2, topics);
            for (int p = 3; p <= 6; p++) cs.setString(p, index);
            cs.registerOutParameter(7, Types.CLOB);
            cs.execute();
            return parse(rowids, nt, Jdbc.clobToString(cs.getClob(7)));
        }
    }

    /** PL/SQL für trainierte Klassifizierer: ?1 ROWIDs, ?2 Themen (je Zeile), ?3 Index, ?4 Klassifizierer, ?5 Ausgabe. */
    static String trainedBlock() {
        return "DECLARE " + PARSE_VARS + "v NUMBER; " + PARSE_PROCS
                + "BEGIN einlesen(?, ?); ctx_doc.set_key_type('ROWID'); "
                + "FOR i IN 1 .. rid.COUNT LOOP FOR j IN 1 .. tp.COUNT LOOP BEGIN "
                + "v := ctx_doc.sentiment_aggregate(index_name => ?, textkey => rid(i), topic => tp(j), clsfier_name => ?); "
                + "put('S' || CHR(9) || i || CHR(9) || j || CHR(9) || TO_CHAR(v, 'TM9', 'NLS_NUMERIC_CHARACTERS=''.,''') || CHR(10)); "
                + "EXCEPTION WHEN OTHERS THEN put('E' || CHR(9) || i || CHR(9) || j || CHR(9) || REPLACE(SUBSTR(SQLERRM, 1, 400), CHR(10), ' ') || CHR(10)); "
                + "END; END LOOP; END LOOP; r := r || b; ? := r; END;";
    }

    /** PL/SQL für den Standard-Klassifizierer: ?1 ROWIDs, ?2 Themen, ?3–?6 Index, ?7 Ausgabe. */
    static String standardBlock() {
        return "DECLARE " + PARSE_VARS
                + "d CLOB; d2 CLOB; v NUMBER; "
                + "lng t_v; grp t_v; ng PLS_INTEGER := 0; seen BOOLEAN; pinned BOOLEAN; "
                + "o_lang VARCHAR2(64); o_date VARCHAR2(64); o_sort VARCHAR2(64); "
                + PARSE_PROCS
                + "PROCEDURE nls(p_par VARCHAR2, p_val VARCHAR2) IS BEGIN "
                + "IF p_val IS NULL THEN RETURN; END IF; "
                + "IF NOT REGEXP_LIKE(p_val, '^[A-Za-z0-9 _-]+$') THEN RAISE_APPLICATION_ERROR(-20901, 'Unerwarteter Wert ' || p_val); END IF; "
                + "BEGIN EXECUTE IMMEDIATE 'ALTER SESSION SET ' || p_par || ' = ''' || UPPER(p_val) || ''''; "
                + "EXCEPTION WHEN OTHERS THEN "
                + "IF INSTR(p_val, ' ') > 0 THEN RAISE; END IF; "
                + "EXECUTE IMMEDIATE 'ALTER SESSION SET ' || p_par || ' = ' || UPPER(p_val); END; END; "
                + "PROCEDURE zurueck IS BEGIN nls('NLS_LANGUAGE', o_lang); nls('NLS_DATE_LANGUAGE', o_date); nls('NLS_SORT', o_sort); END; "
                + "BEGIN einlesen(?, ?); "
                + "SELECT MAX(DECODE(parameter, 'NLS_LANGUAGE', value)), MAX(DECODE(parameter, 'NLS_DATE_LANGUAGE', value)), "
                + "MAX(DECODE(parameter, 'NLS_SORT', value)) INTO o_lang, o_date, o_sort FROM nls_session_parameters; "
                + "ctx_doc.set_key_type('ROWID'); "
                // 1. Sprache je Dokument erkennen – mit dem Index als Policy (er hat AUTO_LEXER); eine frisch angelegte
                // Policy lädt beim ersten POLICY_LANGUAGES das Lexikon neu (~8 s je Lauf, gemessen 21.3)
                + "FOR i IN 1 .. rid.COUNT LOOP BEGIN "
                + "IF d IS NOT NULL THEN IF dbms_lob.istemporary(d) = 1 THEN dbms_lob.freetemporary(d); END IF; d := NULL; END IF; "
                + "ctx_doc.filter(index_name => ?, textkey => rid(i), restab => d, plaintext => TRUE); "
                + "d2 := dbms_lob.substr(d, 4000, 1); "
                + "IF d2 IS NOT NULL AND dbms_lob.getlength(d2) > 0 THEN "
                + "DECLARE lt ctx_doc.language_tab; k PLS_INTEGER; best NUMBER := -1; BEGIN "
                + "ctx_doc.policy_languages(policy_name => ?, document => d2, restab => lt); "
                + "k := lt.FIRST; WHILE k IS NOT NULL LOOP IF lt(k).score > best THEN best := lt(k).score; lng(i) := LOWER(lt(k).language); END IF; "
                + "k := lt.NEXT(k); END LOOP; END; END IF; "
                + "EXCEPTION WHEN OTHERS THEN put('X' || CHR(9) || i || CHR(9) || REPLACE(SUBSTR(SQLERRM, 1, 400), CHR(10), ' ') || CHR(10)); END; "
                + "END LOOP; "
                // 2. Sprachgruppen (ohne erkannte Sprache: Sitzungssprache)
                + "FOR i IN 1 .. rid.COUNT LOOP "
                + "IF NOT lng.EXISTS(i) OR lng(i) IS NULL THEN lng(i) := NULL; END IF; "
                + "seen := FALSE; FOR g IN 1 .. ng LOOP IF grp(g) = NVL(lng(i), LOWER(o_lang)) THEN seen := TRUE; END IF; END LOOP; "
                + "IF NOT seen THEN ng := ng + 1; grp(ng) := NVL(lng(i), LOWER(o_lang)); END IF; "
                + "put('L' || CHR(9) || i || CHR(9) || lng(i) || CHR(9) || NVL(lng(i), LOWER(o_lang)) || CHR(10)); END LOOP; "
                // 3. je Gruppe: NLS setzen, mit Dummy-Thema festlegen, bewerten, NLS zurück
                + "FOR g IN 1 .. ng LOOP BEGIN "
                + "nls('NLS_LANGUAGE', grp(g)); pinned := FALSE; "
                // festlegen mit dem ersten Dokument der Gruppe, das sich aufrufen lässt
                + "FOR i IN 1 .. rid.COUNT LOOP IF NOT pinned AND NVL(lng(i), LOWER(o_lang)) = grp(g) THEN BEGIN "
                + "v := ctx_doc.sentiment_aggregate(index_name => ?, textkey => rid(i), topic => '" + PIN_TOPIC + "'); pinned := TRUE; "
                + "EXCEPTION WHEN OTHERS THEN NULL; END; END IF; END LOOP; "
                + "FOR i IN 1 .. rid.COUNT LOOP IF NVL(lng(i), LOWER(o_lang)) = grp(g) THEN FOR j IN 1 .. tp.COUNT LOOP BEGIN "
                + "v := ctx_doc.sentiment_aggregate(index_name => ?, textkey => rid(i), topic => tp(j)); "
                + "put('S' || CHR(9) || i || CHR(9) || j || CHR(9) || TO_CHAR(v, 'TM9', 'NLS_NUMERIC_CHARACTERS=''.,''') || CHR(10)); "
                + "EXCEPTION WHEN OTHERS THEN put('E' || CHR(9) || i || CHR(9) || j || CHR(9) || REPLACE(SUBSTR(SQLERRM, 1, 400), CHR(10), ' ') || CHR(10)); "
                + "END; END LOOP; END IF; END LOOP; "
                + "zurueck; "
                + "EXCEPTION WHEN OTHERS THEN "
                + "put('G' || CHR(9) || grp(g) || CHR(9) || REPLACE(SUBSTR(SQLERRM, 1, 400), CHR(10), ' ') || CHR(10)); "
                + "BEGIN zurueck; EXCEPTION WHEN OTHERS THEN NULL; END; END; END LOOP; "
                + "IF d IS NOT NULL AND dbms_lob.istemporary(d) = 1 THEN dbms_lob.freetemporary(d); END IF; "
                + "r := r || b; ? := r; "
                + "EXCEPTION WHEN OTHERS THEN BEGIN zurueck; EXCEPTION WHEN OTHERS THEN NULL; END; RAISE; END;";
    }

    /** Ausgabe: S i j wert · E i j fehler · L i erkannt bewertet · X i fehler (Dokument) · G sprache fehler (Gruppe). */
    private static List<Scored> parse(List<String> rowids, int nt, String out) {
        List<Scored> res = new ArrayList<>();
        for (String r : rowids) res.add(new Scored(r, nt));
        Map<String, String> groupErr = new HashMap<>();
        Map<Integer, String> docErr = new HashMap<>();
        if (out != null) {
            for (String line : out.split("\n")) {
                if (line.isEmpty()) continue;
                String[] f = line.split("\t", -1);
                try {
                    switch (f[0]) {
                        case "S": {
                            Scored s = res.get(Integer.parseInt(f[1]) - 1);
                            int j = Integer.parseInt(f[2]) - 1;
                            s.scores[j] = f[3].isEmpty() ? null : Double.valueOf(f[3]);
                            if (s.scores[j] == null) s.errors[j] = "kein Wert";
                            break;
                        }
                        case "E": {
                            Scored s = res.get(Integer.parseInt(f[1]) - 1);
                            s.errors[Integer.parseInt(f[2]) - 1] = f[3];
                            break;
                        }
                        case "L": {
                            Scored s = res.get(Integer.parseInt(f[1]) - 1);
                            s.detected = f[2].isEmpty() ? null : f[2];
                            s.used = f[3].isEmpty() ? null : f[3];
                            break;
                        }
                        case "X":
                            docErr.put(Integer.parseInt(f[1]) - 1, f[2]);
                            break;
                        case "G":
                            groupErr.put(f[1], f[2]);
                            break;
                        default:
                            break;
                    }
                } catch (RuntimeException e) {
                    SqlLog.warn("Sentiment-Ausgabe nicht lesbar: " + line);
                }
            }
        }
        for (int i = 0; i < res.size(); i++) {
            Scored s = res.get(i);
            String ge = s.used == null ? null : groupErr.get(s.used);
            for (int j = 0; j < nt; j++) {
                if (s.scores[j] != null || s.errors[j] != null) continue;
                s.errors[j] = ge != null ? "Sprache " + s.used + " nicht festlegbar: " + ge
                        : docErr.containsKey(i) ? docErr.get(i) : "nicht bewertet";
            }
        }
        return res;
    }

    /** Typ und Variablen – in PL/SQL stehen alle Variablen vor den Prozeduren (sonst PLS-00103). */
    private static final String PARSE_VARS = "TYPE t_v IS TABLE OF VARCHAR2(4000) INDEX BY PLS_INTEGER; rid t_v; tp t_v; "
            + "r CLOB; b VARCHAR2(32767); ";

    private static final String PARSE_PROCS = "PROCEDURE put(s VARCHAR2) IS BEGIN IF NVL(LENGTH(b), 0) + LENGTH(s) > 32000 THEN r := r || b; b := NULL; END IF; b := b || s; END; "
            + "PROCEDURE split(p_s VARCHAR2, p_t IN OUT t_v) IS a PLS_INTEGER := 1; e PLS_INTEGER; n PLS_INTEGER := 0; BEGIN "
            + "LOOP e := INSTR(p_s, CHR(10), a); n := n + 1; "
            + "IF NVL(e, 0) = 0 THEN p_t(n) := SUBSTR(p_s, a); EXIT; END IF; "
            + "p_t(n) := SUBSTR(p_s, a, e - a); a := e + 1; END LOOP; END; "
            + "PROCEDURE einlesen(p_ids VARCHAR2, p_topics VARCHAR2) IS BEGIN split(p_ids, rid); split(p_topics, tp); END; ";

    // ================================================================== Skripte

    /**
     * Skript für die Bewertung einer Quelle wie im Reiter Test – beim Standard-Klassifizierer mit Spracherkennung und
     * Festlegen je Dokument (gleiches Ergebnis wie die Gruppen im Studio, nur mehr Aufrufe).
     */
    public static String scoreScript(CtxClassifyDao.Source s, String filter, int max, String topic, SentimentClassifier cls) {
        boolean standard = cls == null || cls.standard();
        boolean t = topic != null && !topic.trim().isEmpty();
        String key = s.key == null ? "ROWIDTOCHAR(d.ROWID)" : "d." + s.key;
        String sel = "SELECT ROWIDTOCHAR(d.ROWID) rid, " + key + " schluessel FROM " + s.table + " d"
                + (filter == null || filter.trim().isEmpty() ? "" : "\n              WHERE " + filter.trim().replace("\n", " "))
                + "\n              ORDER BY " + (s.key == null ? "d.ROWID" : "d." + s.key) + " FETCH FIRST " + max + " ROWS ONLY";
        String call = call(s.index, "r.rid", t ? topic.trim() : null, standard ? null : cls.name);
        StringBuilder b = new StringBuilder();
        if (!standard) {
            b.append("-- Stimmung mit dem trainierten Klassifizierer ").append(cls.name).append(" (-100 … +100)\n").append(TRAINED_NOTE)
             .append("BEGIN\n  ctx_doc.set_key_type('ROWID');\n  FOR r IN (").append(sel).append(") LOOP\n")
             .append("    dbms_output.put_line(r.schluessel || ': ' || ").append(call).append(");\n  END LOOP;\nEND;\n/");
            return b.toString();
        }
        b.append("-- Stimmung mit Oracles Standard-Klassifizierer (-100 … +100), Index mit AUTO_LEXER.\n").append(PIN_NOTE)
         .append("-- Das Studio fasst Dokumente gleicher Sprache zusammen – gleiches Ergebnis, weniger Aufrufe.\n")
         .append(standardHead())
         .append("  FOR r IN (").append(sel).append(") LOOP\n")
         .append(detect("    ", s.index, "r.rid"))
         .append(pin("    ", s.index, "r.rid", t))
         .append("    -- 3. bewerten\n    v := ").append(call).append(";\n")
         .append(restore("    "))
         .append("    dbms_output.put_line(r.schluessel || ' (' || lang || '): ' || v);\n  END LOOP;\n")
         .append("END;\n/");
        return b.toString();
    }

    /** Skript für ein Dokument mit mehreren Themen (Reiter Analyse im Modul Dokumente); null-Thema = Gesamt. */
    public static String docScript(String index, String rowid, List<String> topics, SentimentClassifier cls) {
        boolean standard = cls == null || cls.standard();
        List<String> ts = topics == null || topics.isEmpty() ? Collections.singletonList((String) null) : topics;
        boolean anyTopic = false;
        for (String t : ts) if (t != null) anyTopic = true;
        StringBuilder b = new StringBuilder();
        if (!standard) {
            b.append("-- Stimmung des Dokuments mit dem trainierten Klassifizierer ").append(cls.name).append(" (-100 … +100)\n").append(TRAINED_NOTE)
             .append("BEGIN\n  ctx_doc.set_key_type('ROWID');\n");
            for (String t : ts) {
                b.append("  dbms_output.put_line(").append(t == null ? "'Gesamt'" : ascii(t)).append(" || ': ' || ")
                 .append(call(index, Jdbc.lit(rowid), t, cls.name)).append(");\n");
            }
            return b.append("END;\n/").toString();
        }
        b.append("-- Stimmung des Dokuments mit Oracles Standard-Klassifizierer (-100 … +100), Index mit AUTO_LEXER.\n").append(PIN_NOTE)
         .append(standardHead())
         .append(detect("  ", index, Jdbc.lit(rowid)))
         .append(pin("  ", index, Jdbc.lit(rowid), anyTopic))
         .append("  -- 3. bewerten\n");
        for (String t : ts) {
            b.append("  dbms_output.put_line(").append(t == null ? "'Gesamt'" : ascii(t)).append(" || ' (' || lang || '): ' || ")
             .append(call(index, Jdbc.lit(rowid), t, null)).append(");\n");
        }
        return b.append(restore("  ")).append("END;\n/").toString();
    }

    private static final String TRAINED_NOTE = "-- Trainierte Klassifizierer hängen weder von NLS_LANGUAGE noch von der Sitzungssprache ab.\n";

    private static final String PIN_NOTE = "-- Fast jede AUTO_LEXER-Aktion (Thema, SENTIMENT, POLICY_*, CONTAINS, SNIPPET, MARKUP) legt die\n"
            + "-- Sitzung auf die aktuelle NLS_LANGUAGE fest; danach rechnet jede Gesamtbewertung in dieser Sprache\n"
            + "-- (ein englischer Text in einer deutschen Sitzung bekommt 0). Daher: Sprache erkennen,\n"
            + "-- NLS_LANGUAGE setzen, ein Aufruf mit Dummy-Thema legt fest, bewerten, NLS zurück.\n";

    private static String call(String index, String keyExpr, String topic, String cls) {
        return "ctx_doc.sentiment_aggregate(index_name => " + Jdbc.lit(index) + ", textkey => " + keyExpr
                + (topic != null ? ", topic => " + ascii(topic) : "") + (cls != null ? ", clsfier_name => " + Jdbc.lit(cls) : "") + ")";
    }

    /** Literal nur aus ASCII-Zeichen: Umlaute u. Ä. über UNISTR (Skripte laufen auch in SQL*Plus mit anderer Codepage). */
    static String ascii(String s) {
        boolean plain = true;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 126 || s.charAt(i) == '\\') plain = false;
        if (plain) return Jdbc.lit(s);
        StringBuilder b = new StringBuilder("UNISTR('");
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\'') b.append("''");
            else if (ch > 126 || ch == '\\' || ch < 32) b.append(String.format("\\%04X", (int) ch));
            else b.append(ch);
        }
        return b.append("')").toString();
    }

    private static String standardHead() {
        return "DECLARE\n  txt    CLOB;\n  probe  CLOB;\n  lang   VARCHAR2(64);\n"
                + "  v      NUMBER;\n  o_lang VARCHAR2(64);\n  o_date VARCHAR2(64);\n  o_sort VARCHAR2(64);\n"
                + "  PROCEDURE nls(p_par VARCHAR2, p_val VARCHAR2) IS\n  BEGIN\n"
                + "    EXECUTE IMMEDIATE 'ALTER SESSION SET ' || p_par || ' = ''' || UPPER(p_val) || '''';\n  END;\n"
                + "BEGIN\n"
                + "  SELECT MAX(DECODE(parameter, 'NLS_LANGUAGE', value)), MAX(DECODE(parameter, 'NLS_DATE_LANGUAGE', value)),\n"
                + "         MAX(DECODE(parameter, 'NLS_SORT', value))\n    INTO o_lang, o_date, o_sort FROM nls_session_parameters;\n"
                + "  ctx_doc.set_key_type('ROWID');\n";
    }

    private static String detect(String in, String index, String keyExpr) {
        return in + "-- 1. Sprache erkennen (Klartext wie im Reiter Text, die ersten 4000 Zeichen; der Index dient als Policy)\n"
                + in + "txt := NULL;\n" + in + "lang := LOWER(o_lang);\n"
                + in + "ctx_doc.filter(index_name => " + Jdbc.lit(index) + ", textkey => " + keyExpr + ", restab => txt, plaintext => TRUE);\n"
                + in + "probe := dbms_lob.substr(txt, 4000, 1);\n"
                + in + "IF probe IS NOT NULL THEN\n"
                + in + "  DECLARE\n" + in + "    lt   ctx_doc.language_tab;\n" + in + "    k    PLS_INTEGER;\n" + in + "    best NUMBER := -1;\n"
                + in + "  BEGIN\n"
                + in + "    ctx_doc.policy_languages(policy_name => " + Jdbc.lit(index) + ", document => probe, restab => lt);\n"
                + in + "    k := lt.FIRST;\n" + in + "    WHILE k IS NOT NULL LOOP\n"
                + in + "      IF lt(k).score > best THEN best := lt(k).score; lang := LOWER(lt(k).language); END IF;\n"
                + in + "      k := lt.NEXT(k);\n" + in + "    END LOOP;\n" + in + "  END;\n" + in + "END IF;\n";
    }

    private static String pin(String in, String index, String keyExpr, boolean topics) {
        return in + "-- 2. Sprache festlegen: NLS setzen, Aufruf mit Dummy-Thema"
                + (topics ? " (Themen rechnen in der aktuellen NLS_LANGUAGE)" : "") + "\n"
                + in + "nls('NLS_LANGUAGE', lang);\n"
                + in + "v := ctx_doc.sentiment_aggregate(index_name => " + Jdbc.lit(index) + ", textkey => " + keyExpr
                + ", topic => '" + PIN_TOPIC + "');\n";
    }

    private static String restore(String in) {
        return in + "nls('NLS_LANGUAGE', o_lang);\n" + in + "nls('NLS_DATE_LANGUAGE', o_date);\n" + in + "nls('NLS_SORT', o_sort);\n";
    }

    private static String need(String n) throws SQLException {
        if (!CtxClassifyDao.validName(n)) throw new SQLException("Ungültiger Name: " + n);
        return n;
    }
}
