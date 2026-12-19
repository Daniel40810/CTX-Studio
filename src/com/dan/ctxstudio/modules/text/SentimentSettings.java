package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.dal.CtxSentimentTrainDao.LabelSource;
import com.dan.ctxstudio.dal.SqlLog;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Einstellungen der Sentiment-Reiter in {@code ~/.ctxstudio/sentiment.properties} (je Schema): Label-Tabelle je
 * Quelle und die Steckbriefe der Klassifizierer, die das Studio trainiert hat (Quelle, Labels, Holdout, Neutrale,
 * Preference, Verteilung) – Oracle merkt sich davon nichts.
 */
final class SentimentSettings {

    /** Steckbrief eines im Studio trainierten Klassifizierers. */
    static final class Trained {
        String index, table, docCol, labelCol, pref, created;
        int holdout;
        boolean neutral;
        long pos, neg, neu;

        LabelSource labels() { return new LabelSource(table, docCol, labelCol); }

        String summary() {
            return pos + " positiv · " + neg + " negativ" + (neutral ? " · " + neu + " neutral" : "") + " · aus " + table
                    + (holdout > 0 ? " · Holdout " + holdout + " %" : "");
        }
    }

    private final File file = new File(System.getProperty("user.home"), ".ctxstudio/sentiment.properties");
    private final Properties p = new Properties();
    private final String prefix;

    SentimentSettings(String schema) {
        prefix = schema == null ? "" : schema.toUpperCase() + ".";
        if (file.isFile()) {
            try (Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException e) {
                SqlLog.warn("Sentiment-Einstellungen nicht lesbar: " + e.getMessage());
            }
        }
    }

    private void save() {
        try {
            File dir = file.getParentFile();
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Ordner " + dir + " fehlt");
            try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
                p.store(w, "CTX Studio – Sentiment");
            }
        } catch (IOException e) {
            SqlLog.warn("Sentiment-Einstellungen nicht speicherbar: " + e.getMessage());
        }
    }

    private String get(String key) { return p.getProperty(prefix + key); }

    private void put(String key, String value) {
        if (value == null) p.remove(prefix + key); else p.setProperty(prefix + key, value);
        save();
    }

    // -------------------------------------------------------------- Labels je Quelle

    LabelSource labels(String index) {
        String v = get("labels." + index);
        if (v == null) return null;
        String[] f = v.split("\\|", -1);
        return f.length == 3 ? new LabelSource(f[0], f[1], f[2]) : null;
    }

    void setLabels(String index, LabelSource l) {
        if (index == null || l == null || !l.complete()) return;
        put("labels." + index, l.table + "|" + l.docCol + "|" + l.labelCol);
    }

    // -------------------------------------------------------------- Trainierte Klassifizierer

    Trained trained(String name) {
        String v = name == null ? null : get("trained." + name);
        if (v == null) return null;
        String[] f = v.split("\\|", -1);
        if (f.length < 11) return null;
        Trained t = new Trained();
        t.index = f[0];
        t.table = f[1];
        t.docCol = f[2];
        t.labelCol = f[3];
        t.holdout = parse(f[4]);
        t.neutral = "1".equals(f[5]);
        t.pref = f[6].isEmpty() ? null : f[6];
        t.created = f[7];
        t.pos = parse(f[8]);
        t.neg = parse(f[9]);
        t.neu = parse(f[10]);
        return t;
    }

    void setTrained(String name, Trained t) {
        put("trained." + name, t.index + "|" + t.table + "|" + t.docCol + "|" + t.labelCol + "|" + t.holdout + "|" + (t.neutral ? "1" : "0")
                + "|" + (t.pref == null ? "" : t.pref) + "|" + t.created + "|" + t.pos + "|" + t.neg + "|" + t.neu);
    }

    void removeTrained(String name) {
        put("trained." + name, null);
    }

    int band() {
        int b = parse(get("band"));
        return b <= 0 && get("band") == null ? 10 : b;
    }

    void setBand(int b) {
        put("band", String.valueOf(b));
    }

    private static int parse(String s) {
        try {
            return s == null ? 0 : Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
