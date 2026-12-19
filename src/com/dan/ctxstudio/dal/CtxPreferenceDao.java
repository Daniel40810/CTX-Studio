package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.CtxObjectAttribute;
import com.dan.ctxstudio.model.CtxPreference;
import com.dan.ctxstudio.model.PreferenceSpec;
import com.dan.ctxstudio.model.StopEntry;
import com.dan.ctxstudio.model.StoplistSpec;
import com.dan.ctxstudio.model.SubLexerEntry;
import java.sql.*;
import java.util.*;

/**
 * Preferences-Baukasten: Katalog (eigene + CTXSYS), Attribut-Metadaten aus CTX_OBJECT_ATTRIBUTES/_LOV,
 * gespeicherte Werte, CTX_DDL-Skripte ausführen und die Test-Werkbank (CTX_DOC.POLICY_TOKENS).
 */
public class CtxPreferenceDao {

    /** Preference-Klassen, die mit CTX_DDL.CREATE_PREFERENCE angelegt werden (Stoplists/Section Groups: Stufe B). */
    public static final List<String> CLASSES = Collections.unmodifiableList(Arrays.asList(
            "DATASTORE", "FILTER", "LEXER", "WORDLIST", "STORAGE", "CLASSIFIER", "CLUSTERING"));

    /** Name der temporären Policy der Test-Werkbank. */
    public static final String TEST_POLICY = "CTXS_TEST_POLICY";
    /** Name der temporären Lexer-Preference, wenn ein ungespeicherter Entwurf getestet wird. */
    public static final String TEST_LEXER = "CTXS_TEST_LEXER";
    /** Name der temporären Stoplist, wenn ein ungespeicherter Stoplist-Entwurf getestet wird. */
    public static final String TEST_STOPLIST = "CTXS_TEST_STOPLIST";

    private final Connection c;

    public CtxPreferenceDao(CtxSession s) {
        this.c = s.getConnection();
    }

    private static String classList() {
        StringBuilder b = new StringBuilder();
        for (String k : CLASSES) b.append(b.length() == 0 ? "" : ", ").append('\'').append(k).append('\'');
        return b.toString();
    }

    /** Eigene Preferences und CTXSYS-Vorgaben der unterstützten Klassen. */
    public List<CtxPreference> catalog() throws SQLException {
        return Jdbc.query(c, "SELECT pre_owner, pre_name, pre_class, pre_object FROM ctx_preferences "
                + "WHERE pre_owner IN (USER, 'CTXSYS') AND pre_class IN (" + classList() + ") "
                + "ORDER BY pre_class, DECODE(pre_owner, 'CTXSYS', 1, 0), pre_name", rs -> {
                    CtxPreference p = new CtxPreference();
                    p.owner = rs.getString(1);
                    p.name = rs.getString(2);
                    p.prefClass = rs.getString(3);
                    p.object = rs.getString(4);
                    return p;
                });
    }

    /** Objekte je Klasse: {Klasse, Objekt, Beschreibung}. */
    public List<String[]> objects() throws SQLException {
        return Jdbc.query(c, "SELECT obj_class, obj_name, obj_description FROM ctx_objects WHERE obj_class IN (" + classList() + ", 'STOPLIST', 'SECTION_GROUP') "
                + "ORDER BY obj_class, obj_name", rs -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3)});
    }

    /** Attribut-Metadaten aller Objekte, Schlüssel "KLASSE.OBJEKT", Pflichtattribute zuerst, sonst alphabetisch. */
    public Map<String, List<CtxObjectAttribute>> attributes() throws SQLException {
        Map<String, CtxObjectAttribute> byKey = new LinkedHashMap<>();
        Map<String, List<CtxObjectAttribute>> m = new HashMap<>();
        for (CtxObjectAttribute a : Jdbc.query(c, "SELECT oat_class, oat_object, oat_attribute, oat_datatype, oat_required, oat_default, "
                + "oat_min, oat_max, oat_max_length, oat_description FROM ctx_object_attributes WHERE oat_class IN (" + classList() + ") "
                + "ORDER BY oat_class, oat_object, DECODE(oat_required, 'Y', 0, 1), oat_attribute", rs -> {
                    CtxObjectAttribute a2 = new CtxObjectAttribute();
                    a2.prefClass = rs.getString(1);
                    a2.object = rs.getString(2);
                    a2.name = rs.getString(3);
                    a2.datatype = rs.getString(4);
                    a2.required = "Y".equals(rs.getString(5));
                    a2.defaultValue = rs.getString(6);
                    // OAT_MIN/OAT_MAX/OAT_MAX_LENGTH sind Textspalten, Dezimalwerte im NLS-Format (z. B. ",99")
                    a2.min = num(rs.getString(7));
                    a2.max = num(rs.getString(8));
                    Double ml = num(rs.getString(9));
                    a2.maxLength = ml == null ? null : ml.intValue();
                    a2.description = rs.getString(10);
                    return a2;
                })) {
            byKey.put(a.prefClass + "." + a.object + "." + a.name, a);
            m.computeIfAbsent(a.prefClass + "." + a.object, k -> new ArrayList<>()).add(a);
        }
        for (String[] l : Jdbc.query(c, "SELECT oal_class, oal_object, oal_attribute, oal_label FROM ctx_object_attribute_lov "
                + "WHERE oal_class IN (" + classList() + ") ORDER BY oal_class, oal_object, oal_attribute, oal_value",
                rs -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)})) {
            CtxObjectAttribute a = byKey.get(l[0] + "." + l[1] + "." + l[2]);
            if (a != null && l[3] != null && !a.lov.contains(l[3].toUpperCase(Locale.ROOT))) a.lov.add(l[3].toUpperCase(Locale.ROOT));
        }
        return m;
    }

    /** Zahl aus Text, tolerant für NLS-Dezimalkomma und fehlende führende Null; sonst null. */
    static Double num(String s) {
        if (s == null) return null;
        String t = s.trim().replace(',', '.');
        if (t.isEmpty()) return null;
        if (t.startsWith(".")) t = "0" + t;
        if (t.startsWith("-.")) t = "-0" + t.substring(1);
        try {
            return Double.valueOf(t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Gespeicherte Werte einer Preference (Rohform aus CTX_PREFERENCE_VALUES). */
    public Map<String, String> values(String owner, String name) throws SQLException {
        Map<String, String> m = new LinkedHashMap<>();
        for (String[] r : Jdbc.query(c, "SELECT prv_attribute, prv_value FROM ctx_preference_values WHERE prv_owner = ? AND prv_preference = ? "
                + "ORDER BY prv_attribute", rs -> new String[]{rs.getString(1), rs.getString(2)}, owner, name)) {
            m.put(r[0], r[1]);
        }
        return m;
    }

    /** Sub-Lexer eines MULTI_LEXER (CTX_SUB_LEXERS). */
    public List<SubLexerEntry> subLexers(String owner, String name) throws SQLException {
        return Jdbc.query(c, "SELECT slx_language, slx_alt_value, slx_sub_name, slx_lang_dependent FROM ctx_sub_lexers "
                + "WHERE slx_owner = ? AND slx_name = ? ORDER BY DECODE(slx_language, 'DEFAULT', 0, 1), slx_language",
                rs -> new SubLexerEntry(rs.getString(1), rs.getString(2), rs.getString(3), !"N".equals(rs.getString(4))),
                owner, name);
    }

    /** In welchen MULTI_LEXERn wird dieser Lexer als Sub-Lexer verwendet? {MULTI_LEXER, Sprache} */
    public List<String[]> usedAsSubLexer(String owner, String name) throws SQLException {
        return Jdbc.query(c, "SELECT slx_name, slx_language FROM ctx_sub_lexers WHERE slx_sub_owner = ? AND slx_sub_name = ? "
                + "ORDER BY slx_name, DECODE(slx_language, 'DEFAULT', 0, 1), slx_language",
                rs -> new String[]{rs.getString(1), rs.getString(2)}, owner, name);
    }

    /** Eigene Lexer, die als Sub-Lexer taugen (gleicher Besitzer, kein MULTI_LEXER). */
    public List<String> subLexerCandidates() throws SQLException {
        return Jdbc.query(c, "SELECT pre_name FROM ctx_user_preferences WHERE pre_class = 'LEXER' AND pre_object <> 'MULTI_LEXER' "
                + "ORDER BY pre_name", rs -> rs.getString(1));
    }

    /** Gültige NLS-Sprachnamen aus V$NLS_VALID_VALUES; ohne Leserecht eine feste Liste der gängigen Oracle-Text-Sprachen. */
    public List<String> languages() {
        try {
            List<String> l = Jdbc.query(c, "SELECT value FROM v$nls_valid_values WHERE parameter = 'LANGUAGE' AND isdeprecated = 'FALSE' "
                    + "ORDER BY value", rs -> rs.getString(1));
            if (!l.isEmpty()) return l;
        } catch (SQLException e) {
            SqlLog.info("V$NLS_VALID_VALUES nicht lesbar – feste Sprachliste: " + e.getMessage());
        }
        return new ArrayList<>(Arrays.asList("AMERICAN", "ARABIC", "BRAZILIAN PORTUGUESE", "CATALAN", "CZECH", "DANISH", "DUTCH",
                "ENGLISH", "FINNISH", "FRENCH", "GERMAN", "GREEK", "HEBREW", "HUNGARIAN", "ITALIAN", "JAPANESE", "KOREAN",
                "NORWEGIAN", "POLISH", "PORTUGUESE", "RUSSIAN", "SIMPLIFIED CHINESE", "SLOVAK", "SPANISH", "SWEDISH",
                "TRADITIONAL CHINESE", "TURKISH"));
    }

    /** Eigene CONTEXT-Indizes mit MULTI_LEXER: {Index, Sprachspalte}. */
    public List<String[]> multiLexerIndexes() throws SQLException {
        return Jdbc.query(c, "SELECT ci.idx_name, ci.idx_language_column FROM ctx_user_indexes ci "
                + "JOIN user_indexes ui ON ui.index_name = ci.idx_name "
                + "JOIN ctx_user_index_objects o ON o.ixo_index_name = ci.idx_name AND o.ixo_class = 'LEXER' AND o.ixo_object = 'MULTI_LEXER' "
                + "WHERE ci.idx_type = 'CONTEXT' AND ci.idx_name " + CtxSentimentDao.NOT_CLASSIFIER_INDEX + " ORDER BY ci.idx_name", rs -> new String[]{rs.getString(1), rs.getString(2)});
    }

    /** Sprachen, für die die Indizes schon einen Sub-Lexer haben (CTX_USER_INDEX_SUB_LEXERS), je Index. */
    public Map<String, Set<String>> indexSubLexerLanguages() throws SQLException {
        Map<String, Set<String>> m = new HashMap<>();
        for (String[] r : Jdbc.query(c, "SELECT isl_index_name, isl_language FROM ctx_user_index_sub_lexers",
                rs -> new String[]{rs.getString(1), rs.getString(2)})) {
            if (r[1] != null) m.computeIfAbsent(r[0], k -> new HashSet<>()).add(r[1].toUpperCase(Locale.ROOT));
        }
        return m;
    }

    /** Führt ALTER-INDEX-Anweisungen einzeln aus; liefert die Zahl der erfolgreichen. */
    public int alterIndex(List<String> statements) throws SQLException {
        int n = 0;
        for (String st : statements) {
            Jdbc.plsql(c, st);
            n++;
        }
        return n;
    }

    public boolean exists(String name) throws SQLException {
        return Jdbc.count(c, "SELECT COUNT(*) FROM ctx_user_preferences WHERE pre_name = ?", name.toUpperCase(Locale.ROOT)) > 0;
    }

    /** Führt ein CTX_DDL-Skript (BEGIN … END;) aus; landet im Protokoll und im Session-Script. */
    public void execute(String block) throws SQLException {
        Jdbc.plsql(c, block);
    }

    /**
     * Test-Werkbank: zerlegt einen Text mit CTX_DOC.POLICY_TOKENS. Legt dafür die Policy {@link #TEST_POLICY} an
     * und entfernt sie danach wieder – auch im Fehlerfall. Ist {@code draftObject} gesetzt, wird zusätzlich ein
     * ungespeicherter Lexer-Entwurf als {@link #TEST_LEXER} angelegt und verwendet.
     *
     * @param lexer         Lexer-Preference (z. B. CTXSYS.DEFAULT_LEXER) oder null für den Standard
     * @param draftObject   Lexer-Objekt des Entwurfs (z. B. BASIC_LEXER) oder null
     * @param draftValues   gesetzte Attribute des Entwurfs
     * @return Zeilen {Token, Offset, Länge}
     */
    public List<Object[]> tokens(String lexer, String draftObject, Map<String, String> draftValues, String stoplist,
                                 String language, String text) throws SQLException {
        return tokens(lexer, draftObject, draftValues, stoplist, null, null, language, text);
    }

    /**
     * Wie oben; zusätzlich kann ein ungespeicherter Stoplist-Entwurf ({@code stopDraftType} + Einträge)
     * als {@link #TEST_STOPLIST} angelegt und verwendet werden.
     */
    public List<Object[]> tokens(String lexer, String draftObject, Map<String, String> draftValues, String stoplist,
                                 String stopDraftType, Collection<StopEntry> stopDraft,
                                 String language, String text) throws SQLException {
        String lexScript = draftObject == null ? null : PreferenceSpec.createScript(TEST_LEXER, draftObject, draftValues);
        String stopScript = stopDraftType == null ? null
                : StoplistSpec.createScript(TEST_STOPLIST, stopDraftType, stopDraft == null ? Collections.<StopEntry>emptyList() : stopDraft);
        return tokensScripted(lexer, lexScript, draftObject, stoplist, stopScript, stopDraftType, language, text);
    }

    /**
     * Kern der Werkbank: Entwürfe kommen als fertige Anlage-Skripte (BEGIN … END;) für {@link #TEST_LEXER} bzw.
     * {@link #TEST_STOPLIST} – so funktioniert derselbe Weg für Attribut-Lexer und MULTI_LEXER.
     */
    public List<Object[]> tokensScripted(String lexer, String lexerDraftScript, String lexerDraftLabel,
                                         String stoplist, String stopDraftScript, String stopDraftLabel,
                                         String language, String text) throws SQLException {
        boolean draft = lexerDraftScript != null;
        boolean stopDraftOn = stopDraftScript != null;
        StringBuilder b = new StringBuilder();
        b.append("DECLARE\n")
         .append("  t ctx_doc.token_tab;\n")
         .append("  r CLOB;\n")
         .append("  s VARCHAR2(600);\n")
         .append("  d VARCHAR2(32767) := ?;\n")
         .append("  lx VARCHAR2(261) := ?;\n")
         .append("  sl VARCHAR2(261) := ?;\n")
         .append("  lg VARCHAR2(30) := ?;\n")
         .append("  PROCEDURE cleanup IS\n  BEGIN\n")
         .append("    BEGIN ctx_ddl.drop_policy('").append(TEST_POLICY).append("'); EXCEPTION WHEN OTHERS THEN NULL; END;\n");
        if (draft) b.append("    BEGIN ctx_ddl.drop_preference('").append(TEST_LEXER).append("'); EXCEPTION WHEN OTHERS THEN NULL; END;\n");
        if (stopDraftOn) b.append("    BEGIN ctx_ddl.drop_stoplist('").append(TEST_STOPLIST).append("'); EXCEPTION WHEN OTHERS THEN NULL; END;\n");
        b.append("  END;\n")
         .append("BEGIN\n")
         .append("  cleanup;\n");
        if (draft) {
            // nur die Aufrufe zwischen BEGIN und END; übernehmen
            b.append(lexerDraftScript, lexerDraftScript.indexOf('\n') + 1, lexerDraftScript.lastIndexOf("END;"));
            b.append("  lx := '").append(TEST_LEXER).append("';\n");
        }
        if (stopDraftOn) {
            b.append(stopDraftScript, stopDraftScript.indexOf('\n') + 1, stopDraftScript.lastIndexOf("END;"));
            b.append("  sl := '").append(TEST_STOPLIST).append("';\n");
        }
        b.append("  ctx_ddl.create_policy(policy_name => '").append(TEST_POLICY).append("', lexer => lx, stoplist => sl);\n")
         .append("  ctx_doc.policy_tokens('").append(TEST_POLICY).append("', d, t, language => lg);\n")
         .append("  dbms_lob.createtemporary(r, TRUE);\n")
         .append("  IF t.COUNT > 0 THEN\n")
         .append("    FOR i IN t.FIRST .. t.LAST LOOP\n")
         .append("      IF t.EXISTS(i) THEN\n")
         .append("        s := t(i).token || CHR(9) || t(i).offset || CHR(9) || t(i).length || CHR(10);\n")
         .append("        dbms_lob.writeappend(r, LENGTH(s), s);\n")
         .append("      END IF;\n")
         .append("    END LOOP;\n")
         .append("  END IF;\n")
         .append("  cleanup;\n")
         .append("  ? := r;\n")
         .append("EXCEPTION WHEN OTHERS THEN\n")
         .append("  cleanup;\n")
         .append("  RAISE;\n")
         .append("END;");
        SqlLog.query("ctx_doc.policy_tokens über temporäre Policy " + TEST_POLICY
                + " (Lexer " + (draft ? "Entwurf " + lexerDraftLabel : lexer == null ? "Standard" : lexer)
                + ", Stoplist " + (stopDraftOn ? "Entwurf " + stopDraftLabel : stoplist == null ? "Standard" : stoplist)
                + (language == null || language.trim().isEmpty() ? "" : ", Sprache " + language.trim())
                + ", " + text.length() + " Zeichen)");
        try (CallableStatement cs = c.prepareCall(b.toString())) {
            cs.setString(1, text);
            cs.setString(2, draft ? null : lexer);
            cs.setString(3, stopDraftOn ? null : stoplist);
            cs.setString(4, language == null || language.trim().isEmpty() ? null : language.trim());
            cs.registerOutParameter(5, Types.CLOB);
            cs.execute();
            String out = Jdbc.clobToString(cs.getClob(5));
            List<Object[]> rows = new ArrayList<>();
            if (out != null) {
                for (String line : out.split("\n")) {
                    if (line.isEmpty()) continue;
                    String[] p = line.split("\t");
                    if (p.length < 3) continue;
                    rows.add(new Object[]{p[0], Long.parseLong(p[1].trim()), Long.parseLong(p[2].trim())});
                }
            }
            return rows;
        }
    }
}
