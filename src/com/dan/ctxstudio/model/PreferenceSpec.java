package com.dan.ctxstudio.model;

import java.util.*;

/**
 * Erzeugt die CTX_DDL-Aufrufe für Preferences: Neuanlage, Änderung (SET/UNSET_ATTRIBUTE) und Löschen.
 * Werte werden als Map Attribut → Wert übergeben, nur gesetzte Attribute (null/leer = Standard).
 */
public final class PreferenceSpec {

    private PreferenceSpec() { }

    /** Gültiger Preference-Name (ohne Owner). */
    public static boolean isValidName(String name) {
        return name != null && name.trim().matches("[A-Za-z][A-Za-z0-9_$#]{0,127}");
    }

    public static String createScript(String name, String object, Map<String, String> values) {
        StringBuilder b = new StringBuilder("BEGIN\n");
        b.append("  ctx_ddl.create_preference(").append(lit(name)).append(", ").append(lit(object)).append(");\n");
        for (Map.Entry<String, String> e : sorted(values).entrySet()) {
            b.append("  ctx_ddl.set_attribute(").append(lit(name)).append(", ").append(lit(e.getKey())).append(", ")
                    .append(lit(e.getValue())).append(");\n");
        }
        return b.append("END;").toString();
    }

    /**
     * Änderungen zwischen zwei Ständen; null, wenn nichts zu tun ist.
     * Neue/geänderte Werte → SET_ATTRIBUTE, entfernte → UNSET_ATTRIBUTE.
     */
    public static String updateScript(String name, Map<String, String> before, Map<String, String> after) {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, String> e : sorted(after).entrySet()) {
            String old = before.get(e.getKey());
            if (!Objects.equals(old, e.getValue())) {
                lines.add("  ctx_ddl.set_attribute(" + lit(name) + ", " + lit(e.getKey()) + ", " + lit(e.getValue()) + ");");
            }
        }
        for (String k : new TreeSet<>(before.keySet())) {
            if (!after.containsKey(k)) lines.add("  ctx_ddl.unset_attribute(" + lit(name) + ", " + lit(k) + ");");
        }
        if (lines.isEmpty()) return null;
        return "BEGIN\n" + String.join("\n", lines) + "\nEND;";
    }

    public static String dropScript(String name) {
        return "BEGIN\n  ctx_ddl.drop_preference(" + lit(name) + ");\nEND;";
    }

    /** Anzahl der Änderungen (für Statusanzeigen). */
    public static int changeCount(Map<String, String> before, Map<String, String> after) {
        int n = 0;
        for (Map.Entry<String, String> e : after.entrySet()) if (!Objects.equals(before.get(e.getKey()), e.getValue())) n++;
        for (String k : before.keySet()) if (!after.containsKey(k)) n++;
        return n;
    }

    private static Map<String, String> sorted(Map<String, String> m) {
        Map<String, String> t = new TreeMap<>();
        for (Map.Entry<String, String> e : m.entrySet()) {
            if (e.getValue() != null && !e.getValue().trim().isEmpty()) t.put(e.getKey(), e.getValue().trim());
        }
        return t;
    }

    static String lit(String s) {
        return s == null ? "NULL" : "'" + s.replace("'", "''") + "'";
    }
}
