package com.dan.ctxstudio.model;

import java.util.ArrayList;
import java.util.List;

/** Spezifikation eines neuen Oracle-Text-Index, erzeugt das CREATE-INDEX-DDL. */
public class IndexSpec {

    public String name = "";
    public String table = "";
    public String column = "";
    public CtxIndexType type = CtxIndexType.CONTEXT;
    public String datastore;
    public String filter;
    public String lexer;
    public String wordlist;
    public String stoplist;
    public String sectionGroup;
    public String storage;
    /** Spalte mit der Sprache je Dokument – Pflicht bei MULTI_LEXER (nur CONTEXT). */
    public String languageColumn;
    /** Spalte mit TEXT/BINARY/IGNORE je Dokument (nur CONTEXT). */
    public String formatColumn;
    /** Spalte mit dem Zeichensatz je Dokument (nur CONTEXT). */
    public String charsetColumn;
    public SyncMode syncMode = SyncMode.MANUAL;
    public String syncInterval = "SYSDATE+1/24";
    public String memory = "";
    public int parallel;
    public boolean transactional;
    public boolean nopopulate;
    public boolean online;
    public String extra = "";

    public String toDdl() {
        StringBuilder sb = new StringBuilder();
        sb.append("CREATE INDEX ").append(ident(name)).append("\n");
        sb.append("    ON ").append(ident(table)).append(" (").append(ident(column)).append(")\n");
        sb.append("    INDEXTYPE IS ").append(type.indextype);
        List<String> params = new ArrayList<>();
        add(params, "DATASTORE", datastore);
        if (type == CtxIndexType.CONTEXT) add(params, "FILTER", filter);
        add(params, "LEXER", lexer);
        add(params, "WORDLIST", wordlist);
        add(params, "STOPLIST", stoplist);
        if (type != CtxIndexType.CTXCAT) add(params, "SECTION GROUP", sectionGroup);
        add(params, "STORAGE", storage);
        if (type == CtxIndexType.CONTEXT) {
            add(params, "LANGUAGE COLUMN", languageColumn);
            add(params, "FORMAT COLUMN", formatColumn);
            add(params, "CHARSET COLUMN", charsetColumn);
        }
        if (notEmpty(memory)) params.add("MEMORY " + memory.trim());
        if (type == CtxIndexType.CONTEXT) {
            if (syncMode == SyncMode.ON_COMMIT) params.add("SYNC (ON COMMIT)");
            else if (syncMode == SyncMode.EVERY && notEmpty(syncInterval)) params.add("SYNC (EVERY \"" + syncInterval.trim() + "\")");
            if (transactional) params.add("TRANSACTIONAL");
            if (nopopulate) params.add("NOPOPULATE");
        }
        if (notEmpty(extra)) params.add(extra.trim());
        if (!params.isEmpty()) {
            sb.append("\n    PARAMETERS ('");
            for (int i = 0; i < params.size(); i++) {
                if (i > 0) sb.append("\n                ");
                sb.append(params.get(i).replace("'", "''"));
            }
            sb.append("')");
        }
        if (online && type == CtxIndexType.CONTEXT) sb.append("\n    ONLINE");
        if (parallel > 1) sb.append("\n    PARALLEL ").append(parallel);
        return sb.toString();
    }

    private static void add(List<String> params, String key, String value) {
        if (notEmpty(value)) params.add(key + " " + value.trim());
    }

    private static boolean notEmpty(String s) {
        return s != null && !s.trim().isEmpty() && !s.trim().startsWith("(");
    }

    /** Bezeichner: einfache Namen in Großschrift, sonst gequotet. */
    public static String ident(String s) {
        if (s == null) return "";
        String t = s.trim();
        if (t.matches("[A-Za-z][A-Za-z0-9_$#]*(\\.[A-Za-z][A-Za-z0-9_$#]*)?")) return t.toUpperCase();
        if (t.startsWith("\"")) return t;
        return "\"" + t.replace("\"", "") + "\"";
    }
}
