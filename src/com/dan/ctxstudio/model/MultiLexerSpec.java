package com.dan.ctxstudio.model;

import java.util.*;

/**
 * CTX_DDL-Aufrufe für MULTI_LEXER: Neuanlage (DEFAULT zuerst), Änderungen und Übertragung auf bestehende Indizes.
 * <ul>
 *   <li>DEFAULT lässt sich nicht entfernen – ein anderer Sub-Lexer für DEFAULT geht über UPDATE_SUB_LEXER.</li>
 *   <li>Ändert sich nur der Sub-Lexer einer Sprache, ebenfalls UPDATE_SUB_LEXER; sonst REMOVE_ + ADD_SUB_LEXER.</li>
 *   <li>Bestehende Indizes: ALTER INDEX … PARAMETERS ('ADD SUB_LEXER … LANGUAGE …') ohne Rebuild.</li>
 * </ul>
 */
public final class MultiLexerSpec {

    public static final String OBJECT = "MULTI_LEXER";

    private MultiLexerSpec() { }

    public static String createScript(String name, Collection<SubLexerEntry> entries) {
        StringBuilder b = new StringBuilder("BEGIN\n");
        b.append("  ctx_ddl.create_preference(").append(lit(name)).append(", ").append(lit(OBJECT)).append(");\n");
        b.append(addCalls(name, entries));
        return b.append("END;").toString();
    }

    /** Nur die ADD_SUB_LEXER-Aufrufe (DEFAULT zuerst) – auch für den Werkbank-Entwurf. */
    public static String addCalls(String name, Collection<SubLexerEntry> entries) {
        StringBuilder b = new StringBuilder();
        for (SubLexerEntry e : sorted(entries)) b.append("  ").append(addCall(name, e)).append('\n');
        return b.toString();
    }

    /** Null, wenn nichts zu tun ist. */
    public static String updateScript(String name, Collection<SubLexerEntry> before, Collection<SubLexerEntry> after) {
        Map<String, SubLexerEntry> b = byLanguage(before);
        Map<String, SubLexerEntry> a = byLanguage(after);
        List<String> removes = new ArrayList<>(), updates = new ArrayList<>(), adds = new ArrayList<>();
        for (SubLexerEntry old : sorted(before)) {
            SubLexerEntry now = a.get(old.language);
            if (now == null) {
                removes.add("ctx_ddl.remove_sub_lexer(" + lit(name) + ", " + lit(old.language) + ");");
            } else if (!now.signature().equals(old.signature())) {
                boolean onlySub = Objects.equals(norm(now.altValue), norm(old.altValue)) && now.languageDependent == old.languageDependent;
                if (old.isDefault() || onlySub) {
                    updates.add("ctx_ddl.update_sub_lexer(" + lit(name) + ", " + lit(old.language) + ", " + lit(now.subLexer) + ");");
                } else {
                    removes.add("ctx_ddl.remove_sub_lexer(" + lit(name) + ", " + lit(old.language) + ");");
                    adds.add(addCall(name, now));
                }
            }
        }
        for (SubLexerEntry now : sorted(after)) if (!b.containsKey(now.language)) adds.add(addCall(name, now));
        List<String> all = new ArrayList<>();
        all.addAll(removes);
        all.addAll(updates);
        all.addAll(adds);
        if (all.isEmpty()) return null;
        StringBuilder s = new StringBuilder("BEGIN\n");
        for (String x : all) s.append("  ").append(x).append('\n');
        return s.append("END;").toString();
    }

    public static int changeCount(Collection<SubLexerEntry> before, Collection<SubLexerEntry> after) {
        Map<String, SubLexerEntry> b = byLanguage(before);
        Map<String, SubLexerEntry> a = byLanguage(after);
        int n = 0;
        for (SubLexerEntry e : b.values()) {
            SubLexerEntry x = a.get(e.language);
            if (x == null || !x.signature().equals(e.signature())) n++;
        }
        for (String k : a.keySet()) if (!b.containsKey(k)) n++;
        return n;
    }

    public static String dropScript(String name) {
        return "BEGIN\n  ctx_ddl.drop_preference(" + lit(name) + ");\nEND;";
    }

    static String addCall(String name, SubLexerEntry e) {
        StringBuilder b = new StringBuilder("ctx_ddl.add_sub_lexer(").append(lit(name)).append(", ").append(lit(e.language))
                .append(", ").append(lit(e.subLexer));
        if (e.altValue != null || !e.languageDependent) b.append(", ").append(lit(e.altValue));
        if (!e.languageDependent) b.append(", FALSE");
        return b.append(");").toString();
    }

    /** Eine Zeile für ALTER INDEX … PARAMETERS; null für DEFAULT (den hat jeder MULTI_LEXER-Index schon). */
    public static String indexParameter(SubLexerEntry e) {
        if (e.isDefault()) return null;
        return "ADD SUB_LEXER " + e.subLexer + " LANGUAGE " + e.language
                + (e.altValue != null ? " ALT_VALUE " + e.altValue : "")
                + (e.languageDependent ? "" : " LANGUAGE_DEPENDENT FALSE");
    }

    /**
     * Anweisungen, die Sub-Lexer ohne Rebuild zu einem MULTI_LEXER-Index hinzufügen.
     *
     * @param inIndex Sprachen, die der Index schon hat (CTX_USER_INDEX_SUB_LEXERS)
     * @return Anweisungen; Zeilen mit „--“ sind Hinweise und werden nicht ausgeführt
     */
    public static List<String> addToIndexStatements(String index, Collection<SubLexerEntry> entries, Set<String> inIndex) {
        List<String> l = new ArrayList<>();
        int present = 0, def = 0;
        for (SubLexerEntry e : sorted(entries)) {
            String p = indexParameter(e);
            if (p == null) { def++; continue; }
            if (inIndex != null && inIndex.contains(e.language)) { present++; continue; }
            l.add("ALTER INDEX " + IndexSpec.ident(index) + " PARAMETERS (" + lit(p) + ")");
        }
        if (present > 0) l.add(0, "-- übersprungen: " + present + " Sprache(n) schon im Index – ändern geht nur per Rebuild");
        if (def > 0) l.add(0, "-- DEFAULT übersprungen – den hat jeder MULTI_LEXER-Index schon");
        return l;
    }

    private static String norm(String s) {
        return s == null ? null : s.toUpperCase(Locale.ROOT);
    }

    private static Map<String, SubLexerEntry> byLanguage(Collection<SubLexerEntry> c) {
        Map<String, SubLexerEntry> m = new LinkedHashMap<>();
        for (SubLexerEntry e : c) m.put(e.language, e);
        return m;
    }

    /** DEFAULT zuerst, dann alphabetisch. */
    public static List<SubLexerEntry> sorted(Collection<SubLexerEntry> c) {
        List<SubLexerEntry> l = new ArrayList<>(c);
        l.sort(Comparator.comparing((SubLexerEntry e) -> e.isDefault() ? 0 : 1).thenComparing(e -> e.language));
        return l;
    }

    static String lit(String s) {
        return s == null ? "NULL" : "'" + s.replace("'", "''") + "'";
    }
}
