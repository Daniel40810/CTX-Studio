package com.dan.ctxstudio.model;

import java.util.LinkedHashMap;
import java.util.Map;

/** Extraktions-Policy (CTX_USER_EXTRACT_POLICIES / _POLICY_VALUES) mit Kennzahlen. */
public final class EntityPolicy {

    /** Lexer-Werte einer mit Standard angelegten Policy (an der DB abgelesen). */
    public static final Map<String, String> DEFAULT_LEXER = new LinkedHashMap<>();

    static {
        DEFAULT_LEXER.put("ALTERNATE_SPELLING", "NONE");
        DEFAULT_LEXER.put("BASE_LETTER", "NO");
        DEFAULT_LEXER.put("LANGUAGE", "english");
        DEFAULT_LEXER.put("MIXED_CASE", "YES");
        DEFAULT_LEXER.put("PRINTJOINS", "-*");
        DEFAULT_LEXER.put("TIMEOUT", "0");
    }

    public String name;
    public String lexerObject = "AUTO_LEXER";
    public final Map<String, String> lexer = new LinkedHashMap<>();
    public boolean includeRules;
    public boolean includeDictionary;
    public int rules;
    public int stops;
    /** Regeln und Stopp-Entitäten, die noch nicht kompiliert sind (neu oder zu löschen). */
    public int pending;

    public boolean defaultLexer() {
        if (!"AUTO_LEXER".equals(lexerObject)) return false;
        for (Map.Entry<String, String> e : lexer.entrySet()) {
            String d = DEFAULT_LEXER.get(e.getKey());
            if (d == null || !d.equalsIgnoreCase(e.getValue())) return false;
        }
        return true;
    }

    public String summary() {
        StringBuilder b = new StringBuilder();
        b.append(rules).append(rules == 1 ? " Regel" : " Regeln").append(" · ").append(stops).append(" Stopp");
        if (includeRules || includeDictionary) {
            b.append(" · Oracle: ").append(includeRules ? "Regeln" : "").append(includeRules && includeDictionary ? " + " : "")
                    .append(includeDictionary ? "Wörterbuch" : "");
        }
        return b.toString();
    }

    @Override
    public String toString() { return name; }
}
