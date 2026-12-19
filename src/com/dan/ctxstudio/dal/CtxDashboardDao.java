package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.CtxIndexError;
import com.dan.ctxstudio.model.CtxIndexInfo;
import com.dan.ctxstudio.model.IndexHealth;
import java.io.StringReader;
import java.sql.*;
import java.util.*;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Dashboard (Stufe G1): Zustand aller Indizes mit billigen Abfragen, Belegung über CTX_REPORT.INDEX_SIZE,
 * Fehler je Tag. Blockierend – nur auf dem Worker-Thread aufrufen.
 * <p>
 * An der DB geprüft (G0, 21.3): Die Belegung je Index über USER_SEGMENTS mit Unterabfragen kostete 7,3 s für
 * 24 Indizes, INDEX_SIZE je Index zusammen 0,47 s – mit Partitionen und gleicher Summe wie USER_SEGMENTS.
 * $I, $N und Fehler zu zählen kostet praktisch nichts.
 */
public final class CtxDashboardDao {

    /** Zeitraum der Fehler, die die Ampel rot machen. */
    public static final int RECENT_DAYS = 7;

    /** Belegung eines Index aus INDEX_SIZE. */
    public static final class SizeInfo {
        public long total;
        public final long[] parts = new long[IndexHealth.SIZE_PARTS.length];
        public int objects;
        public String error;
    }

    /** Fehler eines Index an einem Tag. */
    public static final class TrendPoint {
        public java.sql.Date day;
        public String index;
        public long count;
    }

    private final Connection c;

    public CtxDashboardDao(CtxSession s) {
        this.c = s.getConnection();
    }

    // ================================================================== Übersicht

    public List<IndexHealth> overview() throws SQLException {
        List<CtxIndexInfo> base = new CtxIndexDao(c).listIndexes();
        Map<String, String[]> extra = extraColumns();
        Map<String, Long> recent = new HashMap<>();
        for (Object[] r : Jdbc.query(c, "SELECT err_index_name, COUNT(*) FROM ctx_user_index_errors "
                + "WHERE err_timestamp >= SYSDATE - " + RECENT_DAYS + " GROUP BY err_index_name",
                rs -> new Object[]{rs.getString(1), rs.getLong(2)})) {
            recent.put((String) r[0], (Long) r[1]);
        }
        Map<String, Map<String, List<String>>> tables = drTables();
        List<IndexHealth> out = new ArrayList<>();
        Map<String, IndexHealth> byName = new HashMap<>();
        for (CtxIndexInfo i : base) {
            IndexHealth h = new IndexHealth();
            h.name = i.name;
            h.policy = i.policy;
            h.status = i.displayStatus();
            h.statusOk = i.policy || statusOk(i);
            h.docIds = i.docCount;
            h.partitions = i.partitions;
            h.pending = i.pending;
            h.errors = i.errors;
            Long rc = recent.get(i.name);
            h.errorsRecent = rc == null ? 0 : rc;
            h.sync = i.policy ? "" : i.syncDisplay();
            String[] x = extra.get(i.name);
            if (x != null) {
                h.rawType = x[0] == null ? i.type.name() : x[0];
                h.autoOptimize = autoOpt(x[1], x[2]);
                h.queryStats = "YES".equalsIgnoreCase(x[3]);
            } else {
                h.rawType = i.type.name();
            }
            if (h.policy) h.sizeBytes = -2;
            out.add(h);
            byName.put(h.name, h);
        }
        countTokens(byName, tables);
        return out;
    }

    private static boolean statusOk(CtxIndexInfo i) {
        if (i.domainStatus != null && !"VALID".equalsIgnoreCase(i.domainStatus)) return false;
        String s = i.status == null ? "" : i.status.toUpperCase(Locale.ROOT);
        return !(s.contains("FAIL") || s.contains("ERR") || s.contains("INVALID") || s.contains("UNUSABLE"));
    }

    private static String autoOpt(String type, String interval) {
        if (type == null || type.isEmpty() || "MANUAL".equalsIgnoreCase(type)) return "";
        return interval == null || interval.isEmpty() ? type : type + " " + interval;
    }

    /** IDX_TYPE (CONTEXT2 bleibt CONTEXT2), automatisches Optimieren, Query-Statistik. */
    private Map<String, String[]> extraColumns() {
        Map<String, String[]> m = new HashMap<>();
        try {
            for (String[] r : Jdbc.query(c, "SELECT idx_name, idx_type, idx_auto_opt_type, idx_auto_opt_interval, "
                    + "idx_query_stats_enabled FROM ctx_user_indexes", rs -> new String[]{
                        rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)})) {
                m.put(r[0], new String[]{r[1], r[2], r[3], r[4]});
            }
        } catch (SQLException e) {
            // ältere Versionen ohne IDX_AUTO_OPT_* / IDX_QUERY_STATS_ENABLED
            try {
                for (String[] r : Jdbc.query(c, "SELECT idx_name, idx_type FROM ctx_user_indexes",
                        rs -> new String[]{rs.getString(1), rs.getString(2)})) {
                    m.put(r[0], new String[]{r[1], null, null, null});
                }
            } catch (SQLException e2) {
                SqlLog.warn("Dashboard: IDX_TYPE nicht lesbar: " + e2.getMessage());
            }
        }
        return m;
    }

    /**
     * Alle DR$-Tabellen nach Index und Endung: DR$IDX$I, bei lokal partitionierten DR$IDX#0001$I.
     * Liefert Index → Endung → Tabellen.
     */
    private Map<String, Map<String, List<String>>> drTables() throws SQLException {
        Map<String, Map<String, List<String>>> m = new HashMap<>();
        for (String t : Jdbc.query(c, "SELECT table_name FROM user_tables WHERE table_name LIKE 'DR$%' ORDER BY table_name",
                rs -> rs.getString(1))) {
            String[] p = splitTable(t);
            if (p == null) continue;
            m.computeIfAbsent(p[0], k -> new HashMap<>()).computeIfAbsent(p[1], k -> new ArrayList<>()).add(t);
        }
        return m;
    }

    /** DR$IDX$I → {IDX, I}; DR$IDX#0001$I → {IDX, I}; sonst null. */
    static String[] splitTable(String t) {
        if (!t.startsWith("DR$")) return null;
        int last = t.lastIndexOf('$');
        if (last <= 3 || last == t.length() - 1) return null;
        String mid = t.substring(3, last);
        String suffix = t.substring(last + 1);
        int hash = mid.lastIndexOf('#');
        if (hash > 0 && mid.substring(hash + 1).matches("\\d+")) mid = mid.substring(0, hash);
        return new String[]{mid, suffix};
    }

    /**
     * $I/$G-Zeilen, Tokens und $N-Zeilen aller Indizes in einer Sammelabfrage. CTXCAT-Indizes haben ein $I
     * ohne TOKEN_TEXT (eine Zeile je Token und Dokument) – dort nur Zeilen, keine Tokens und keine Fragmentierung.
     * Ihre Dokumente liefert schon {@link CtxIndexDao#listIndexes()} (aus DR$ROWID statt IDX_DOCID_COUNT).
     */
    private void countTokens(Map<String, IndexHealth> byName, Map<String, Map<String, List<String>>> tables) throws SQLException {
        Set<String> withTokenText = new HashSet<>(Jdbc.query(c, "SELECT table_name FROM user_tab_columns "
                + "WHERE column_name = 'TOKEN_TEXT' AND table_name LIKE 'DR$%'", rs -> rs.getString(1)));
        List<String[]> parts = new ArrayList<>();   // {index, table, kind, Ausdruck}
        for (IndexHealth h : byName.values()) {
            Map<String, List<String>> t = tables.get(h.name);
            if (h.policy || t == null) continue;
            for (String s : t.getOrDefault("I", Collections.emptyList())) {
                parts.add(withTokenText.contains(s)
                        ? new String[]{h.name, s, "I", "COUNT(*), COUNT(DISTINCT token_text || '|' || token_type)"}
                        : new String[]{h.name, s, "C", "COUNT(*), 0"});
            }
            for (String s : t.getOrDefault("G", Collections.emptyList())) parts.add(new String[]{h.name, s, "G", "COUNT(*), 0"});
            for (String s : t.getOrDefault("N", Collections.emptyList())) parts.add(new String[]{h.name, s, "N", "COUNT(*), 0"});
        }
        for (Map.Entry<String, long[]> e : sumUp(parts).entrySet()) {
            IndexHealth h = byName.get(e.getKey());
            long[] v = e.getValue();   // {Zeilen $I/$G, Tokens, Zeilen $G, Zeilen $N, $I ohne Tokens?, $I gesehen?, $N gesehen?}
            if (v[5] > 0) {
                h.iRows = v[0];
                h.tokens = v[4] > 0 ? -1 : v[1];
                h.stagedRows = v[2];
            }
            if (v[6] > 0) h.garbage = v[3];
        }
    }

    /** Zählt über viele Tabellen mit einer UNION-ALL-Abfrage; scheitert sie, Tabelle für Tabelle. */
    private Map<String, long[]> sumUp(List<String[]> parts) {
        Map<String, long[]> m = new HashMap<>();
        if (parts.isEmpty()) return m;
        StringBuilder sql = new StringBuilder();
        for (String[] p : parts) {
            if (sql.length() > 0) sql.append(" UNION ALL ");
            sql.append("SELECT ").append(Jdbc.lit(p[0])).append(", ").append(Jdbc.lit(p[2])).append(", ").append(p[3])
               .append(" FROM \"").append(p[1].replace("\"", "")).append('"');
        }
        try {
            for (Object[] r : Jdbc.query(c, sql.toString(), rs -> new Object[]{rs.getString(1), rs.getString(2), rs.getLong(3), rs.getLong(4)})) {
                add(m, (String) r[0], (String) r[1], (Long) r[2], (Long) r[3]);
            }
        } catch (SQLException e) {
            SqlLog.warn("Dashboard: Sammelabfrage über " + parts.size() + " Tabellen gescheitert (" + firstLine(e.getMessage())
                    + ") – zähle einzeln");
            m.clear();
            for (String[] p : parts) {
                try {
                    Object[] r = Jdbc.single(c, "SELECT " + p[3] + " FROM \"" + p[1].replace("\"", "") + "\"",
                            rs -> new Object[]{rs.getLong(1), rs.getLong(2)});
                    if (r != null) add(m, p[0], p[2], (Long) r[0], (Long) r[1]);
                } catch (SQLException e2) {
                    SqlLog.warn("Dashboard: " + p[1] + " nicht lesbar: " + firstLine(e2.getMessage()));
                }
            }
        }
        return m;
    }

    private static void add(Map<String, long[]> m, String index, String kind, long rows, long second) {
        long[] v = m.computeIfAbsent(index, k -> new long[7]);
        switch (kind) {
            case "I":
                v[0] += rows;
                v[1] += second;   // Tokens je Partition summiert
                v[5] = 1;
                break;
            case "C":
                v[0] += rows;
                v[4] = 1;
                v[5] = 1;
                break;
            case "G":
                // $G zählt als zusätzliche Zeilen, seine Tokens kommen erst beim Zusammenführen hinzu –
                // die Fragmentierung ist so eher etwas zu hoch als zu niedrig
                v[0] += rows;
                v[2] += rows;
                break;
            default:
                v[3] += rows;
                v[6] = 1;
        }
    }

    // ================================================================== Belegung

    /**
     * Belegung aller angegebenen Indizes über CTX_REPORT.INDEX_SIZE (XML), eine Anweisung für alle;
     * {@code each} bekommt jedes Ergebnis sofort (für eine Anzeige, die sich nach und nach füllt).
     */
    public void sizes(List<String> indexes, java.util.function.BiConsumer<String, SizeInfo> each) throws SQLException {
        SqlLog.query("ctx_report.index_size(…, NULL, 'XML') für " + indexes.size() + " Indizes");
        try (PreparedStatement ps = c.prepareStatement("SELECT ctx_report.index_size(?, NULL, 'XML') FROM dual")) {
            for (String ix : indexes) {
                SizeInfo s;
                try {
                    ps.setString(1, ix);
                    try (ResultSet rs = ps.executeQuery()) {
                        s = rs.next() ? parseSize(Jdbc.clob(rs, 1)) : new SizeInfo();
                    }
                } catch (SQLException e) {
                    s = new SizeInfo();
                    s.error = firstLine(e.getMessage());
                }
                each.accept(ix, s);
            }
        }
    }

    static String firstLine(String m) {
        if (m == null) return "";
        int nl = m.indexOf('\n');
        return (nl < 0 ? m : m.substring(0, nl)).trim();
    }

    /**
     * Liest den XML-Bericht von INDEX_SIZE: je SIZE_OBJECT Name, Tabelle und SIZE_BYTES_ALLOCATED.
     * Teile: $X → Token-Index; zu $I (Tabelle, LOB, LOB-Index) → Token-Daten; $K/$R samt $KD/$KR →
     * DocID-Zuordnung; der Rest ($N mit seinem IOT, $U, $B, $C, $Q, $G …) → Verwaltung.
     */
    static SizeInfo parseSize(String xml) {
        SizeInfo s = new SizeInfo();
        if (xml == null || xml.trim().isEmpty()) {
            s.error = "leerer Bericht";
            return s;
        }
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setExpandEntityReferences(false);
            DocumentBuilder b = f.newDocumentBuilder();
            b.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());   // Fehler als Exception, nicht auf stderr
            Document d = b.parse(new InputSource(new StringReader(xml)));
            NodeList objs = d.getElementsByTagName("SIZE_OBJECT");
            long sum = 0;
            for (int i = 0; i < objs.getLength(); i++) {
                Element o = (Element) objs.item(i);
                long bytes = parseLong(child(o, "SIZE_BYTES_ALLOCATED"));
                String obj = stripOwner(child(o, "SIZE_OBJECT_NAME"));
                String tab = stripOwner(child(o, "SIZE_TABLE_NAME"));
                s.parts[part(obj, tab)] += bytes;
                sum += bytes;
                s.objects++;
            }
            // Summe des Berichts steht direkt unter INDEX_SIZE; sonst die eigene
            long total = -1;
            NodeList roots = d.getElementsByTagName("INDEX_SIZE");
            if (roots.getLength() > 0) {
                for (Node n = roots.item(0).getFirstChild(); n != null; n = n.getNextSibling()) {
                    if (n instanceof Element && "SIZE_BYTES_ALLOCATED".equals(n.getNodeName())) total = parseLong(n.getTextContent());
                }
            }
            s.total = total >= 0 ? total : sum;
        } catch (Exception e) {
            s.error = "Bericht nicht lesbar: " + e.getMessage();
        }
        return s;
    }

    static int part(String obj, String tab) {
        String o = suffix(obj);
        if ("X".equals(o)) return 1;
        String t = suffix(tab != null && !tab.isEmpty() ? tab : obj);
        if ("I".equals(t)) return 0;
        if (t != null && (t.equals("K") || t.equals("R") || t.equals("KD") || t.equals("KR"))) return 2;
        if (o != null && (o.equals("KD") || o.equals("KR"))) return 2;
        return 3;
    }

    /** Endung eines DR$-Namens (DR$IDX$KD → KD), sonst null. */
    static String suffix(String name) {
        if (name == null || !name.startsWith("DR$")) return null;
        int last = name.lastIndexOf('$');
        return last <= 3 ? null : name.substring(last + 1);
    }

    private static String stripOwner(String n) {
        if (n == null) return null;
        n = n.replace("\"", "");
        int dot = n.indexOf('.');
        return dot >= 0 ? n.substring(dot + 1) : n;
    }

    private static String child(Element e, String tag) {
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && tag.equals(n.getNodeName())) return n.getTextContent().trim();
        }
        return null;
    }

    private static long parseLong(String s) {
        try {
            return s == null ? 0 : Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ================================================================== Fehler

    /** Fehler je Tag und Index der letzten {@code days} Tage (heute eingeschlossen). */
    public List<TrendPoint> errorTrend(int days) throws SQLException {
        return Jdbc.query(c, "SELECT TRUNC(err_timestamp), err_index_name, COUNT(*) FROM ctx_user_index_errors "
                + "WHERE err_timestamp >= TRUNC(SYSDATE) - " + Math.max(0, days - 1)
                + " GROUP BY TRUNC(err_timestamp), err_index_name ORDER BY 1, 2", rs -> {
                    TrendPoint p = new TrendPoint();
                    p.day = rs.getDate(1);
                    p.index = rs.getString(2);
                    p.count = rs.getLong(3);
                    return p;
                });
    }

    /** Fehler eines Tages, neueste zuerst. */
    public List<CtxIndexError> errorsOn(java.sql.Date day) throws SQLException {
        return Jdbc.query(c, "SELECT err_index_name, err_timestamp, err_textkey, err_text FROM ctx_user_index_errors "
                + "WHERE err_timestamp >= ? AND err_timestamp < ? + 1 ORDER BY err_timestamp DESC, err_index_name", rs -> {
                    CtxIndexError e = new CtxIndexError();
                    e.index = rs.getString(1);
                    e.timestamp = rs.getTimestamp(2);
                    e.textKey = rs.getString(3);
                    e.text = rs.getString(4);
                    return e;
                }, day, day);
    }

    /** Heute laut Datenbank (für die Achse des Fehler-Trends). */
    public java.sql.Date today() throws SQLException {
        return Jdbc.single(c, "SELECT TRUNC(SYSDATE) FROM dual", rs -> rs.getDate(1));
    }
}
