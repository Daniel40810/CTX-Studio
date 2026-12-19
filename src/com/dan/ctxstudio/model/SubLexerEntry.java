package com.dan.ctxstudio.model;

import java.util.Locale;

/**
 * Ein Sub-Lexer eines MULTI_LEXER (aus CTX_SUB_LEXERS bzw. neu im Editor).
 * Identität ({@link #equals}) ist die Sprache – je Sprache gibt es genau einen Sub-Lexer;
 * {@link #signature()} vergleicht zusätzlich Sub-Lexer, Alternativwert und Sprachabhängigkeit.
 */
public final class SubLexerEntry {

    public static final String DEFAULT = "DEFAULT";

    /** Sprache (NLS-Name oder -Kürzel, DEFAULT oder – bei sprachunabhängigen Sub-Lexern – ein frei gewähltes Symbol). */
    public final String language;
    /** Alternativwert für die Sprachspalte, z. B. „de“; null = keiner. */
    public final String altValue;
    /** Name der Lexer-Preference (gleicher Besitzer wie der MULTI_LEXER). */
    public final String subLexer;
    public final boolean languageDependent;

    public SubLexerEntry(String language, String altValue, String subLexer, boolean languageDependent) {
        this.language = language == null ? "" : language.trim().toUpperCase(Locale.ROOT);
        this.altValue = altValue == null || altValue.trim().isEmpty() ? null : altValue.trim();
        String s = subLexer == null ? "" : subLexer.trim().toUpperCase(Locale.ROOT);
        int dot = s.indexOf('.');
        this.subLexer = dot >= 0 ? s.substring(dot + 1) : s;
        this.languageDependent = languageDependent;
    }

    public boolean isDefault() {
        return DEFAULT.equals(language);
    }

    public String signature() {
        return language + "|" + subLexer + "|" + (altValue == null ? "" : altValue.toUpperCase(Locale.ROOT)) + "|" + languageDependent;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof SubLexerEntry && ((SubLexerEntry) o).language.equals(language);
    }

    @Override
    public int hashCode() {
        return language.hashCode();
    }

    @Override
    public String toString() {
        return language + " → " + subLexer + (altValue != null ? " (" + altValue + ")" : "") + (languageDependent ? "" : " [sprachunabhängig]");
    }
}
