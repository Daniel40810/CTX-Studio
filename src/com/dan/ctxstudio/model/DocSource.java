package com.dan.ctxstudio.model;

import java.util.*;

/**
 * Steckbrief eines Index als Dokumentquelle für das Dokumente-Modul (CTX_DOC):
 * Basistabelle, Textspalte, Primärschlüssel, Index-Objekte, Partitionen, interne $K-Tabellen und Zähler.
 */
public class DocSource {

    public CtxIndexInfo info;
    public String index;
    public String table;
    public String column;
    public String columnType;
    /** Spalten der Basistabelle: {Name, Datentyp}. */
    public final List<String[]> columns = new ArrayList<>();
    /** Primärschlüsselspalten in Reihenfolge (leer = keiner, dann ROWID). */
    public List<String> pk = new ArrayList<>();
    /** Optionale Anzeigespalte (Titel, Name, Betreff …). */
    public String labelColumn;
    /** Klasse → Objekt (DATASTORE → DIRECT_DATASTORE …). */
    public final Map<String, String> objects = new LinkedHashMap<>();
    /** {Klasse, Attribut, Wert} für Datastore, Filter, Section Group, Lexer. */
    public List<String[]> values = new ArrayList<>();
    /** Interne Tabellen DOCID ↔ ROWID (je Partition eine). */
    public final List<String> keyTables = new ArrayList<>();
    /** Änderungs-Warteschlangen DR$…$C (ab COMPATIBLE 20 statt CTX_USER_PENDING). */
    public List<String> changeTables = new ArrayList<>();
    public int partitions;
    public long rows;
    public long indexed;
    public long pending;
    public long errors;

    public String datastore() {
        String d = objects.get("DATASTORE");
        return d == null ? "DIRECT_DATASTORE" : d;
    }

    public String filter() {
        String f = objects.get("FILTER");
        return f == null ? "NULL_FILTER" : f;
    }

    /** Text steht nicht (nur) in der Spalte, sondern wird vom Datastore zusammengesetzt bzw. geholt. */
    public boolean textElsewhere() {
        String d = datastore();
        return d.startsWith("DETAIL") || d.startsWith("USER") || d.startsWith("NESTED") || d.startsWith("FILE")
                || d.startsWith("DIRECTORY") || d.startsWith("URL") || d.startsWith("NETWORK") || d.startsWith("MULTI");
    }

    /** Kurzer Hinweis, woher der indizierte Text kommt. */
    public String datastoreHint() {
        String d = datastore();
        String v;
        if (d.startsWith("DETAIL")) {
            v = value("DATASTORE", "DETAIL_TABLE");
            return "Text aus der Detail-Tabelle " + (v == null ? "?" : v) + " (Spalte " + nvl(value("DATASTORE", "DETAIL_TEXT")) + ")";
        }
        if (d.startsWith("USER")) return "Text aus der Prozedur " + nvl(value("DATASTORE", "PROCEDURE")).replace("\"", "");
        if (d.startsWith("DIRECTORY") || d.startsWith("FILE")) {
            v = value("DATASTORE", "DIRECTORY");
            if (v == null) v = value("DATASTORE", "PATH");
            return "Spalte enthält Dateinamen" + (v == null ? "" : " im Verzeichnis " + v);
        }
        if (d.startsWith("MULTI")) return "Text aus den Spalten " + nvl(value("DATASTORE", "COLUMNS"));
        if (d.startsWith("NESTED")) return "Text aus der Nested Table " + nvl(value("DATASTORE", "NESTED_COLUMN"));
        if (d.startsWith("URL") || d.startsWith("NETWORK")) return "Spalte enthält URLs";
        return "Text direkt aus der Spalte " + column;
    }

    public String value(String cls, String attribute) {
        for (String[] v : values) if (v[0].equalsIgnoreCase(cls) && v[1].equalsIgnoreCase(attribute)) return v[2];
        return null;
    }

    private static String nvl(String s) {
        return s == null ? "?" : s;
    }
}
