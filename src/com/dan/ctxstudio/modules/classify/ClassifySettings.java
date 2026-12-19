package com.dan.ctxstudio.modules.classify;

import com.dan.ctxstudio.dal.SqlLog;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Einstellungen des Klassifikations-Moduls in {@code ~/.ctxstudio/klassifikation.properties}: Namenstabelle der
 * Kategorien je Klassifikator, Auswertungs-Einstellungen je Klassifikator und die SVM-Modelle, die das Studio
 * selbst angelegt hat (nur diese löscht es beim Ersetzen oder Löschen mit).
 */
final class ClassifySettings {

    private static final String SEP = "|";

    private final File file = new File(System.getProperty("user.home"), ".ctxstudio/klassifikation.properties");
    private final Properties p = new Properties();
    private final String prefix;

    ClassifySettings(String schemaKey) {
        this.prefix = schemaKey == null ? "" : schemaKey.toUpperCase() + ".";
        if (file.isFile()) {
            try (Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException e) {
                SqlLog.warn("Klassifikations-Einstellungen nicht lesbar: " + e.getMessage());
            }
        }
    }

    private void save() {
        try {
            File dir = file.getParentFile();
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Ordner " + dir + " fehlt");
            try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
                p.store(w, "CTX Studio – Klassifikation");
            }
        } catch (IOException e) {
            SqlLog.warn("Klassifikations-Einstellungen nicht speicherbar: " + e.getMessage());
        }
    }

    private String get(String key) { return p.getProperty(prefix + key); }

    private void put(String key, String value) {
        if (value == null) p.remove(prefix + key); else p.setProperty(prefix + key, value);
        save();
    }

    // -------------------------------------------------------------- Kategorienamen

    /** {Tabelle, ID-Spalte, Namensspalte}; {} = bewusst keine; null = noch nie festgelegt. */
    String[] names(String index) {
        String v = get("names." + index);
        if (v == null) return null;
        if (v.isEmpty()) return new String[0];
        String[] f = v.split("\\|", -1);
        return f.length == 3 ? f : null;
    }

    void setNames(String index, String[] mapping) {
        put("names." + index, mapping == null || mapping.length < 3 ? "" : mapping[0] + SEP + mapping[1] + SEP + mapping[2]);
    }

    // -------------------------------------------------------------- Auswertung

    static final class Eval {
        String source;
        boolean fromColumn;
        String actualColumn, mapTable, mapDoc, mapCat, filter;
    }

    Eval eval(String index) {
        String v = get("eval." + index);
        if (v == null) return null;
        String[] f = v.split("\\|", -1);
        if (f.length < 7) return null;
        Eval e = new Eval();
        e.source = f[0];
        e.fromColumn = "C".equals(f[1]);
        e.actualColumn = f[2];
        e.mapTable = f[3];
        e.mapDoc = f[4];
        e.mapCat = f[5];
        // Filter darf das Trennzeichen enthalten
        StringBuilder flt = new StringBuilder(f[6]);
        for (int i = 7; i < f.length; i++) flt.append(SEP).append(f[i]);
        e.filter = flt.toString();
        return e;
    }

    void setEval(String index, Eval e) {
        put("eval." + index, nz(e.source) + SEP + (e.fromColumn ? "C" : "M") + SEP + nz(e.actualColumn) + SEP + nz(e.mapTable) + SEP
                + nz(e.mapDoc) + SEP + nz(e.mapCat) + SEP + nz(e.filter));
    }

    private static String nz(String s) { return s == null ? "" : s; }

    /** Einstellungen eines gelöschten Klassifikators entfernen. */
    void forget(String index) {
        p.remove(prefix + "names." + index);
        p.remove(prefix + "eval." + index);
        save();
    }

    // -------------------------------------------------------------- SVM-Modelle

    String svmModel(String table) { return get("model." + table); }

    void setSvmModel(String table, String model) { put("model." + table, model); }
}
