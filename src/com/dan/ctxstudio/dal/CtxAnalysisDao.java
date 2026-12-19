package com.dan.ctxstudio.dal;

import java.sql.*;
import java.util.*;

/**
 * Textanalyse (Stufe D2): CTX_DOC.POLICY_LANGUAGES/STEMS/NOUN_PHRASES/PART_OF_SPEECH und CTX_ENTITY.EXTRACT – alles
 * In-Memory, ohne Ergebnistabellen. Sentiment steht in {@link CtxSentimentDao} (Sprache je Dokument festgelegt).
 * <p>
 * Die vier POLICY-Funktionen verlangen eine Policy mit AUTO_LEXER (sonst DRG-11147…11149/DRG-52404); Entity-Policies
 * sind dort nicht erlaubt (DRG-13706). Ohne eigene AUTO_LEXER-Policy nutzt das Studio die temporäre Policy
 * {@value #TEMP_POLICY} (Lexer {@value #TEMP_LEXER}): angelegt beim ersten Bedarf, entfernt beim Trennen bzw. Beenden.
 * Gemessen (21.3): Der erste Aufruf auf einer frisch angelegten AUTO_LEXER-Policy lädt das Lexikon (~8,5 s), jeder
 * weitere auf derselben Policy kostet Millisekunden – früher wurde sie je Aufruf neu angelegt und wieder entfernt.
 */
public class CtxAnalysisDao {

    public static final String TEMP_LEXER = "CTXS_TEST_AUTOLEX";
    public static final String TEMP_POLICY = "CTXS_TEST_ANALYSE";

    /** Art der Analyse. */
    public enum Kind {
        LANGUAGES("Sprache", "policy_languages", "language_tab"),
        STEMS("Stämme", "policy_stems", "stem_group_tab"),
        NOUN_PHRASES("Nominalphrasen", "policy_noun_phrases", "noun_phrase_tab"),
        PART_OF_SPEECH("Wortarten", "policy_part_of_speech", "part_of_speech_tab");

        public final String label;
        final String proc;
        final String tab;

        Kind(String label, String proc, String tab) {
            this.label = label;
            this.proc = proc;
            this.tab = tab;
        }
    }

    private final CtxSession s;
    private final Connection c;

    public CtxAnalysisDao(CtxSession s) {
        this.s = s;
        this.c = s.getConnection();
    }

    // ================================================================== Auswahllisten

    /** Eigene Policies mit AUTO_LEXER, die keine Entity-Policies sind. */
    public List<String> autoLexerPolicies() throws SQLException {
        return Jdbc.query(c, "SELECT i.idx_name FROM ctx_user_indexes i "
                + "WHERE NOT EXISTS (SELECT 1 FROM user_indexes u WHERE u.index_name = i.idx_name) "
                + "AND i.idx_name NOT LIKE 'CTXS\\_TEST\\_%' ESCAPE '\\' "
                + "AND EXISTS (SELECT 1 FROM ctx_user_index_objects o WHERE o.ixo_index_name = i.idx_name "
                + "AND o.ixo_class = 'LEXER' AND o.ixo_object = 'AUTO_LEXER') "
                + "AND NOT EXISTS (SELECT 1 FROM ctx_user_index_objects o WHERE o.ixo_index_name = i.idx_name "
                + "AND o.ixo_class = 'STORAGE' AND o.ixo_object = 'ENTITY_STORAGE') ORDER BY i.idx_name", rs -> rs.getString(1));
    }

    public List<String> extractPolicies() throws SQLException {
        return Jdbc.query(c, "SELECT epl_name FROM ctx_user_extract_policies ORDER BY epl_name", rs -> rs.getString(1));
    }

    // ================================================================== POLICY_*

    /**
     * Führt eine Analyse aus. Ergebniszeilen je Art:
     * LANGUAGES {Sprache, Score}; STEMS {Wort, Stämme ("A | B"), Offset, Länge};
     * NOUN_PHRASES {Term, POS-Tag, Offset, Länge, Phrasenanfang, im Lexikon};
     * PART_OF_SPEECH {Wort, Tags ("N, V"), Offset, Länge, im Lexikon}. Offsets sind 1-basiert.
     *
     * @param policy   eigene AUTO_LEXER-Policy oder null für die temporäre
     * @param language z. B. GERMAN, null = automatisch (bei LANGUAGES ohne Bedeutung)
     */
    public List<Object[]> analyse(Kind kind, String policy, String text, String language, boolean disambiguate) throws SQLException {
        boolean temp = policy == null;
        String pol = temp ? TEMP_POLICY : policy;
        if (temp) ensureTempPolicy();
        SqlLog.query("ctx_doc." + kind.proc + "(" + Jdbc.lit(pol) + ", <" + String.format("%,d", text.length()) + " Zeichen>"
                + (kind == Kind.LANGUAGES ? "" : ", language => " + Jdbc.lit(language)) + ")" + (temp ? " – temporäre AUTO_LEXER-Policy der Sitzung" : ""));
        StringBuilder b = new StringBuilder("DECLARE d CLOB := ?; t ctx_doc.").append(kind.tab)
                .append("; i PLS_INTEGER; j PLS_INTEGER; s2 VARCHAR2(4000); ").append(BUFFER_DECL)
                .append(" BEGIN ");
        b.append("ctx_doc.").append(kind.proc).append("(policy_name => ").append(Jdbc.lit(pol)).append(", document => d, restab => t");
        if (kind != Kind.LANGUAGES) b.append(", language => ?");
        if (kind == Kind.PART_OF_SPEECH) b.append(", disambiguate_tags => ").append(disambiguate ? "TRUE" : "FALSE");
        b.append("); i := t.FIRST; WHILE i IS NOT NULL LOOP ");
        switch (kind) {
            case LANGUAGES:
                b.append("put(t(i).language || CHR(9) || t(i).score || CHR(10)); ");
                break;
            case STEMS:
                b.append("s2 := NULL; j := t(i).stems.FIRST; WHILE j IS NOT NULL LOOP "
                        + "s2 := s2 || CASE WHEN s2 IS NOT NULL THEN ' | ' END || t(i).stems(j).stem; j := t(i).stems.NEXT(j); END LOOP; "
                        + "put(t(i).word || CHR(9) || s2 || CHR(9) || t(i).offset || CHR(9) || t(i).length || CHR(10)); ");
                break;
            case NOUN_PHRASES:
                b.append("put(t(i).term || CHR(9) || t(i).pos_tag || CHR(9) || t(i).offset || CHR(9) || t(i).length || CHR(9) "
                        + "|| CASE WHEN t(i).is_phrase_start THEN 'Y' ELSE 'N' END || CHR(9) "
                        + "|| CASE WHEN t(i).is_in_lexicon THEN 'Y' ELSE 'N' END || CHR(10)); ");
                break;
            default:
                b.append("s2 := NULL; j := t(i).pos_tags.FIRST; WHILE j IS NOT NULL LOOP "
                        + "s2 := s2 || CASE WHEN s2 IS NOT NULL THEN ', ' END || t(i).pos_tags(j); j := t(i).pos_tags.NEXT(j); END LOOP; "
                        + "put(t(i).word || CHR(9) || s2 || CHR(9) || t(i).offset || CHR(9) || t(i).length || CHR(9) "
                        + "|| CASE WHEN t(i).is_in_lexicon THEN 'Y' ELSE 'N' END || CHR(10)); ");
                break;
        }
        b.append("i := t.NEXT(i); END LOOP; r := r || b; ? := r; END;");

        Clob doc = c.createClob();
        try (CallableStatement cs = c.prepareCall(b.toString())) {
            doc.setString(1, text);
            int p = 1;
            cs.setClob(p++, doc);
            if (kind != Kind.LANGUAGES) cs.setString(p++, language);
            cs.registerOutParameter(p, Types.CLOB);
            cs.execute();
            return parse(kind, Jdbc.clobToString(cs.getClob(p)));
        } finally {
            doc.free();
        }
    }

    /**
     * Legt {@value #TEMP_POLICY} an, falls sie fehlt, und behält sie für die Sitzung (beim Trennen wird sie entfernt).
     * Prüft je Aufruf, ob es sie noch gibt – eine zweite Studio-Instanz könnte sie beim Trennen entfernt haben.
     */
    private void ensureTempPolicy() throws SQLException {
        if (Jdbc.count(c, "SELECT COUNT(*) FROM ctx_user_indexes WHERE idx_name = ?", TEMP_POLICY) == 0) {
            SqlLog.query("Temporäre AUTO_LEXER-Policy " + TEMP_POLICY + " für die Sitzung anlegen – der erste Aufruf lädt das Lexikon");
            try (Statement st = c.createStatement()) {
                st.execute("DECLARE " + TEMP_DROP_PROC + " BEGIN " + TEMP_CREATE + "END;");
            }
        }
        if (s.firstTime(TEMP_POLICY)) {
            Connection conn = c;
            s.onClose(() -> dropTempPolicy(conn));
        }
    }

    /** Entfernt die temporäre Policy samt Lexer (beim Trennen; Fehler werden nur protokolliert). */
    private static void dropTempPolicy(Connection conn) {
        try (Statement st = conn.createStatement()) {
            st.execute("DECLARE " + TEMP_DROP_PROC + " BEGIN weg; END;");
            // weg() schluckt Fehler – deshalb nachzählen, bevor „entfernt“ gemeldet wird
            long left = Jdbc.count(conn, "SELECT COUNT(*) FROM ctx_user_indexes WHERE idx_name = ?", TEMP_POLICY)
                    + Jdbc.count(conn, "SELECT COUNT(*) FROM ctx_user_preferences WHERE pre_name = ?", TEMP_LEXER);
            if (left == 0) SqlLog.info("Temporäre Policy " + TEMP_POLICY + " und Lexer " + TEMP_LEXER + " entfernt.");
            else SqlLog.warn("Temporäre Policy " + TEMP_POLICY + "/" + TEMP_LEXER + " ist noch vorhanden (" + left + ")");
        } catch (SQLException e) {
            SqlLog.warn("Temporäre Policy " + TEMP_POLICY + " nicht entfernt: " + e.getMessage());
        }
    }

    private static List<Object[]> parse(Kind kind, String r) {
        List<Object[]> out = new ArrayList<>();
        if (r == null) return out;
        for (String line : r.split("\n")) {
            if (line.isEmpty()) continue;
            String[] f = line.split("\t", -1);
            switch (kind) {
                case LANGUAGES:
                    if (f.length >= 2) out.add(new Object[]{f[0], num(f[1])});
                    break;
                case STEMS:
                    if (f.length >= 4) out.add(new Object[]{f[0], f[1], lng(f[2]), lng(f[3])});
                    break;
                case NOUN_PHRASES:
                    if (f.length >= 6) out.add(new Object[]{f[0], f[1], lng(f[2]), lng(f[3]), "Y".equals(f[4]), "Y".equals(f[5])});
                    break;
                default:
                    if (f.length >= 5) out.add(new Object[]{f[0], f[1], lng(f[2]), lng(f[3]), "Y".equals(f[4])});
                    break;
            }
        }
        return out;
    }

    private static Double num(String s) {
        try {
            return Double.valueOf(s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long lng(String s) {
        try {
            return Long.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ================================================================== Entitäten (Sentiment: CtxSentimentDao)

    /** Obergrenze für einen EXTRACT-Aufruf in Sekunden (an der DB hing EXTRACT einmal mit beschädigtem Wörterbuch). */
    public static final int EXTRACT_TIMEOUT = 120;

    /** CTX_ENTITY.EXTRACT: Ergebnis-XML ({@code <entities><entity offset length source ruleid><text/><type/>}). */
    public String extract(String policy, String text, String language, String types) throws SQLException {
        boolean ty = types != null && !types.trim().isEmpty();
        SqlLog.query("ctx_entity.extract(" + Jdbc.lit(policy) + ", <" + String.format("%,d", text.length()) + " Zeichen>, "
                + Jdbc.lit(language) + (ty ? ", entity_type_list => " + Jdbc.lit(types.trim()) : "") + ")");
        String block = "DECLARE r CLOB; BEGIN ctx_entity.extract(policy_name => ?, document => ?, language => ?, result => r"
                + (ty ? ", entity_type_list => ?" : "") + "); ? := r; END;";
        Clob doc = c.createClob();
        try (CallableStatement cs = c.prepareCall(block)) {
            doc.setString(1, text);
            int p = 1;
            cs.setString(p++, policy);
            cs.setClob(p++, doc);
            cs.setString(p++, language);
            if (ty) cs.setString(p++, types.trim());
            cs.registerOutParameter(p, Types.CLOB);
            cs.setQueryTimeout(EXTRACT_TIMEOUT);
            cs.execute();
            return Jdbc.clobToString(cs.getClob(p));
        } catch (SQLException e) {
            if (e instanceof SQLTimeoutException || (e.getMessage() != null && e.getMessage().contains("ORA-01013"))) {
                throw new SQLException("EXTRACT hat nach " + EXTRACT_TIMEOUT + " s nicht geantwortet und wurde abgebrochen (ORA-01013). "
                        + "Das kam bei Versuchen mit einem beschädigten Wörterbuch vor – Wörterbuch neu laden oder löschen.", e);
            }
            throw e;
        } finally {
            doc.free();
        }
    }

    // ================================================================== Live-SQL

    /** Lesbares Skript für eine Analyse; {@code textSource} ist PL/SQL, das den Text in {@code d} legt. */
    public static String analyseScript(Kind kind, String policy, String textSource, String language, boolean disambiguate) {
        boolean temp = policy == null;
        String pol = temp ? TEMP_POLICY : policy;
        StringBuilder s = new StringBuilder("-- ").append(kind.label).append(" (CTX_DOC.").append(kind.proc.toUpperCase())
                .append(") – braucht eine Policy mit AUTO_LEXER\n");
        s.append("DECLARE\n  d CLOB;\n  t ctx_doc.").append(kind.tab).append(";\n");
        if (kind == Kind.STEMS || kind == Kind.PART_OF_SPEECH) s.append("  x VARCHAR2(4000);\n");
        if (temp) s.append("  n NUMBER;\n");
        s.append("BEGIN\n").append(textSource);
        if (temp) {
            s.append("  -- temporäre Policy: das Studio behält sie für die Sitzung und entfernt sie beim Trennen –\n")
             .append("  -- der erste Aufruf auf einer neuen AUTO_LEXER-Policy lädt das Lexikon, jeder weitere ist schnell\n")
             .append("  SELECT COUNT(*) INTO n FROM ctx_user_indexes WHERE idx_name = '").append(TEMP_POLICY).append("';\n")
             .append("  IF n = 0 THEN\n")
             .append("    ctx_ddl.create_preference('").append(TEMP_LEXER).append("', 'AUTO_LEXER');\n")
             .append("    ctx_ddl.create_policy('").append(TEMP_POLICY).append("', lexer => '").append(TEMP_LEXER).append("');\n")
             .append("  END IF;\n");
        }
        s.append("  ctx_doc.").append(kind.proc).append("(\n    policy_name => ").append(Jdbc.lit(pol)).append(",\n    document    => d,\n    restab      => t");
        if (kind != Kind.LANGUAGES) s.append(",\n    language    => ").append(Jdbc.lit(language));
        if (kind == Kind.PART_OF_SPEECH) s.append(",\n    disambiguate_tags => ").append(disambiguate ? "TRUE" : "FALSE");
        s.append(");\n  FOR i IN 1 .. t.COUNT LOOP\n");
        switch (kind) {
            case LANGUAGES:
                s.append("    dbms_output.put_line(t(i).language || ' ' || t(i).score);\n");
                break;
            case STEMS:
                s.append("    x := NULL;\n    FOR j IN 1 .. t(i).stems.COUNT LOOP x := x || ' ' || t(i).stems(j).stem; END LOOP;\n"
                        + "    dbms_output.put_line(t(i).word || ' >' || x || ' @' || t(i).offset);\n");
                break;
            case NOUN_PHRASES:
                s.append("    dbms_output.put_line(CASE WHEN t(i).is_phrase_start THEN '* ' ELSE '  ' END || t(i).term || '/' || t(i).pos_tag);\n");
                break;
            default:
                s.append("    x := NULL;\n    FOR j IN 1 .. t(i).pos_tags.COUNT LOOP x := x || ' ' || t(i).pos_tags(j); END LOOP;\n"
                        + "    dbms_output.put_line(t(i).word || ' /' || x || ' @' || t(i).offset);\n");
                break;
        }
        s.append("  END LOOP;\n");
        if (temp) {
            s.append("  -- aufräumen: ctx_ddl.drop_policy('").append(TEMP_POLICY).append("'); ctx_ddl.drop_preference('")
             .append(TEMP_LEXER).append("');\n");
        }
        return s.append("END;\n/").toString();
    }

    public static String extractScript(String policy, String textSource, String language, String types) {
        boolean ty = types != null && !types.trim().isEmpty();
        return "-- Entitäten (CTX_ENTITY.EXTRACT) – Ergebnis als XML, Offsets 0-basiert\n"
                + "DECLARE\n  d CLOB;\n  r CLOB;\nBEGIN\n" + textSource
                + "  ctx_entity.extract(\n    policy_name => " + Jdbc.lit(policy) + ",\n    document    => d,\n    language    => "
                + Jdbc.lit(language) + ",\n    result      => r" + (ty ? ",\n    entity_type_list => " + Jdbc.lit(types.trim()) : "")
                + ");\n  dbms_output.put_line(dbms_lob.substr(r, 4000, 1));\nEND;\n/";
    }

    /** PL/SQL, das den Klartext eines Dokuments in {@code d} legt. */
    public static String documentSource(String index, String rowid) {
        return "  -- Klartext des Dokuments, wie im Reiter Text\n  ctx_doc.set_key_type('ROWID');\n  ctx_doc.filter(index_name => "
                + Jdbc.lit(index) + ", textkey => " + Jdbc.lit(rowid) + ", restab => d, plaintext => TRUE);\n";
    }

    /** PL/SQL, das einen eigenen Text in {@code d} legt (lange Texte gekürzt dargestellt). */
    public static String literalSource(String text) {
        String t = text.length() > 300 ? text.substring(0, 300) : text;
        return "  d := " + Jdbc.lit(t.replace("\r", "").replace("\n", " ")) + ";" + (text.length() > 300 ? "  -- gekürzt" : "") + "\n";
    }

    // ================================================================== Bausteine

    private static final String BUFFER_DECL = "r CLOB; b VARCHAR2(32767); "
            + "PROCEDURE put(s VARCHAR2) IS BEGIN IF NVL(LENGTH(b), 0) + LENGTH(s) > 32000 THEN r := r || b; b := NULL; END IF; "
            + "b := b || s; END;";

    private static final String TEMP_DROP_PROC = "PROCEDURE weg IS BEGIN "
            + "BEGIN ctx_ddl.drop_policy('" + TEMP_POLICY + "'); EXCEPTION WHEN OTHERS THEN NULL; END; "
            + "BEGIN ctx_ddl.drop_preference('" + TEMP_LEXER + "'); EXCEPTION WHEN OTHERS THEN NULL; END; END;";

    private static final String TEMP_CREATE = "weg; ctx_ddl.create_preference('" + TEMP_LEXER + "', 'AUTO_LEXER'); "
            + "ctx_ddl.create_policy('" + TEMP_POLICY + "', lexer => '" + TEMP_LEXER + "'); ";
}
