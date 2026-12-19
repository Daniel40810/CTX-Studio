package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.*;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extraktions-Policies (CTX_ENTITY): Katalog, Regeln, Stopp-Entitäten, Wörterbuch, Kompilieren, Extrahieren.
 * <p>
 * An der Datenbank geprüft (21c): Ein syntaktisch falscher Ausdruck wird von ADD_EXTRACT_RULE und COMPILE
 * angenommen; danach scheitert jeder Aufruf, der die Rule Engine lädt (EXTRACT, ADD_*, IMPORT_DICTIONARY), mit
 * DRG-13735 und der Regel-ID. Deshalb prüft {@link #validate} einen Entwurf zuerst in der temporären Policy
 * {@value #TEMP_POLICY}, und nach jedem Speichern lädt ein Probelauf die Engine. Das Wörterbuch lässt sich nur als
 * Ganzes ersetzen (Löschen, dann Import); ein Import mit Fehler kann es halb geladen zurücklassen. IMPORT_DICTIONARY
 * überliest hinter jedem 270-Zeichen-Stück ein Zeichen – der CLOB kommt deshalb aus
 * {@link EntityDictionary#toImportXml()}, und nach dem Laden zählt {@link #verifyDictionary} nach.
 */
public class CtxEntityDao {

    public static final String TEMP_POLICY = "CTXS_TEST_EXTRACT";
    public static final String TEMP_LEXER = "CTXS_TEST_EXTLEX";
    private static final Pattern RULE_ERROR = Pattern.compile("DRG-13735[^\"]*\"(\\d+)\"");
    private static final Pattern NAME = Pattern.compile("[A-Z][A-Z0-9_$#]{0,29}");

    private final Connection c;
    private final CtxSession session;

    public CtxEntityDao(CtxSession s) {
        this.session = s;
        this.c = s.getConnection();
    }

    static String need(String n) throws SQLException {
        if (n == null || !NAME.matcher(n).matches()) throw new SQLException("Ungültiger Name: " + n);
        return n;
    }

    public static boolean validName(String n) {
        return n != null && NAME.matcher(n).matches();
    }

    /** Regel-ID aus DRG-13735 („Syntaxfehler in der Extraktionsregel: "3"“), sonst null. */
    public static Integer brokenRule(String message) {
        if (message == null) return null;
        Matcher m = RULE_ERROR.matcher(message);
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }

    // ================================================================== Katalog

    public List<EntityPolicy> policies() throws SQLException {
        Map<String, EntityPolicy> m = new LinkedHashMap<>();
        for (String n : Jdbc.query(c, "SELECT epl_name FROM ctx_user_extract_policies ORDER BY epl_name", rs -> rs.getString(1))) {
            EntityPolicy p = new EntityPolicy();
            p.name = n;
            m.put(n, p);
        }
        for (String[] r : Jdbc.query(c, "SELECT epv_policy_name, epv_class, epv_object, epv_attribute, epv_value FROM ctx_user_extract_policy_values "
                + "ORDER BY epv_policy_name, epv_attribute", rs -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)})) {
            EntityPolicy p = m.get(r[0]);
            if (p == null) continue;
            if ("LEXER".equals(r[1])) {
                p.lexerObject = r[2];
                p.lexer.put(r[3], r[4]);
            } else if ("INCLUDE_RULES".equals(r[3])) {
                p.includeRules = "YES".equalsIgnoreCase(r[4]);
            } else if ("INCLUDE_DICTIONARY".equals(r[3])) {
                p.includeDictionary = "YES".equalsIgnoreCase(r[4]);
            }
        }
        for (Object[] r : Jdbc.query(c, "SELECT erl_policy_name, COUNT(DISTINCT erl_rule_id), COUNT(DISTINCT CASE WHEN erl_status <> 'compiled' THEN erl_rule_id END) "
                + "FROM ctx_user_extract_rules GROUP BY erl_policy_name", rs -> new Object[]{rs.getString(1), rs.getInt(2), rs.getInt(3)})) {
            EntityPolicy p = m.get((String) r[0]);
            if (p == null) continue;
            p.rules = (Integer) r[1];
            p.pending += (Integer) r[2];
        }
        for (Object[] r : Jdbc.query(c, "SELECT ese_policy_name, COUNT(*), SUM(CASE WHEN ese_status <> 'compiled' THEN 1 ELSE 0 END) "
                + "FROM ctx_user_extract_stop_entities GROUP BY ese_policy_name", rs -> new Object[]{rs.getString(1), rs.getInt(2), rs.getInt(3)})) {
            EntityPolicy p = m.get((String) r[0]);
            if (p == null) continue;
            p.stops = (Integer) r[1];
            p.pending += (Integer) r[2];
        }
        return new ArrayList<>(m.values());
    }

    public List<EntityRule> rules(String policy) throws SQLException {
        return Jdbc.query(c, "SELECT erl_rule_id, erl_language, erl_rule, erl_type, erl_comments, erl_status FROM ctx_user_extract_rules "
                + "WHERE erl_policy_name = ? AND erl_rule_subid = 0 ORDER BY erl_rule_id", rs -> {
                    EntityRule r = new EntityRule();
                    r.id = rs.getInt(1);
                    r.language = rs.getString(2) == null ? "all" : rs.getString(2);
                    r.expression = rs.getString(3) == null ? "" : rs.getString(3);
                    r.type = rs.getString(4) == null ? "" : rs.getString(4);
                    r.comments = rs.getString(5) == null ? "" : rs.getString(5);
                    r.status = rs.getString(6);
                    return r;
                }, policy);
    }

    public List<StopEntity> stops(String policy) throws SQLException {
        return Jdbc.query(c, "SELECT ese_name, ese_type, ese_comments, ese_status FROM ctx_user_extract_stop_entities WHERE ese_policy_name = ? "
                + "ORDER BY ese_type NULLS FIRST, ese_name NULLS FIRST", rs -> {
                    StopEntity s = new StopEntity(rs.getString(1), rs.getString(2), rs.getString(3));
                    s.status = rs.getString(4);
                    return s;
                }, policy);
    }

    /** Eigene Lexer-Preferences vom Typ AUTO_LEXER (nur die nimmt CREATE_EXTRACT_POLICY). */
    public List<String> autoLexers() throws SQLException {
        return Jdbc.query(c, "SELECT pre_name FROM ctx_user_preferences WHERE pre_class = 'LEXER' AND pre_object = 'AUTO_LEXER' ORDER BY 1",
                rs -> rs.getString(1));
    }

    public boolean policyExists(String name) throws SQLException {
        return Jdbc.count(c, "SELECT COUNT(*) FROM ctx_user_extract_policies WHERE epl_name = ?", name) > 0;
    }

    // ================================================================== Policies

    public static String createScript(String name, String lexer, boolean rules, boolean dict) {
        return "BEGIN\n  ctx_entity.create_extract_policy(\n    policy_name                 => " + Jdbc.lit(name) + ",\n    lexer                       => "
                + (lexer == null ? "NULL" : Jdbc.lit(lexer)) + ",\n    include_supplied_rules      => " + (rules ? "TRUE" : "FALSE")
                + ",\n    include_supplied_dictionary => " + (dict ? "TRUE" : "FALSE") + ");\nEND;\n/\n";
    }

    public void createPolicy(String name, String lexer, boolean rules, boolean dict) throws SQLException {
        need(name);
        if (lexer != null) need(lexer);
        Jdbc.plsql(c, "BEGIN ctx_entity.create_extract_policy(" + Jdbc.lit(name) + ", " + (lexer == null ? "NULL" : Jdbc.lit(lexer)) + ", "
                + (rules ? "TRUE" : "FALSE") + ", " + (dict ? "TRUE" : "FALSE") + "); END;");
    }

    public void dropPolicy(String name) throws SQLException {
        Jdbc.plsql(c, "BEGIN ctx_entity.drop_extract_policy(" + Jdbc.lit(need(name)) + "); END;");
    }

    private void dropQuietly(String name) {
        try {
            if (policyExists(name)) dropPolicy(name);
        } catch (SQLException e) {
            SqlLog.warn("Temporäre Policy " + name + " ließ sich nicht entfernen: " + e.getMessage());
        }
    }

    /**
     * Neue Policy mit den Einstellungen einer anderen (Lexer-Werte über eine temporäre AUTO_LEXER-Preference,
     * falls sie vom Standard abweichen), dazu deren Regeln und Stopp-Entitäten. Scheitert etwas, wird die neue
     * Policy wieder gelöscht.
     */
    public void copyPolicy(EntityPolicy src, String target, Consumer<String> step) throws SQLException {
        need(target);
        if (policyExists(target)) throw new SQLException("Die Policy " + target + " gibt es schon.");
        List<EntityRule> rs = rules(src.name);
        List<StopEntity> ss = stops(src.name);
        boolean lexer = !src.defaultLexer();
        boolean created = false;
        try {
            step.accept("Policy " + target);
            if (lexer) {
                dropPrefQuietly(TEMP_LEXER);
                StringBuilder b = new StringBuilder("BEGIN ctx_ddl.create_preference(").append(Jdbc.lit(TEMP_LEXER)).append(", ").append(Jdbc.lit(src.lexerObject)).append(");");
                for (Map.Entry<String, String> e : src.lexer.entrySet()) {
                    b.append(" ctx_ddl.set_attribute(").append(Jdbc.lit(TEMP_LEXER)).append(", ").append(Jdbc.lit(e.getKey())).append(", ").append(Jdbc.lit(e.getValue())).append(");");
                }
                Jdbc.plsql(c, b.append(" END;").toString());
            }
            createPolicy(target, lexer ? TEMP_LEXER : null, src.includeRules, src.includeDictionary);
            created = true;
            if (lexer) dropPrefQuietly(TEMP_LEXER);
            step.accept(rs.size() + " Regeln, " + ss.size() + " Stopp-Entitäten");
            for (EntityRule r : rs) {
                if ("to be deleted".equals(r.status)) continue;
                Jdbc.plsql(c, "BEGIN ctx_entity.add_extract_rule(" + Jdbc.lit(target) + ", " + r.id + ", " + Jdbc.lit(r.toXml()) + "); END;");
            }
            for (StopEntity s : ss) {
                if ("to be deleted".equals(s.status)) continue;
                Jdbc.plsql(c, "BEGIN ctx_entity.add_stop_entity(" + Jdbc.lit(target) + ", " + lit(s.name) + ", " + lit(s.type) + ", " + lit(s.comments) + "); END;");
            }
            step.accept("COMPILE");
            compile(target);
        } catch (SQLException e) {
            if (lexer) dropPrefQuietly(TEMP_LEXER);
            if (created) dropQuietly(target);
            throw e;
        }
    }

    private void dropPrefQuietly(String name) {
        try {
            if (Jdbc.count(c, "SELECT COUNT(*) FROM ctx_user_preferences WHERE pre_name = ?", name) > 0) {
                Jdbc.plsql(c, "BEGIN ctx_ddl.drop_preference(" + Jdbc.lit(name) + "); END;");
            }
        } catch (SQLException e) {
            SqlLog.warn("Temporäre Preference " + name + " ließ sich nicht entfernen: " + e.getMessage());
        }
    }

    private static String lit(String s) { return s == null ? "NULL" : Jdbc.lit(s); }

    // ================================================================== Kompilieren, Probelauf

    public void compile(String policy) throws SQLException {
        Jdbc.plsql(c, "BEGIN ctx_entity.compile(" + Jdbc.lit(need(policy)) + "); END;");
    }

    /**
     * Lädt die Rule Engine mit einem kurzen Text – einmal je Sprache der Regeln. Liefert null, wenn alles lädt,
     * sonst die Meldung (mit DRG-13735 und Regel-ID, wenn eine Regel schuld ist).
     */
    public String probe(String policy, Collection<String> languages) {
        Set<String> langs = new LinkedHashSet<>();
        langs.add("english");
        if (languages != null) for (String l : languages) if (l != null && !"all".equalsIgnoreCase(l)) langs.add(l.toLowerCase(Locale.ROOT));
        for (String l : langs) {
            try {
                extract(policy, "x", l, null);
            } catch (SQLException e) {
                return e.getMessage();
            }
        }
        return null;
    }

    public String extract(String policy, String text, String language, String types) throws SQLException {
        return new CtxAnalysisDao(session).extract(policy, text, language, types);
    }

    // ================================================================== Entwurf prüfen und speichern

    /** Fehler beim Prüfen in der temporären Policy: Meldung und – wenn bekannt – die schuldige Regel. */
    public static final class RuleCheck extends SQLException {
        public final Integer ruleId;

        RuleCheck(String msg, Integer ruleId, Throwable cause) {
            super(msg, cause);
            this.ruleId = ruleId;
        }
    }

    /**
     * Prüft Regeln in {@value #TEMP_POLICY}: Anlegen (DRG-13700/13727 je Regel), COMPILE und Laden der Engine
     * (DRG-13735). Die echte Policy bleibt unberührt.
     */
    public void validate(List<EntityRule> rules, Consumer<String> step) throws SQLException {
        dropQuietly(TEMP_POLICY);
        try {
            step.accept("Prüfen in " + TEMP_POLICY);
            createPolicy(TEMP_POLICY, null, false, false);
            Set<String> langs = new HashSet<>();
            for (EntityRule r : rules) {
                langs.add(r.lang());
                try {
                    Jdbc.plsql(c, "BEGIN ctx_entity.add_extract_rule(" + Jdbc.lit(TEMP_POLICY) + ", " + r.id + ", " + Jdbc.lit(r.toXml()) + "); END;");
                } catch (SQLException e) {
                    Integer bad = brokenRule(e.getMessage());
                    throw new RuleCheck(e.getMessage(), bad != null ? bad : r.id, e);
                }
            }
            compile(TEMP_POLICY);
            String err = probe(TEMP_POLICY, langs);
            if (err != null) throw new RuleCheck(err, brokenRule(err), null);
        } finally {
            dropQuietly(TEMP_POLICY);
        }
    }

    /**
     * Entwurf speichern: erst in der temporären Policy prüfen, dann Entfernen, ggf. COMPILE, Anlegen, COMPILE und
     * ein Probelauf an der echten Policy. Bei einem Fehler nennt die Meldung den Aufruf.
     */
    public void apply(String policy, EntityDraft draft, Consumer<String> step) throws SQLException {
        need(policy);
        validate(draft.finalRules(), step);
        List<EntityDraft.Call> calls = draft.calls(policy);
        int n = 0;
        for (EntityDraft.Call call : calls) {
            n++;
            step.accept(call.label + " (" + n + " von " + calls.size() + ")");
            try {
                Jdbc.plsql(c, call.plsql);
            } catch (SQLException e) {
                throw new SQLException("Aufruf " + n + " von " + calls.size() + " (" + call.label + "): " + e.getMessage(), e);
            }
        }
        Set<String> langs = new HashSet<>();
        for (EntityRule r : draft.finalRules()) langs.add(r.lang());
        String err = probe(policy, langs);
        if (err != null) throw new RuleCheck("Gespeichert, aber die Policy lädt nicht: " + err, brokenRule(err), null);
    }

    /**
     * Entwurf ausprobieren, ohne die Policy anzufassen: temporäre Policy mit gleichen Einstellungen (eingebaute
     * Regeln/Wörterbuch), Regeln, Stopp-Entitäten und Wörterbuch des Entwurfs.
     */
    public String extractDraft(EntityPolicy base, EntityDraft draft, EntityDictionary dict, String text, String language, String types,
            Consumer<String> step) throws SQLException {
        dropQuietly(TEMP_POLICY);
        try {
            step.accept("Entwurf in " + TEMP_POLICY);
            createPolicy(TEMP_POLICY, null, base != null && base.includeRules, base != null && base.includeDictionary);
            for (EntityRule r : draft.finalRules()) {
                Jdbc.plsql(c, "BEGIN ctx_entity.add_extract_rule(" + Jdbc.lit(TEMP_POLICY) + ", " + r.id + ", " + Jdbc.lit(r.toXml()) + "); END;");
            }
            for (StopEntity s : draft.finalStops()) {
                if (s.problem() != null) continue;
                Jdbc.plsql(c, "BEGIN ctx_entity.add_stop_entity(" + Jdbc.lit(TEMP_POLICY) + ", " + lit(s.name) + ", " + lit(s.type) + ", NULL); END;");
            }
            if (dict != null && !dict.entries.isEmpty() && dict.problems().isEmpty()) importClob(TEMP_POLICY, dict);
            compile(TEMP_POLICY);
            step.accept("EXTRACT");
            return extract(TEMP_POLICY, text, language, types);
        } finally {
            dropQuietly(TEMP_POLICY);
        }
    }

    // ================================================================== Wörterbuch

    public static String dictionaryScript(String policy, EntityDictionary d) {
        StringBuilder b = new StringBuilder("-- Wörterbuch ersetzen: das alte löschen (DRG-13713, wenn keins geladen ist), das neue laden, kompilieren\n");
        b.append("BEGIN\n  ctx_entity.import_dictionary(").append(Jdbc.lit(policy)).append(", NULL, isdrop => TRUE);\nEXCEPTION WHEN OTHERS THEN\n")
                .append("  IF SQLERRM NOT LIKE '%DRG-13713%' THEN RAISE; END IF;\nEND;\n/\n");
        if (d != null && !d.entries.isEmpty()) {
            List<String> parts;
            try {
                parts = d.importParts();
            } catch (IllegalStateException e) {
                return b.append("-- ").append(e.getMessage()).append('\n').toString();
            }
            b.append("-- IMPORT_DICTIONARY liest den CLOB in Stücken zu ").append(EntityDictionary.IMPORT_PIECE)
                    .append(" Zeichen und überliest danach je ein Zeichen.\n")
                    .append("-- Deshalb reines ASCII (Umlaute als &#nnn;) und Leerzeichen an jeder Bruchstelle.\n")
                    .append("-- In SQL*Plus / SQL Developer vorher SET DEFINE OFF (wegen &).\n")
                    .append("DECLARE\n  x CLOB;\nBEGIN\n");
            boolean first = true;
            for (String part : parts) {
                b.append(first ? "  x := " : "  x := x || ");
                if (part.trim().isEmpty()) b.append("RPAD(' ', ").append(part.length()).append(");  -- Bruchstelle");
                else b.append(Jdbc.lit(part)).append(';');
                b.append('\n');
                first = false;
            }
            b.append("  ctx_entity.import_dictionary(").append(Jdbc.lit(policy)).append(", x);\nEND;\n/\n");
        }
        b.append("BEGIN\n  ctx_entity.compile(").append(Jdbc.lit(policy)).append(");\nEND;\n/\n");
        return b.toString();
    }

    /** Wörterbuch löschen; ohne geladenes Wörterbuch (DRG-13713) ist das kein Fehler. */
    public void dropDictionary(String policy) throws SQLException {
        try {
            Jdbc.plsql(c, "BEGIN ctx_entity.import_dictionary(" + Jdbc.lit(need(policy)) + ", NULL, TRUE); END;");
        } catch (SQLException e) {
            if (e.getMessage() == null || !e.getMessage().contains("DRG-13713")) throw e;
        }
    }

    private void importClob(String policy, EntityDictionary d) throws SQLException {
        String xml = d.toImportXml();
        SqlLog.sql("ctx_entity.import_dictionary(" + Jdbc.lit(policy) + ", <" + d.entries.size() + " Einträge, " + xml.length() + " Zeichen XML>)");
        Clob clob = c.createClob();
        try (CallableStatement cs = c.prepareCall("BEGIN ctx_entity.import_dictionary(?, ?); END;")) {
            cs.setString(1, policy);
            clob.setString(1, xml);
            cs.setClob(2, clob);
            cs.execute();
        } finally {
            clob.free();
        }
    }

    /** Ergebnis der Probe nach dem Laden: wie viele Paare „Begriff → Typ“ EXTRACT aus dem Wörterbuch wiederfindet. */
    public static final class DictCheck {
        public int expected;
        public int found;
        public final List<String> missing = new ArrayList<>();

        public boolean complete() { return found >= expected; }
    }

    /**
     * Alle Begriffe als eigene Absätze in einen Probetext legen, mit 'english' extrahieren und die Treffer aus dem
     * Benutzer-Wörterbuch zählen (Groß-/Kleinschreibung egal, wie bei Oracle). Stopp-Entitäten unterdrücken Treffer.
     */
    public DictCheck verifyDictionary(String policy, EntityDictionary d) throws SQLException {
        DictCheck r = new DictCheck();
        Map<String, String> want = new LinkedHashMap<>();
        Set<String> values = new LinkedHashSet<>();
        for (EntityDictionary.Entry e : d.entries) {
            String v = e.value.trim(), t = e.type.trim();
            want.put(v.toLowerCase(Locale.ROOT) + "\u0001" + t.toLowerCase(Locale.ROOT), v + " → " + t);
            values.add(v);
        }
        r.expected = want.size();
        if (want.isEmpty()) return r;
        StringBuilder text = new StringBuilder();
        for (String v : values) text.append(v).append("\n\n");
        List<EntityHit> hits;
        try {
            hits = EntityHit.parse(extract(policy, text.toString(), "english", null));
        } catch (SQLException e) {
            throw e;
        } catch (Exception e) {
            throw new SQLException("Ergebnis der Probe nicht lesbar: " + e.getMessage(), e);
        }
        Set<String> got = new HashSet<>();
        for (EntityHit h : hits) {
            if ("UserDictionary".equals(h.source)) got.add(h.text.toLowerCase(Locale.ROOT) + "\u0001" + h.type.toLowerCase(Locale.ROOT));
        }
        for (Map.Entry<String, String> e : want.entrySet()) {
            if (got.contains(e.getKey())) r.found++;
            else r.missing.add(e.getValue());
        }
        return r;
    }

    /**
     * Wörterbuch ersetzen: löschen, laden, kompilieren, Probelauf, Nachzählen. Nach einem Fehler beim Laden wird es
     * wieder gelöscht. Liefert die Probe (null bei leerem Wörterbuch).
     */
    public DictCheck replaceDictionary(String policy, EntityDictionary d, Consumer<String> step) throws SQLException {
        need(policy);
        step.accept("Altes Wörterbuch löschen");
        dropDictionary(policy);
        if (d != null && !d.entries.isEmpty()) {
            step.accept(d.entries.size() + " Einträge laden");
            try {
                importClob(policy, d);
            } catch (SQLException e) {
                try {
                    dropDictionary(policy);
                    compile(policy);
                } catch (SQLException ignore) {
                    SqlLog.warn("Halb geladenes Wörterbuch ließ sich nicht entfernen: " + ignore.getMessage());
                }
                throw e;
            }
        }
        step.accept("COMPILE");
        compile(policy);
        String err = probe(policy, null);
        if (err != null) throw new RuleCheck("Wörterbuch geladen, aber die Policy lädt nicht: " + err, brokenRule(err), null);
        if (d == null || d.entries.isEmpty()) return null;
        step.accept("Probe");
        return verifyDictionary(policy, d);
    }
}
