package com.dan.ctxstudio.model;

/** Oracle-Text-Indextypen. */
public enum CtxIndexType {
    CONTEXT("CTXSYS.CONTEXT", "Volltext für große Dokumente, CONTAINS-Abfragen, asynchrone Synchronisation"),
    CTXCAT("CTXSYS.CTXCAT", "Katalog-Index für kurze Texte + strukturierte Kriterien, CATSEARCH, transaktional"),
    CTXRULE("CTXSYS.CTXRULE", "Regel-Index für Klassifikation eingehender Dokumente, MATCHES");

    public final String indextype;
    public final String description;

    CtxIndexType(String indextype, String description) {
        this.indextype = indextype;
        this.description = description;
    }

    public static CtxIndexType parse(String s) {
        if (s == null) return CONTEXT;
        String u = s.toUpperCase();
        for (CtxIndexType t : values()) if (u.contains(t.name())) return t;
        return CONTEXT;
    }
}
