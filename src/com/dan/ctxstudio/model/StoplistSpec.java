package com.dan.ctxstudio.model;

import java.util.*;

/**
 * CTX_DDL-Aufrufe für Stoplists: Neuanlage, Änderungen (ADD_/REMOVE_STOPWORD, _STOPCLASS, _STOPTHEME),
 * Löschen sowie ALTER INDEX … PARAMETERS ('add stopword …') zum Übertragen auf bestehende Indizes.
 */
public final class StoplistSpec {

    public static final String BASIC = "BASIC_STOPLIST";
    public static final String MULTI = "MULTI_STOPLIST";

    private StoplistSpec() { }

    public static boolean isMulti(String type) {
        return MULTI.equalsIgnoreCase(type);
    }

    public static String createScript(String name, String type, Collection<StopEntry> entries) {
        StringBuilder b = new StringBuilder("BEGIN\n");
        b.append("  ctx_ddl.create_stoplist(").append(lit(name)).append(", ").append(lit(type)).append(");\n");
        for (StopEntry e : sorted(entries)) b.append("  ").append(addCall(name, e, isMulti(type))).append('\n');
        return b.append("END;").toString();
    }

    /** Erst entfernen, dann hinzufügen; null, wenn nichts zu tun ist. */
    public static String updateScript(String name, String type, Collection<StopEntry> before, Collection<StopEntry> after) {
        boolean multi = isMulti(type);
        Set<StopEntry> b = new HashSet<>(before);
        Set<StopEntry> a = new HashSet<>(after);
        List<String> lines = new ArrayList<>();
        for (StopEntry e : sorted(before)) if (!a.contains(e)) lines.add("  " + removeCall(name, e, multi));
        for (StopEntry e : sorted(after)) if (!b.contains(e)) lines.add("  " + addCall(name, e, multi));
        if (lines.isEmpty()) return null;
        return "BEGIN\n" + String.join("\n", lines) + "\nEND;";
    }

    public static int changeCount(Collection<StopEntry> before, Collection<StopEntry> after) {
        Set<StopEntry> b = new HashSet<>(before);
        Set<StopEntry> a = new HashSet<>(after);
        int n = 0;
        for (StopEntry e : b) if (!a.contains(e)) n++;
        for (StopEntry e : a) if (!b.contains(e)) n++;
        return n;
    }

    public static String dropScript(String name) {
        return "BEGIN\n  ctx_ddl.drop_stoplist(" + lit(name) + ");\nEND;";
    }

    /**
     * Anweisungen, die Stoppwörter dynamisch zu einem bestehenden Index hinzufügen (ohne Rebuild).
     * Nur Stoppwörter – Klassen und Themen lassen sich so nicht übertragen. Bei MULTI_STOPLIST mit Sprache.
     */
    public static List<String> addToIndexStatements(String index, Collection<StopEntry> entries, boolean multi) {
        List<String> l = new ArrayList<>();
        for (StopEntry e : sorted(entries)) {
            if (e.type != StopEntry.Type.WORD) continue;
            String p = "add stopword " + e.text + (multi ? " language " + (e.language == null ? "ALL" : e.language) : "");
            l.add("ALTER INDEX " + IndexSpec.ident(index) + " PARAMETERS (" + lit(p) + ")");
        }
        return l;
    }

    static String addCall(String name, StopEntry e, boolean multi) {
        switch (e.type) {
            case CLASS:
                return "ctx_ddl.add_stopclass(" + lit(name) + ", " + lit(e.text) + (e.pattern != null ? ", " + lit(e.pattern) : "") + ");";
            case THEME:
                return "ctx_ddl.add_stoptheme(" + lit(name) + ", " + lit(e.text) + ");";
            default:
                return "ctx_ddl.add_stopword(" + lit(name) + ", " + lit(e.text) + (multi ? ", " + lit(e.language == null ? "ALL" : e.language) : "") + ");";
        }
    }

    static String removeCall(String name, StopEntry e, boolean multi) {
        switch (e.type) {
            case CLASS:
                return "ctx_ddl.remove_stopclass(" + lit(name) + ", " + lit(e.text) + ");";
            case THEME:
                return "ctx_ddl.remove_stoptheme(" + lit(name) + ", " + lit(e.text) + ");";
            default:
                return "ctx_ddl.remove_stopword(" + lit(name) + ", " + lit(e.text) + (multi ? ", " + lit(e.language == null ? "ALL" : e.language) : "") + ");";
        }
    }

    private static List<StopEntry> sorted(Collection<StopEntry> c) {
        List<StopEntry> l = new ArrayList<>(c);
        l.sort(Comparator.comparing((StopEntry e) -> e.type.ordinal())
                .thenComparing(e -> e.language == null ? "" : e.language)
                .thenComparing(e -> e.text.toUpperCase(Locale.ROOT)));
        return l;
    }

    static String lit(String s) {
        return s == null ? "NULL" : "'" + s.replace("'", "''") + "'";
    }
}
