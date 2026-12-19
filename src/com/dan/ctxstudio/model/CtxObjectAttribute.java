package com.dan.ctxstudio.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Attribut eines Oracle-Text-Objekts (z. B. BASIC_LEXER.COMPOSITE) laut CTX_OBJECT_ATTRIBUTES,
 * ergänzt um die erlaubten Werte aus CTX_OBJECT_ATTRIBUTE_LOV. Grundlage des datengetriebenen Editors.
 */
public class CtxObjectAttribute {

    /** Wie das Attribut bearbeitet wird. */
    public enum Kind { BOOLEAN, LOV, INTEGER, DECIMAL, PROCEDURE, STRING }

    public String prefClass;
    public String object;
    public String name;
    public String datatype;       // STRING, INTEGER, BOOLEAN, PROCEDURE oder leer (Dezimalzahl)
    public boolean required;
    public String defaultValue;   // Anzeige-Text, z. B. "FALSE", "NONE", "REQUIRED"
    public Double min;
    public Double max;
    public Integer maxLength;
    public String description;
    /** Erlaubte Werte (Labels, in Oracle-Reihenfolge); leer = freie Eingabe. */
    public final List<String> lov = new ArrayList<>();

    public Kind kind() {
        if ("BOOLEAN".equals(datatype)) return Kind.BOOLEAN;
        if (!lov.isEmpty()) return Kind.LOV;
        if ("INTEGER".equals(datatype)) return Kind.INTEGER;
        if (datatype == null || datatype.trim().isEmpty()) return Kind.DECIMAL;
        if ("PROCEDURE".equals(datatype)) return Kind.PROCEDURE;
        return Kind.STRING;
    }

    /**
     * Vergleichbare Form eines Werts. Oracle speichert Boolesche Werte als YES/NO, die Metadaten
     * nennen TRUE/FALSE – beides wird zu TRUE/FALSE. LOV-Werte in Großschrift. Leer = nicht gesetzt (null).
     */
    public String normalize(String v) {
        if (v == null) return null;
        String t = v.trim();
        if (t.isEmpty()) return null;
        switch (kind()) {
            case BOOLEAN: {
                String u = t.toUpperCase(Locale.ROOT);
                if (u.equals("YES") || u.equals("Y") || u.equals("TRUE") || u.equals("T") || u.equals("1")) return "TRUE";
                if (u.equals("NO") || u.equals("N") || u.equals("FALSE") || u.equals("F") || u.equals("0")) return "FALSE";
                return u;
            }
            case LOV:
                return t.toUpperCase(Locale.ROOT);
            case DECIMAL:
                return t.replace(',', '.');
            default:
                return t;
        }
    }

    /** Prüft einen Wert; null = in Ordnung, sonst kurze Meldung. */
    public String validate(String v) {
        String t = v == null ? "" : v.trim();
        if (t.isEmpty()) return required ? "Pflichtattribut – bitte setzen" : null;
        switch (kind()) {
            case BOOLEAN:
                String b = normalize(t);
                return "TRUE".equals(b) || "FALSE".equals(b) ? null : "TRUE oder FALSE erwartet";
            case LOV:
                return lov.contains(t.toUpperCase(Locale.ROOT)) ? null : "erlaubt: " + String.join(", ", lov);
            case INTEGER:
                try {
                    return range(Long.parseLong(t));
                } catch (NumberFormatException e) {
                    return "ganze Zahl erwartet";
                }
            case DECIMAL:
                try {
                    return range(Double.parseDouble(t.replace(',', '.')));
                } catch (NumberFormatException e) {
                    return "Zahl erwartet";
                }
            default:
                return maxLength != null && maxLength > 0 && t.length() > maxLength ? "höchstens " + maxLength + " Zeichen" : null;
        }
    }

    private String range(double d) {
        if (min != null && d < min) return "mindestens " + fmt(min);
        if (max != null && d > max) return "höchstens " + fmt(max);
        return null;
    }

    /** Hinweis für Platzhalter: Standardwert und Grenzen. */
    public String hint() {
        StringBuilder b = new StringBuilder();
        if (required) b.append("Pflicht");
        else b.append("Standard: ").append(defaultValue == null || defaultValue.isEmpty() ? "—" : defaultValue);
        if (min != null || max != null) {
            b.append("  ·  ");
            if (min != null && max != null) b.append(fmt(min)).append(" … ").append(fmt(max));
            else if (min != null) b.append("≥ ").append(fmt(min));
            else b.append("≤ ").append(fmt(max));
        }
        if (maxLength != null && maxLength > 0 && kind() != Kind.INTEGER && kind() != Kind.DECIMAL) {
            b.append("  ·  max. ").append(maxLength).append(" Zeichen");
        }
        return b.toString();
    }

    static String fmt(double d) {
        return d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) d) : String.valueOf(d);
    }

    @Override
    public String toString() { return object + "." + name; }
}
