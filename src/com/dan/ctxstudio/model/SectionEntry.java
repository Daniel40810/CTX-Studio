package com.dan.ctxstudio.model;

import java.util.Locale;

/**
 * Eine Section einer Section Group (aus CTX_SECTIONS bzw. neu im Editor).
 * Identität im Editor ({@link #equals}) ist der Name – Zonen, Felder, Spezial- und Daten-Sections teilen sich
 * in einer Gruppe einen Namensraum; Stop-Sections (AUTO) haben keinen eigenen Namen und zählen über ihren Tag.
 * Für den Vergleich „gespeichert ↔ Entwurf“ dient {@link #signature()} (Art, Name, Tag, Sichtbarkeit, Datentyp).
 */
public final class SectionEntry {

    public enum Kind {
        ZONE("ZONE", "Zone", true),
        FIELD("FIELD", "Feld", true),
        ATTR("ATTR", "Attribut", true),
        SPECIAL("SPECIAL", "Spezial", false),
        STOP("STOP", "Stop", true),
        MDATA("MDATA", "MDATA", false),
        SDATA("SDATA", "SDATA", false),
        NDATA("NDATA", "NDATA", false),
        MVDATA("MVDATA", "MVDATA", false),
        OTHER("?", "Sonstige", false);

        public final String dbType;
        public final String label;
        /** Lässt sich per ALTER INDEX … PARAMETERS ('add … section …') ohne Rebuild zu einem Index hinzufügen. */
        public final boolean indexAddable;

        Kind(String dbType, String label, boolean indexAddable) {
            this.dbType = dbType;
            this.label = label;
            this.indexAddable = indexAddable;
        }

        /** Art aus CTX_SECTIONS.SEC_TYPE bzw. aus einem Attributnamen in CTX_OBJECT_ATTRIBUTES. */
        public static Kind parse(String s) {
            if (s == null) return OTHER;
            String t = s.trim().toUpperCase(Locale.ROOT);
            for (Kind k : values()) if (k != OTHER && k.dbType.equals(t)) return k;
            return OTHER;
        }

        @Override public String toString() { return label; }
    }

    /** Datentypen für SDATA-Sections (CTX_DDL.ADD_SDATA_SECTION). */
    public static final String[] SDATA_TYPES = {"VARCHAR2", "CHAR", "NUMBER", "DATE", "RAW", "BINARY_DOUBLE", "BINARY_FLOAT", "TIMESTAMP"};

    /** Namen der Spezial-Sections. */
    public static final String[] SPECIAL_NAMES = {"SENTENCE", "PARAGRAPH"};

    public final Kind kind;
    /** Originale Art aus dem Dictionary (für Sonstige). */
    public final String rawType;
    public final String name;
    public final String tag;
    /** Nur bei FIELD von Bedeutung. */
    public final boolean visible;
    /** Nur bei SDATA; null = Standard (VARCHAR2). */
    public final String datatype;
    /** SEC_ID aus dem Dictionary, null bei neuen Einträgen. */
    public final Integer id;

    public SectionEntry(Kind kind, String rawType, String name, String tag, boolean visible, String datatype, Integer id) {
        this.kind = kind;
        this.rawType = rawType == null ? kind.dbType : rawType;
        this.name = blank(name) ? null : name.trim().toUpperCase(Locale.ROOT);
        this.tag = blank(tag) ? null : tag.trim();
        this.visible = kind == Kind.FIELD && visible;
        this.datatype = kind == Kind.SDATA && !blank(datatype) ? datatype.trim().toUpperCase(Locale.ROOT) : null;
        this.id = id;
    }

    /** Neue Section (ohne ID). */
    public static SectionEntry of(Kind kind, String name, String tag, boolean visible, String datatype) {
        return new SectionEntry(kind, null, name, tag, visible, datatype, null);
    }

    /** Dieselbe Section ohne Dictionary-ID – für Kopien in einen neuen Entwurf. */
    public SectionEntry withoutId() {
        return id == null ? this : new SectionEntry(kind, rawType, name, tag, visible, datatype, null);
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }

    /** Schlüssel im Editor: Name (Stop-Sections: Tag). */
    public String key() {
        return kind == Kind.STOP ? "STOP|" + (tag == null ? "" : tag.toUpperCase(Locale.ROOT)) : "SEC|" + (name == null ? "#" + id : name);
    }

    /** Vollständige Definition – unterscheidet sich die, ist die Section geändert. */
    public String signature() {
        return kind.dbType + "|" + key() + "|" + (tag == null ? "" : tag) + "|" + (kind == Kind.FIELD ? visible : "")
                + "|" + (kind == Kind.SDATA ? (datatype == null ? "VARCHAR2" : datatype) : "");
    }

    /** Eigenschaften für die Tabelle: „sichtbar“, Datentyp … */
    public String properties() {
        switch (kind) {
            case FIELD: return visible ? "sichtbar" : "unsichtbar";
            case SDATA: return datatype == null ? "VARCHAR2" : datatype;
            case OTHER: return rawType;
            default: return "";
        }
    }

    /** Aus einem Tag abgeleiteter Section-Name: Großbuchstaben, Sonderzeichen → _ (z. B. kapitel@nr → KAPITEL_NR). */
    public static String deriveName(String tag) {
        if (tag == null) return null;
        String n = tag.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_]", "_").replaceAll("_+", "_");
        n = n.replaceAll("^[^A-Z]+", "").replaceAll("_$", "");
        return n.isEmpty() ? null : n;
    }

    /** Gültiger Section-Name: Buchstabe, dann Buchstaben, Ziffern, _ (höchstens 64 Byte). */
    public static boolean isValidName(String n) {
        return n != null && n.matches("[A-Za-z][A-Za-z0-9_]*") && n.length() <= 64;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof SectionEntry && ((SectionEntry) o).key().equals(key());
    }

    @Override
    public int hashCode() {
        return key().hashCode();
    }

    @Override
    public String toString() {
        return kind.label + " " + (name == null ? "" : name) + (tag != null ? " <" + tag + ">" : "")
                + (properties().isEmpty() ? "" : " " + properties());
    }
}
