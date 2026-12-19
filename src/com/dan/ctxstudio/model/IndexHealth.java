package com.dan.ctxstudio.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Zustand eines Index fürs Dashboard (Stufe G1): Kennzahlen aus CTX_USER_INDEXES, den DR$-Tabellen
 * ($I/$G Tokens, $N gelöschte DocIDs) und CTX_REPORT.INDEX_SIZE.
 * <p>
 * An der DB geprüft (G0): IDX_DOCID_COUNT, INDEX_STATS und $I zählen gelöschte Dokumente bis zum
 * Optimieren mit; $N führt genau diese DocIDs. Die Fragmentierung „$I-Zeilen gegen Tokens“ trifft
 * Oracles Schätzung aus INDEX_STATS (19 % im Testindex) – bei sehr großen Tokens, die auch optimal
 * mehrere Zeilen brauchen, liegt sie darüber.
 */
public class IndexHealth {

    public enum Light { RED, YELLOW, GREEN, NONE }

    /** Schwellen der Ampel (gelb ab). */
    public static final double GARBAGE_WARN = 0.10;
    public static final double FRAG_WARN = 0.20;

    /** Teile der Belegung aus INDEX_SIZE. */
    public static final String[] SIZE_PARTS = {"Token-Daten", "Token-Index", "DocID-Zuordnung", "Verwaltung"};
    public static final String[] SIZE_PARTS_TIP = {
        "$I samt LOB TOKEN_INFO und LOB-Index", "$X (Index auf $I)", "$K, $R, $KD, $KR", "$N, $U, $B, $C, $Q, $G, $S …"};

    public String name;
    /** IDX_TYPE wie in CTX_USER_INDEXES (CONTEXT, CONTEXT2, CTXCAT, CTXRULE). */
    public String rawType = "";
    public boolean policy;
    public String status = "";
    public boolean statusOk = true;
    /** IDX_DOCID_COUNT bzw. Summe der Partitionen – mit gelöschten bis zum Optimieren. */
    public long docIds;
    public int partitions;
    public long pending;
    public long errors;
    /** Fehler der letzten {@code RECENT_DAYS} Tage. */
    public long errorsRecent;
    /** Zeilen in $I (und $G); -1 = keine Token-Tabelle. */
    public long iRows = -1;
    /** verschiedene Tokens (Text + Typ), je Partition summiert; -1 = unbekannt. */
    public long tokens = -1;
    /** davon in $G (CONTEXT2: neue Tokens vor dem Zusammenführen). */
    public long stagedRows;
    /** Zeilen in $N = gelöschte DocIDs bis zum Optimieren; -1 = keine $N-Tabelle. */
    public long garbage = -1;
    public String sync = "";
    public String autoOptimize = "";
    public boolean queryStats;

    /** Belegung: -1 = noch nicht geladen, -2 = nicht verfügbar (sizeError). */
    public long sizeBytes = -1;
    public long[] sizeParts = new long[SIZE_PARTS.length];
    public int sizeObjects;
    public String sizeError;

    public boolean hasTokens() { return iRows >= 0; }

    /** lebende Dokumente (DocIDs ohne gelöschte). */
    public long liveDocs() { return Math.max(0, docIds - Math.max(0, garbage)); }

    public double garbageRatio() {
        return garbage <= 0 || docIds <= 0 ? 0 : Math.min(1, (double) garbage / docIds);
    }

    public double fragRatio() {
        return iRows <= 0 || tokens <= 0 || tokens >= iRows ? 0 : 1 - (double) tokens / iRows;
    }

    public Light light() {
        if (policy) return Light.NONE;
        if (!statusOk || errorsRecent > 0) return Light.RED;
        if (pending > 0 || garbageRatio() >= GARBAGE_WARN || fragRatio() >= FRAG_WARN) return Light.YELLOW;
        return Light.GREEN;
    }

    /** Gründe der Ampel in Worten. */
    public List<String> reasons(int recentDays) {
        List<String> r = new ArrayList<>();
        if (policy) {
            r.add("Policy – keine Indextabellen");
            return r;
        }
        if (!statusOk) r.add("Status " + status);
        if (errorsRecent > 0) r.add(errorsRecent + " Fehler in " + recentDays + " Tagen");
        if (pending > 0) r.add(pending + " ausstehend – Sync");
        if (garbageRatio() >= GARBAGE_WARN) r.add("Garbage " + pct(garbageRatio()) + " – Optimieren");
        if (fragRatio() >= FRAG_WARN) r.add("Fragmentierung " + pct(fragRatio()) + " – Optimieren");
        if (r.isEmpty()) r.add("in Ordnung");
        return r;
    }

    /** Prozent; unter 10 % mit einer Nachkommastelle, damit 9,8 % nicht wie die Schwelle 10 % aussieht. */
    public static String pct(double v) {
        double p = v * 100;
        if (p == 0) return "0 %";
        return String.format(Locale.GERMANY, p < 10 ? "%.1f %%" : "%.0f %%", p);
    }

    /** Bytes als KB oder MB. */
    public static String bytes(long b) {
        if (b < 0) return b == -1 ? "…" : "–";
        if (b < 1024L * 1024) return String.format(Locale.GERMANY, "%,d KB", Math.round(b / 1024.0));
        if (b < 1024L * 1024 * 1024) return String.format(Locale.GERMANY, "%.1f MB", b / 1024.0 / 1024);
        return String.format(Locale.GERMANY, "%.2f GB", b / 1024.0 / 1024 / 1024);
    }
}
