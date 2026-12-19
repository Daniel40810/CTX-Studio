package com.dan.ctxstudio.model;

/** Optimierungsstufen für CTX_DDL.OPTIMIZE_INDEX. */
public enum OptimizeMode {
    FAST("Fragmente zusammenführen, gelöschte Docs bleiben"),
    FULL("Fragmente zusammenführen und gelöschte Docs entfernen (maxtime möglich)"),
    REBUILD("$I-Tabelle komplett neu aufbauen (schnell, braucht Platz)"),
    TOKEN("Nur ein bestimmtes Token optimieren"),
    TOKEN_TYPE("Alle Tokens eines Token-Typs optimieren");

    public final String description;

    OptimizeMode(String d) { this.description = d; }

    @Override
    public String toString() { return name(); }
}
