package com.dan.ctxstudio.model;

import java.util.Locale;

/**
 * Stopp-Entität einer Extraktions-Policy: ein Name (Groß-/Kleinschreibung zählt), ein Typ (egal) oder beides.
 * Name leer = der ganze Typ wird unterdrückt. Wirksam erst nach COMPILE.
 */
public final class StopEntity {

    public String name;
    public String type;
    public String comments;
    /** compiled, not compiled, to be deleted – null bei neuen Einträgen. */
    public String status;

    public StopEntity() { }

    public StopEntity(String name, String type, String comments) {
        this.name = blankToNull(name);
        this.type = blankToNull(type);
        this.comments = blankToNull(comments);
    }

    public StopEntity copy() {
        StopEntity s = new StopEntity(name, type, comments);
        s.status = status;
        return s;
    }

    public static String blankToNull(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    /** Schlüssel wie Oracle ihn vergleicht: Name exakt, Typ ohne Groß-/Kleinschreibung. */
    public String key() {
        return (name == null ? "" : name) + "\u0001" + (type == null ? "" : type.toLowerCase(Locale.ROOT));
    }

    public boolean sameContent(StopEntity o) {
        return o != null && key().equals(o.key()) && (comments == null ? "" : comments).equals(o.comments == null ? "" : o.comments);
    }

    public String problem() {
        if (name == null && type == null) return "Name oder Typ angeben – beides leer geht nicht.";
        if (comments != null && comments.length() > 4000) return "Kommentar über 4000 Zeichen.";
        return null;
    }
}
