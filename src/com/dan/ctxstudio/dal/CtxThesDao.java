package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.ThesModel;
import com.dan.ctxstudio.model.ThesOp;
import java.sql.*;
import java.util.*;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Thesauri über CTX_THES: Liste, Laden (CTX_USER_THES_PHRASES + EXPORT_THESAURUS), Thesaurus- und
 * Begriffsoperationen, Expansion über die Prozedur- und Funktionsform von CTX_THES.
 */
public class CtxThesDao {

    /** Operatoren der Expansion – gleichnamig als CTX_THES-Prozedur/-Funktion und als CONTAINS-Operator. */
    public static final String[] OPERATORS = {"SYN", "PT", "BT", "NT", "BTG", "NTG", "BTP", "NTP", "BTI", "NTI", "RT", "TT", "TR", "TRSYN"};

    /** Ein eigener Thesaurus mit Begriffszahl. */
    public static final class Info {
        public final String name;
        public final long terms;

        public Info(String name, long terms) {
            this.name = name;
            this.terms = terms;
        }

        @Override public String toString() { return name + "  ·  " + terms; }
    }

    /** Ergebnis einer Expansion: Zeilen {Ebene, Beziehung, Begriff} und der String der Funktionsform. */
    public static final class Expansion {
        public final List<Object[]> rows = new ArrayList<>();
        public String functionResult;
        public String functionCall;
    }

    private final Connection c;

    public CtxThesDao(CtxSession s) {
        this.c = s.getConnection();
    }

    public static boolean hasLevel(String op) {
        return ThesModel.kindOf(op) != null;
    }

    public static boolean hasLanguage(String op) {
        return "TR".equals(op) || "TRSYN".equals(op);
    }

    public static String describe(String op) {
        switch (op) {
            case "SYN": return "Synonymring des Begriffs (mit dem Begriff selbst)";
            case "PT": return "Vorzugsbegriff des Synonymrings";
            case "BT": return "Oberbegriffe aller Arten bis zur gewählten Ebene";
            case "NT": return "Unterbegriffe aller Arten bis zur gewählten Ebene";
            case "BTG": return "nur generische Oberbegriffe (BTG)";
            case "NTG": return "nur generische Unterbegriffe (NTG)";
            case "BTP": return "nur partitive Oberbegriffe – das Ganze (BTP)";
            case "NTP": return "nur partitive Unterbegriffe – die Teile (NTP)";
            case "BTI": return "nur Oberbegriffe als Klasse einer Instanz (BTI)";
            case "NTI": return "nur Instanzen (NTI)";
            case "RT": return "verwandte Begriffe";
            case "TT": return "oberster Oberbegriff (Top Term)";
            case "TR": return "Übersetzungen in die gewählte Sprache";
            case "TRSYN": return "Übersetzungen des Begriffs und seiner Synonyme";
            default: return op;
        }
    }

    // ================================================================== Katalog

    public List<Info> thesauri() throws SQLException {
        return Jdbc.query(c, "SELECT t.ths_name, (SELECT COUNT(*) FROM ctx_user_thes_phrases p WHERE p.thp_thesaurus = t.ths_name) "
                + "FROM ctx_user_thesauri t ORDER BY t.ths_name", rs -> new Info(rs.getString(1), rs.getLong(2)));
    }

    /** Gibt es irgendwo einen Thesaurus DEFAULT (den Operatoren ohne Thesaurusnamen verwenden)? */
    public boolean defaultExists() throws SQLException {
        return Jdbc.count(c, "SELECT COUNT(*) FROM ctx_thesauri WHERE ths_name = 'DEFAULT'") > 0;
    }

    public List<String> contextIndexes() throws SQLException {
        // Join auf USER_INDEXES: Policies (CTX_DDL.CREATE_POLICY) stehen auch in CTX_USER_INDEXES, haben aber keinen Index
        return Jdbc.query(c, "SELECT ci.idx_name FROM ctx_user_indexes ci JOIN user_indexes ui ON ui.index_name = ci.idx_name "
                + "WHERE ci.idx_type = 'CONTEXT' AND ci.idx_name " + CtxSentimentDao.NOT_CLASSIFIER_INDEX + " ORDER BY ci.idx_name", rs -> rs.getString(1));
    }

    // ================================================================== Laden

    public ThesModel load(String name) throws SQLException {
        List<String[]> phrases = Jdbc.query(c, "SELECT thp_phrase, thp_qualifier, thp_scope_note FROM ctx_user_thes_phrases WHERE thp_thesaurus = ?",
                rs -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3)}, name);
        String dump = export(name);
        ThesModel m = ThesModel.parse(name, phrases, dump);
        m.caseSensitive = caseSensitive(name, phrases);
        return m;
    }

    public String export(String name) throws SQLException {
        String block = "DECLARE d CLOB; BEGIN ctx_thes.export_thesaurus(?, d); ? := d; END;";
        SqlLog.query("ctx_thes.export_thesaurus(" + Jdbc.lit(name) + ", :dump)");
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.setString(1, name);
            cs.registerOutParameter(2, Types.CLOB);
            cs.execute();
            return Jdbc.clobToString(cs.getClob(2));
        }
    }

    /**
     * Groß-/Kleinschreibung: kein View zeigt sie. Probe: einen vorhandenen Begriff in anderer Schreibweise
     * nachschlagen – findet CTX_THES ihn, ist der Thesaurus case-insensitiv (DRG-11704 sonst).
     */
    private Boolean caseSensitive(String name, List<String[]> phrases) throws SQLException {
        Set<String> all = new HashSet<>();
        for (String[] p : phrases) all.add(p[0]);
        String probe = null;
        for (String[] p : phrases) {
            String lower = p[0].toLowerCase(Locale.ROOT), upper = p[0].toUpperCase(Locale.ROOT);
            String other = !lower.equals(p[0]) ? lower : !upper.equals(p[0]) ? upper : null;
            if (other != null && !all.contains(other)) { probe = other; break; }
        }
        if (probe == null) return null;
        String block = "DECLARE b BOOLEAN; BEGIN b := ctx_thes.has_relation(?, 'ANY', ?); ? := 'I'; "
                + "EXCEPTION WHEN OTHERS THEN IF SQLERRM LIKE '%DRG-11704%' THEN ? := 'S'; ELSE ? := '?'; END IF; END;";
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.setString(1, probe);
            cs.setString(2, name);
            cs.registerOutParameter(3, Types.VARCHAR);
            cs.registerOutParameter(4, Types.VARCHAR);
            cs.registerOutParameter(5, Types.VARCHAR);
            cs.execute();
            String r = cs.getString(3);
            if (r == null) r = cs.getString(4);
            if (r == null) r = cs.getString(5);
            return "S".equals(r) ? Boolean.TRUE : "I".equals(r) ? Boolean.FALSE : null;
        }
    }

    // ================================================================== Thesaurus-Operationen

    public static String createScript(String name, boolean caseSensitive) {
        return "BEGIN ctx_thes.create_thesaurus(" + Jdbc.lit(name) + ", " + (caseSensitive ? "TRUE" : "FALSE") + "); END;";
    }

    public static String renameScript(String name, String newName) {
        return "BEGIN ctx_thes.alter_thesaurus(" + Jdbc.lit(name) + ", 'RENAME', " + Jdbc.lit(newName) + "); END;";
    }

    public static String truncateScript(String name) {
        return "BEGIN ctx_thes.alter_thesaurus(" + Jdbc.lit(name) + ", 'TRUNCATE'); END;";
    }

    public static String dropScript(String name) {
        return "BEGIN ctx_thes.drop_thesaurus(" + Jdbc.lit(name) + "); END;";
    }

    public static String renamePhraseScript(String thes, String phrase, String newPhrase) {
        return "BEGIN ctx_thes.alter_phrase(" + Jdbc.lit(thes) + ", " + Jdbc.lit(phrase) + ", 'RENAME', " + Jdbc.lit(newPhrase) + "); END;";
    }

    public boolean exists(String name) throws SQLException {
        return Jdbc.count(c, "SELECT COUNT(*) FROM ctx_user_thesauri WHERE ths_name = ?", name) > 0;
    }

    public void execute(String block) throws SQLException {
        Jdbc.plsql(c, block);
    }

    /** Führt die Änderungen einzeln aus; liefert die Zahl der erfolgreichen, wirft beim ersten Fehler. */
    public void apply(String thes, List<ThesOp> ops, int[] done) throws SQLException {
        done[0] = 0;
        for (ThesOp o : ops) {
            Jdbc.plsql(c, "BEGIN " + o.call(thes) + "; END;");
            done[0]++;
        }
    }

    // ================================================================== Aufbau aus einem Modell (Import, Kopie)

    /** Temporärer Name beim Ersetzen – Präfix CTXS_TEST_ ist für das Studio reserviert. */
    public static final String TEMP_THESAURUS = "CTXS_TEST_THES";
    private static final int BLOCK = 250;
    private static final Pattern FAILED_CALL = Pattern.compile("Aufruf (\\d+): ");

    /** Fehler beim Aufbau, mit der Nummer des gescheiterten Aufrufs (1-basiert, 0 = vor den Aufrufen). */
    public static final class BuildException extends SQLException {
        public final int call;

        BuildException(String msg, int call, Throwable cause) {
            super(msg, cause);
            this.call = call;
        }
    }

    /**
     * Legt einen neuen Thesaurus an und führt die Aufrufe in Blöcken aus. Scheitert ein Aufruf, wird der Thesaurus
     * wieder gelöscht – alles oder nichts.
     */
    public void build(String name, boolean caseSensitive, List<ThesOp> ops, IntConsumer progress) throws SQLException {
        if (exists(name)) throw new BuildException("Den Thesaurus " + name + " gibt es schon.", 0, null);
        Jdbc.plsql(c, createScript(name, caseSensitive));
        try {
            for (int from = 0; from < ops.size(); from += BLOCK) {
                int to = Math.min(ops.size(), from + BLOCK);
                Jdbc.plsql(c, block(name, ops, from, to));
                if (progress != null) progress.accept(to);
            }
        } catch (SQLException e) {
            try {
                Jdbc.plsql(c, dropScript(name));
            } catch (SQLException ignore) {
                SqlLog.warn("Thesaurus " + name + " ließ sich nach dem Fehler nicht entfernen: " + ignore.getMessage());
            }
            Matcher m = FAILED_CALL.matcher(String.valueOf(e.getMessage()));
            int call = m.find() ? Integer.parseInt(m.group(1)) : 0;
            throw new BuildException(e.getMessage(), call, e);
        }
    }

    /**
     * Ersetzt einen vorhandenen Thesaurus: Aufbau unter {@link #TEMP_THESAURUS}, erst danach Original löschen und
     * umbenennen. Scheitert der Aufbau, bleibt das Original unverändert.
     */
    public void replace(String target, boolean caseSensitive, List<ThesOp> ops, IntConsumer progress) throws SQLException {
        if (!exists(target)) throw new BuildException("Den Thesaurus " + target + " gibt es nicht.", 0, null);
        if (exists(TEMP_THESAURUS)) Jdbc.plsql(c, dropScript(TEMP_THESAURUS));
        build(TEMP_THESAURUS, caseSensitive, ops, progress);
        Jdbc.plsql(c, dropScript(target));
        try {
            Jdbc.plsql(c, renameScript(TEMP_THESAURUS, target));
        } catch (SQLException e) {
            throw new BuildException(target + " ist gelöscht, die Umbenennung scheiterte – der neue Stand liegt unter "
                    + TEMP_THESAURUS + ": " + e.getMessage(), 0, e);
        }
    }

    /** Ein Block mit fortlaufender Nummer je Aufruf, damit ein Fehler den Aufruf nennt. */
    static String block(String thes, List<ThesOp> ops, int from, int to) {
        StringBuilder sb = new StringBuilder("DECLARE n PLS_INTEGER := 0;\nBEGIN\n");
        for (int i = from; i < to; i++) sb.append("  n := ").append(i + 1).append("; ").append(ops.get(i).call(thes)).append(";\n");
        sb.append("EXCEPTION WHEN OTHERS THEN raise_application_error(-20001, 'Aufruf ' || n || ': ' || SQLERRM);\nEND;");
        return sb.toString();
    }

    /** Lesbares Skript aller Aufrufe (für Vorschau und Live-DDL). */
    public static String script(String thes, boolean caseSensitive, List<ThesOp> ops, int maxLines) {
        StringBuilder sb = new StringBuilder();
        sb.append("-- ").append(ops.size()).append(" Aufrufe, ausgeführt in Blöcken zu ").append(BLOCK).append('\n');
        sb.append(createScript(thes, caseSensitive)).append("\n/\nBEGIN\n");
        int n = 0;
        for (ThesOp o : ops) {
            if (n++ >= maxLines) {
                sb.append("  -- … ").append(ops.size() - maxLines).append(" weitere\n");
                break;
            }
            sb.append("  ").append(o.call(thes)).append(";\n");
        }
        sb.append("END;\n/\n");
        return sb.toString();
    }

    // ================================================================== Expansion

    /**
     * Expansion über die Prozedurform (EXP_TAB mit XLEVEL, XREL, XPHRASE) und dieselbe Abfrage über die
     * Funktionsform (String wie {A}|{B}, so wie ihn der CONTAINS-Operator verwendet).
     */
    public Expansion expand(String op, String phrase, int level, String language, String thes) throws SQLException {
        String o = op.toLowerCase(Locale.ROOT);
        String args = hasLevel(op) ? "p, lv, t" : hasLanguage(op) ? "p, lg, t" : "p, t";
        String block = "DECLARE r ctx_thes.exp_tab; o CLOB; f VARCHAR2(32767); i PLS_INTEGER; "
                + "p VARCHAR2(4000) := ?; t VARCHAR2(128) := ?; lv NUMBER := ?; lg VARCHAR2(64) := ?; "
                + "BEGIN ctx_thes." + o + "(r, " + args + "); "
                + "i := r.FIRST; WHILE i IS NOT NULL LOOP "
                + "o := o || r(i).xlevel || CHR(9) || r(i).xrel || CHR(9) || r(i).xphrase || CHR(10); i := r.NEXT(i); END LOOP; "
                + "BEGIN f := ctx_thes." + o + "(" + args + "); EXCEPTION WHEN VALUE_ERROR THEN f := NULL; END; "
                + "? := o; ? := f; END;";
        Expansion e = new Expansion();
        e.functionCall = "ctx_thes." + o + "(" + Jdbc.lit(phrase)
                + (hasLevel(op) ? ", " + level : hasLanguage(op) ? ", " + Jdbc.lit(language) : "") + ", " + Jdbc.lit(thes) + ")";
        SqlLog.query(e.functionCall);
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.setString(1, phrase);
            cs.setString(2, thes);
            cs.setInt(3, level);
            cs.setString(4, language);
            cs.registerOutParameter(5, Types.CLOB);
            cs.registerOutParameter(6, Types.VARCHAR);
            cs.execute();
            String rows = Jdbc.clobToString(cs.getClob(5));
            e.functionResult = cs.getString(6);
            if (rows != null) {
                for (String line : rows.split("\n")) {
                    if (line.isEmpty()) continue;
                    String[] f = line.split("\t", 3);
                    if (f.length < 3) continue;
                    Integer lv;
                    try { lv = Integer.valueOf(f[0].trim()); } catch (NumberFormatException x) { lv = null; }
                    String rel = f[1].endsWith(":") ? f[1].substring(0, f[1].length() - 1) : f[1];
                    e.rows.add(new Object[]{lv, rel, f[2]});
                }
            }
        }
        return e;
    }

    /** Der passende CONTAINS-Ausdruck, z. B. NT(schiff, 2, KUESTE) oder TR(leuchtturm, ENGLISH, KUESTE). */
    public static String containsQuery(String op, String term, int level, String language, String thes) {
        String t = queryTerm(term);
        if (hasLevel(op)) return op + "(" + t + ", " + level + ", " + thes + ")";
        if (hasLanguage(op)) return op + "(" + t + ", " + language + ", " + thes + ")";
        return op + "(" + t + ", " + thes + ")";
    }

    /** Begriff für CONTAINS: einfache Wörter und Phrasen bleiben, Sonderzeichen werden mit {…} maskiert. */
    public static String queryTerm(String term) {
        String t = term.trim();
        return t.matches("[\\p{L}\\p{N}_ ]+") ? t : "{" + t.replace("}", "}}") + "}";
    }
}
