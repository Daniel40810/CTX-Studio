package com.dan.ctxstudio.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ein Index im Detail fürs Dashboard (Stufe G2): Kopfdaten, Partitionen, Sektionen, Token-Tabellen und
 * Zeilenzahlen. Ein Bereich ist der ganze Index ({@code part == null}) oder eine Partition.
 * <p>
 * An der DB geprüft (G2, Prüfungen 5–7): $I-Tabellen unterscheiden sich je Indextyp – CONTEXT und CTXRULE
 * (Regeln) mit TOKEN_TEXT, CTXCAT mit DR$TOKEN (eine Zeile je Token und Dokument), CTXRULE SVM mit
 * FEATURE_TEXT. Lokal partitionierte Indizes haben je Partition eigene Tabellen (DR$IDX#0001$I, Nummer = IXP_ID).
 */
public class IndexDetail {

    /** Zeilenart einer Token-Tabelle. */
    public enum Kind { CONTEXT, CTXCAT, SVM }

    /** Partition eines lokal partitionierten Index. */
    public static final class Part {
        public int id;
        public String name;
        public long docIds;
        public String status;

        @Override public String toString() { return name; }
    }

    /** Eine Token-Tabelle ($I, bei CONTEXT2 auch $G) mit ihren Spalten-Ausdrücken. */
    public static final class TokenTable {
        public String table;
        /** IXP_ID der Partition, 0 ohne Partitionen. */
        public int part;
        /** I oder G. */
        public String suffix;
        public Kind kind;
        public String textCol, typeCol, docsExpr, bytesExpr;
        /** Gewicht eines Merkmals (nur CTXRULE SVM: FEATURE_SCORE), sonst „0“. */
        public String scoreExpr = "0";
    }

    /** Ein Token mit Kennzahlen aus $I (und $G). */
    public static final class TokenStat {
        public String text;
        public int type;
        /** Summe TOKEN_COUNT = Dokumente mit dem Token, gelöschte bis zum Optimieren eingeschlossen. */
        public long docs;
        public long rows;
        /** Summe der Länge von TOKEN_INFO in Bytes. */
        public long bytes;
        /** Fragmentierung des Tokens laut INDEX_STATS (0..1), sonst -1. */
        public double frag = -1;
        /** Gewicht (CTXRULE SVM: FEATURE_SCORE), sonst 0. */
        public double score;
    }

    /** Kennzahlen eines Token-Typs; Tokens bei Partitionen je Partition gezählt. */
    public static final class TypeStat {
        public int type;
        public long tokens, rows, bytes;
    }

    /** Auszug aus CTX_REPORT.INDEX_STATS (XML). */
    public static final class FragStats {
        public long indexedDocs = -1, allocatedDocids = -1, iRows = -1, uniqueTokens = -1;
        public long iDataSize = -1, optimalRows = -1, garbageDocids = -1, garbageSize = -1;
        /** Zeilen-Fragmentierung 0..1 (1 − optimal / $I-Zeilen), -1 = unbekannt. */
        public double rowFrag = -1;
        public final List<TokenStat> mostFragmented = new ArrayList<>();
        public long ms;
        public long at;
        public String part;
    }

    public String name;
    /** IDX_TYPE wie in CTX_USER_INDEXES (CONTEXT, CONTEXT2, CTXCAT, CTXRULE). */
    public String rawType = "";
    public boolean policy;
    public String owner, table, column;
    public String status = "";
    public String sync = "";
    public long docIds;
    /** Objekte des Index: Klasse (LEXER, SECTION_GROUP, …) → Objekt (z. B. BASIC_LEXER). */
    public final Map<String, String> objects = new HashMap<>();
    public final List<Part> parts = new ArrayList<>();
    /** Sektionen aus CTX_USER_INDEX_SECTIONS: {Typ, Name, Tag, Datentyp}. */
    public final List<String[]> sections = new ArrayList<>();
    public final List<TokenTable> tokenTables = new ArrayList<>();
    /** Zeilen je Tabelle ($I, $G, $N). */
    public final Map<String, Long> rowsByTable = new HashMap<>();
    /** $N-Tabellen je Partition (0 ohne Partitionen). */
    public final Map<Integer, String> nTables = new HashMap<>();

    public boolean isPartitioned() { return !parts.isEmpty(); }

    /** INDEX_STATS gibt es nur für CONTEXT und CONTEXT2 (sonst DRG-11119). */
    public boolean statsSupported() {
        return !policy && ("CONTEXT".equals(rawType) || "CONTEXT2".equals(rawType));
    }

    /** INDEX_STATS braucht bei Partitionen eine Partition (sonst DRG-13102). */
    public boolean statsPossible(Part p) {
        return statsSupported() && (p != null || !isPartitioned());
    }

    public Kind kind() {
        return tokenTables.isEmpty() ? Kind.CONTEXT : tokenTables.get(0).kind;
    }

    public List<TokenTable> tables(Part p) {
        List<TokenTable> l = new ArrayList<>();
        for (TokenTable t : tokenTables) if (p == null || t.part == p.id) l.add(t);
        return l;
    }

    public Part part(String partName) {
        for (Part p : parts) if (p.name.equals(partName)) return p;
        return null;
    }

    public long docIds(Part p) {
        return p == null ? docIds : p.docIds;
    }

    /** Zeilen in $N (gelöschte DocIDs bis zum Optimieren); -1 = keine $N-Tabelle. */
    public long garbage(Part p) {
        long sum = 0;
        boolean seen = false;
        for (Map.Entry<Integer, String> e : nTables.entrySet()) {
            if (p != null && e.getKey() != p.id) continue;
            Long r = rowsByTable.get(e.getValue());
            if (r != null) {
                sum += r;
                seen = true;
            }
        }
        return seen ? sum : -1;
    }

    /** $I- und $G-Zeilen im Bereich. */
    public long tokenRows(Part p) {
        long sum = 0;
        for (TokenTable t : tables(p)) {
            Long r = rowsByTable.get(t.table);
            if (r != null) sum += r;
        }
        return sum;
    }

    public String lexer() { return objects.get("LEXER"); }

    public String sectionGroup() { return objects.get("SECTION_GROUP"); }

    /** Sektionen eines Typs (z. B. „SDATA“, „FIELD“) als Namen. */
    public List<String> sectionNames(String typePart) {
        List<String> l = new ArrayList<>();
        for (String[] s : sections) {
            if (s[0] != null && s[0].contains(typePart) && s[1] != null && !s[1].isEmpty()) l.add(s[1]);
        }
        return l;
    }
}
