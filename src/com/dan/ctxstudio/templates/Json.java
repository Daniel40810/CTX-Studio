package com.dan.ctxstudio.templates;

import java.util.*;

/**
 * Kleiner JSON-Leser/-Schreiber ohne Fremdbibliothek (Java 8 hat keinen eingebauten).
 * Objekte werden zu {@link LinkedHashMap}, Arrays zu {@link ArrayList}, Zahlen zu Long bzw. Double,
 * dazu String, Boolean und null. Geschrieben wird eingerückt und UTF-8-freundlich (nur Steuerzeichen werden maskiert).
 */
public final class Json {

    private final String s;
    private int i;

    private Json(String s) {
        this.s = s;
    }

    public static Object parse(String text) {
        Json p = new Json(text);
        p.ws();
        Object v = p.value();
        p.ws();
        if (p.i < p.s.length()) throw p.error("Unerwartete Zeichen nach dem Ende");
        return v;
    }

    private IllegalArgumentException error(String msg) {
        int line = 1, col = 1;
        for (int k = 0; k < i && k < s.length(); k++) {
            if (s.charAt(k) == '\n') { line++; col = 1; } else col++;
        }
        return new IllegalArgumentException("JSON: " + msg + " (Zeile " + line + ", Spalte " + col + ")");
    }

    private void ws() {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
    }

    private Object value() {
        if (i >= s.length()) throw error("Wert erwartet");
        char c = s.charAt(i);
        switch (c) {
            case '{': return object();
            case '[': return array();
            case '"': return string();
            case 't': return literal("true", Boolean.TRUE);
            case 'f': return literal("false", Boolean.FALSE);
            case 'n': return literal("null", null);
            default:
                if (c == '-' || Character.isDigit(c)) return number();
                throw error("Unerwartetes Zeichen '" + c + "'");
        }
    }

    private Object literal(String word, Object v) {
        if (!s.startsWith(word, i)) throw error(word + " erwartet");
        i += word.length();
        return v;
    }

    private Map<String, Object> object() {
        Map<String, Object> m = new LinkedHashMap<>();
        i++;
        ws();
        if (peek() == '}') { i++; return m; }
        while (true) {
            ws();
            if (peek() != '"') throw error("Schlüssel in Anführungszeichen erwartet");
            String k = string();
            ws();
            if (peek() != ':') throw error("':' erwartet");
            i++;
            ws();
            m.put(k, value());
            ws();
            char c = peek();
            if (c == ',') { i++; continue; }
            if (c == '}') { i++; return m; }
            throw error("',' oder '}' erwartet");
        }
    }

    private List<Object> array() {
        List<Object> l = new ArrayList<>();
        i++;
        ws();
        if (peek() == ']') { i++; return l; }
        while (true) {
            ws();
            l.add(value());
            ws();
            char c = peek();
            if (c == ',') { i++; continue; }
            if (c == ']') { i++; return l; }
            throw error("',' oder ']' erwartet");
        }
    }

    private char peek() {
        if (i >= s.length()) throw error("Unerwartetes Ende");
        return s.charAt(i);
    }

    private String string() {
        StringBuilder b = new StringBuilder();
        i++;
        while (true) {
            if (i >= s.length()) throw error("Zeichenkette nicht geschlossen");
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            if (i >= s.length()) throw error("Escape unvollständig");
            char e = s.charAt(i++);
            switch (e) {
                case '"': b.append('"'); break;
                case '\\': b.append('\\'); break;
                case '/': b.append('/'); break;
                case 'b': b.append('\b'); break;
                case 'f': b.append('\f'); break;
                case 'n': b.append('\n'); break;
                case 'r': b.append('\r'); break;
                case 't': b.append('\t'); break;
                case 'u':
                    if (i + 4 > s.length()) throw error("\\u unvollständig");
                    b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                    i += 4;
                    break;
                default: throw error("Unbekanntes Escape \\" + e);
            }
        }
    }

    private Object number() {
        int start = i;
        if (s.charAt(i) == '-') i++;
        while (i < s.length() && "0123456789.eE+-".indexOf(s.charAt(i)) >= 0) i++;
        String t = s.substring(start, i);
        try {
            if (t.contains(".") || t.contains("e") || t.contains("E")) return Double.valueOf(t);
            return Long.valueOf(t);
        } catch (NumberFormatException ex) {
            throw error("Ungültige Zahl " + t);
        }
    }

    // ------------------------------------------------------------------ Schreiben

    public static String write(Object v) {
        StringBuilder b = new StringBuilder();
        write(b, v, 0);
        return b.append('\n').toString();
    }

    private static void write(StringBuilder b, Object v, int indent) {
        if (v == null) { b.append("null"); return; }
        if (v instanceof String) { quote(b, (String) v); return; }
        if (v instanceof Boolean || v instanceof Number) { b.append(v); return; }
        if (v instanceof Map) {
            Map<?, ?> m = (Map<?, ?>) v;
            if (m.isEmpty()) { b.append("{}"); return; }
            // kleine flache Objekte in eine Zeile – Einträge wie {"type": "WORD", "text": "der"} bleiben lesbar
            if (flat(m)) {
                b.append('{');
                int n = 0;
                for (Map.Entry<?, ?> e : m.entrySet()) {
                    if (n++ > 0) b.append(", ");
                    quote(b, String.valueOf(e.getKey()));
                    b.append(": ");
                    write(b, e.getValue(), indent);
                }
                b.append('}');
                return;
            }
            b.append("{\n");
            int n = 0;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (n++ > 0) b.append(",\n");
                pad(b, indent + 1);
                quote(b, String.valueOf(e.getKey()));
                b.append(": ");
                write(b, e.getValue(), indent + 1);
            }
            b.append('\n');
            pad(b, indent);
            b.append('}');
            return;
        }
        if (v instanceof Collection) {
            Collection<?> c = (Collection<?>) v;
            if (c.isEmpty()) { b.append("[]"); return; }
            b.append("[\n");
            int n = 0;
            for (Object o : c) {
                if (n++ > 0) b.append(",\n");
                pad(b, indent + 1);
                write(b, o, indent + 1);
            }
            b.append('\n');
            pad(b, indent);
            b.append(']');
            return;
        }
        quote(b, String.valueOf(v));
    }

    private static boolean flat(Map<?, ?> m) {
        if (m.size() > 5) return false;
        int len = 0;
        for (Map.Entry<?, ?> e : m.entrySet()) {
            Object v = e.getValue();
            if (v instanceof Map || v instanceof Collection) return false;
            len += String.valueOf(e.getKey()).length() + String.valueOf(v).length() + 6;
        }
        return len < 90;
    }

    private static void pad(StringBuilder b, int indent) {
        for (int k = 0; k < indent; k++) b.append("  ");
    }

    private static void quote(StringBuilder b, String s) {
        b.append('"');
        for (int k = 0; k < s.length(); k++) {
            char c = s.charAt(k);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        b.append('"');
    }
}
