package com.dan.ctxstudio.model;

import java.util.Locale;
import java.util.Objects;

/** Eintrag einer Stoplist laut CTX_STOPWORDS: Stoppwort, Stopclass oder Stoptheme. */
public final class StopEntry {

    public enum Type {
        WORD("STOP_WORD", "Wort"), CLASS("STOP_CLASS", "Klasse"), THEME("STOP_THEME", "Thema");

        public final String dbName;
        public final String label;

        Type(String dbName, String label) {
            this.dbName = dbName;
            this.label = label;
        }

        public static Type parse(String s) {
            for (Type t : values()) if (t.dbName.equalsIgnoreCase(s) || t.name().equalsIgnoreCase(s)) return t;
            return WORD;
        }
    }

    public final Type type;
    public final String text;
    /** Nur bei MULTI_STOPLIST: Sprache des Stoppworts (z. B. GERMAN oder ALL). */
    public final String language;
    /** Nur bei Stopclasses: Suchmuster (regulärer Ausdruck), sonst null. */
    public final String pattern;

    public StopEntry(Type type, String text, String language, String pattern) {
        this.type = type;
        this.text = text == null ? "" : text.trim();
        this.language = blank(language) ? null : language.trim().toUpperCase(Locale.ROOT);
        this.pattern = blank(pattern) ? null : pattern;
    }

    /** Kopie ohne Sprache (für BASIC_STOPLIST, dort gibt es keine Sprache). */
    public StopEntry withoutLanguage() {
        return language == null ? this : new StopEntry(type, text, null, pattern);
    }

    /** Identität ohne Groß/Klein; bei Klassen gehört das Muster dazu (geändertes Muster = neu anlegen). */
    public String key() {
        return type.name() + "|" + text.toUpperCase(Locale.ROOT) + "|" + (language == null ? "" : language)
                + (type == Type.CLASS ? "|" + (pattern == null ? "" : pattern) : "");
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof StopEntry && key().equals(((StopEntry) o).key());
    }

    @Override
    public int hashCode() {
        return Objects.hash(key());
    }

    @Override
    public String toString() {
        return type.label + " " + text + (language != null ? " (" + language + ")" : "") + (pattern != null ? " ~ " + pattern : "");
    }
}
