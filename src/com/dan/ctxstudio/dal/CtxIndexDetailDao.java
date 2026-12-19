package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.dal.CtxDashboardDao.SizeInfo;
import com.dan.ctxstudio.model.IndexDetail;
import com.dan.ctxstudio.model.IndexDetail.FragStats;
import com.dan.ctxstudio.model.IndexDetail.Kind;
import com.dan.ctxstudio.model.IndexDetail.Part;
import com.dan.ctxstudio.model.IndexDetail.TokenStat;
import com.dan.ctxstudio.model.IndexDetail.TokenTable;
import com.dan.ctxstudio.model.IndexDetail.TypeStat;
import java.io.StringReader;
import java.sql.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

/**
 * Dashboard, ein Index im Detail (Stufe G2): Kopfdaten, Top-Tokens und Token-Typen direkt aus $I (und $G),
 * Belegung über INDEX_SIZE, Fragmentierung über INDEX_STATS. Nur lesend; blockierend – nur auf dem
 * Worker-Thread aufrufen.
 * <p>
 * An der DB geprüft (G2): Top-Listen, LIKE-Suche und Zählungen je Typ auf dem größten Index (2.695 $I-Zeilen)
 * ≤ 20 ms; INDEX_STATS 10–30 ms, mit list_size 100 rund 100 KB XML. INDEX_STATS gibt es nur für CONTEXT und
 * CONTEXT2 (sonst DRG-11119) und bei Partitionen nur mit Partition (sonst DRG-13102). Ein Fehler stört
 * weitere Aufrufe nicht (Prüfungen 6 und 7); nur einmal kam in einem langen PL/SQL-Block nach vielen Fehlern
 * ein ORA-20000 ohne Text – dafür gibt es hier einen zweiten Versuch.
 */
public final class CtxIndexDetailDao {

    /** Bis zu so vielen $I-Zeilen läuft INDEX_STATS beim Öffnen von selbst, darüber nur über „Messen“. */
    public static final long AUTO_STATS_MAX_ROWS = 100_000;
    /** Länge der Token-Listen in INDEX_STATS. */
    public static final int STATS_LIST_SIZE = 20;

    /** Sortierung der Top-Tokens; SCORE nur für CTXRULE SVM (dort sind FEATURE_COUNT und FEATURE_INFO leer). */
    public enum Metric {
        DOCS("Dokumente"), ROWS("$I-Zeilen"), BYTES("Größe"), SCORE("Gewicht");

        public final String label;

        Metric(String l) { label = l; }

        @Override public String toString() { return label; }
    }

    private final Connection c;

    public CtxIndexDetailDao(CtxSession s) {
        this.c = s.getConnection();
    }

    // ================================================================== Kopfdaten

    public IndexDetail describe(String index) throws SQLException {
        IndexDetail d = new IndexDetail();
        d.name = index;
        Boolean found = Jdbc.single(c, "SELECT * FROM ctx_user_indexes WHERE idx_name = ?", rs -> {
            d.rawType = nvl(Jdbc.opt(rs, "IDX_TYPE"));
            d.owner = Jdbc.opt(rs, "IDX_TABLE_OWNER");
            d.table = Jdbc.opt(rs, "IDX_TABLE");
            d.column = Jdbc.opt(rs, "IDX_TEXT_NAME");
            d.status = nvl(Jdbc.opt(rs, "IDX_STATUS"));
            String dc = Jdbc.opt(rs, "IDX_DOCID_COUNT");
            d.docIds = dc == null ? 0 : Long.parseLong(dc);
            String st = Jdbc.opt(rs, "IDX_SYNC_TYPE");
            String si = Jdbc.opt(rs, "IDX_SYNC_INTERVAL");
            d.sync = st == null || st.isEmpty() ? "MANUAL" : si == null || si.isEmpty() ? st : st + " " + si;
            return Boolean.TRUE;
        }, index);
        if (found == null) throw new SQLException("Index " + index + " nicht gefunden (CTX_USER_INDEXES).");
        d.policy = Jdbc.count(c, "SELECT COUNT(*) FROM user_indexes WHERE index_name = ?", index) == 0;
        for (String[] o : Jdbc.query(c, "SELECT ixo_class, ixo_object FROM ctx_user_index_objects WHERE ixo_index_name = ?",
                rs -> new String[]{rs.getString(1), rs.getString(2)}, index)) {
            if (o[0] != null) d.objects.put(o[0].toUpperCase(Locale.ROOT), o[1]);
        }
        try {
            d.sections.addAll(Jdbc.query(c, "SELECT isc_sec_type, isc_sec_name, isc_sec_tag, isc_sec_datatype "
                    + "FROM ctx_user_index_sections WHERE isc_idx_name = ? ORDER BY 1, 2", rs -> new String[]{
                        rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)}, index));
        } catch (SQLException e) {
            SqlLog.warn("Sektionen von " + index + " nicht lesbar: " + CtxDashboardDao.firstLine(e.getMessage()));
        }
        for (Object[] r : Jdbc.query(c, "SELECT ixp_id, ixp_index_partition_name, ixp_docid_count, ixp_status "
                + "FROM ctx_user_index_partitions WHERE ixp_index_name = ? ORDER BY ixp_id",
                rs -> new Object[]{rs.getInt(1), rs.getString(2), rs.getLong(3), rs.getString(4)}, index)) {
            Part p = new Part();
            p.id = (Integer) r[0];
            p.name = (String) r[1];
            p.docIds = (Long) r[2];
            p.status = (String) r[3];
            d.parts.add(p);
        }
        if (d.isPartitioned()) {
            d.docIds = 0;
            for (Part p : d.parts) d.docIds += p.docIds;
        }
        if (!d.policy) readTables(d);
        return d;
    }

    /** DR$-Tabellen des Index: Token-Tabellen ($I, $G) mit ihren Spalten, $N; dazu die Zeilen je Tabelle. */
    private void readTables(IndexDetail d) throws SQLException {
        String prefix = "DR$" + d.name;
        Map<String, Map<String, String>> cols = new TreeMap<>();
        for (String[] r : Jdbc.query(c, "SELECT table_name, column_name, data_type FROM user_tab_columns "
                + "WHERE SUBSTR(table_name, 1, LENGTH(?)) = ? ORDER BY table_name, column_id",
                rs -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3)}, prefix, prefix)) {
            cols.computeIfAbsent(r[0], k -> new LinkedHashMap<>()).put(r[1], r[2]);
        }
        List<String> counted = new ArrayList<>();
        for (Map.Entry<String, Map<String, String>> e : cols.entrySet()) {
            String t = e.getKey();
            String[] sp = CtxDashboardDao.splitTable(t);
            if (sp == null || !sp[0].equals(d.name)) continue;
            int part = partOf(t);
            if ("N".equals(sp[1])) {
                d.nTables.put(part, t);
                counted.add(t);
            } else if ("I".equals(sp[1]) || "G".equals(sp[1])) {
                TokenTable tt = tokenTable(t, e.getValue());
                if (tt == null) continue;
                tt.part = part;
                tt.suffix = sp[1];
                d.tokenTables.add(tt);
                counted.add(t);
            }
        }
        if (counted.isEmpty()) return;
        // CTXCAT: IDX_DOCID_COUNT führt Oracle nicht nach (bleibt beim Stand des CREATE INDEX) – die Dokumente
        // zählen aus den verschiedenen DR$ROWID im $I (eine Zeile je Token und Dokument)
        Set<String> catTables = new HashSet<>();
        for (TokenTable tt : d.tokenTables) {
            if (tt.kind == Kind.CTXCAT && cols.get(tt.table).containsKey("DR$ROWID")) catTables.add(tt.table);
        }
        StringBuilder sql = new StringBuilder();
        for (String t : counted) {
            if (sql.length() > 0) sql.append(" UNION ALL ");
            sql.append("SELECT ").append(Jdbc.lit(t)).append(", COUNT(*), ")
               .append(catTables.contains(t) ? "COUNT(DISTINCT \"DR$ROWID\")" : "0").append(" FROM ").append(q(t));
        }
        Map<Integer, Long> catDocs = new HashMap<>();
        for (Object[] r : Jdbc.query(c, sql.toString(), rs -> new Object[]{rs.getString(1), rs.getLong(2), rs.getLong(3)})) {
            String t = (String) r[0];
            d.rowsByTable.put(t, (Long) r[1]);
            if (catTables.contains(t)) catDocs.merge(partOf(t), (Long) r[2], Long::sum);
        }
        if (!catDocs.isEmpty()) {
            long sum = 0;
            for (long n : catDocs.values()) sum += n;
            for (Part p : d.parts) {
                Long n = catDocs.get(p.id);
                if (n != null) p.docIds = n;
            }
            d.docIds = sum;
        }
    }

    /** Spalten je Indextyp; null, wenn die Tabelle keine bekannte Token-Spalte hat. */
    static TokenTable tokenTable(String table, Map<String, String> cols) {
        TokenTable t = new TokenTable();
        t.table = table;
        if (cols.containsKey("TOKEN_TEXT")) {
            t.kind = Kind.CONTEXT;
            t.textCol = "token_text";
            t.typeCol = "token_type";
            t.docsExpr = cols.containsKey("TOKEN_COUNT") ? "token_count" : "1";
            t.bytesExpr = lenExpr("token_info", cols.get("TOKEN_INFO"));
        } else if (cols.containsKey("FEATURE_TEXT")) {
            t.kind = Kind.SVM;
            t.textCol = "feature_text";
            t.typeCol = cols.containsKey("FEATURE_TYPE") ? "feature_type" : "0";
            t.docsExpr = cols.containsKey("FEATURE_COUNT") ? "feature_count" : "1";
            t.bytesExpr = lenExpr("feature_info", cols.get("FEATURE_INFO"));
            t.scoreExpr = cols.containsKey("FEATURE_SCORE") ? "feature_score" : "0";
        } else if (cols.containsKey("DR$TOKEN")) {
            t.kind = Kind.CTXCAT;
            t.textCol = "\"DR$TOKEN\"";
            t.typeCol = cols.containsKey("DR$TOKEN_TYPE") ? "\"DR$TOKEN_TYPE\"" : "0";
            t.docsExpr = "1";
            t.bytesExpr = lenExpr("\"DR$TOKEN_INFO\"", cols.get("DR$TOKEN_INFO"));
        } else {
            return null;
        }
        return t;
    }

    private static String lenExpr(String col, String dataType) {
        if (dataType == null) return "0";
        if (dataType.contains("LOB")) return "NVL(dbms_lob.getlength(" + col + "), 0)";
        if (dataType.contains("RAW")) return "NVL(utl_raw.length(" + col + "), 0)";
        return "0";
    }

    /** DR$IDX#0003$I → 3, ohne Partition 0. */
    static int partOf(String table) {
        int hash = table.lastIndexOf('#');
        int dollar = table.lastIndexOf('$');
        if (hash < 0 || dollar < hash) return 0;
        try {
            return Integer.parseInt(table.substring(hash + 1, dollar));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ================================================================== Tokens aus $I

    /** Alle Token-Tabellen des Bereichs als eine Abfrage mit den Spalten t, ty, d, b, s. */
    private static String union(List<TokenTable> tables) {
        StringBuilder b = new StringBuilder();
        for (TokenTable t : tables) {
            if (b.length() > 0) b.append(" UNION ALL ");
            b.append("SELECT ").append(t.textCol).append(" t, ").append(t.typeCol).append(" ty, ").append(t.docsExpr)
             .append(" d, ").append(t.bytesExpr).append(" b, ").append(t.scoreExpr).append(" s FROM ").append(q(t.table));
        }
        return b.toString();
    }

    /** Kennzahlen je Token-Typ; verschiedene Tokens je Partition gezählt ($I und $G zusammen). */
    public List<TypeStat> types(IndexDetail d, Part p) throws SQLException {
        Map<Integer, List<TokenTable>> byPart = new TreeMap<>();
        for (TokenTable t : d.tables(p)) byPart.computeIfAbsent(t.part, k -> new ArrayList<>()).add(t);
        if (byPart.isEmpty()) return new ArrayList<>();
        StringBuilder inner = new StringBuilder();
        for (List<TokenTable> l : byPart.values()) {
            if (inner.length() > 0) inner.append(" UNION ALL ");
            inner.append("SELECT ty, COUNT(DISTINCT t) tok, COUNT(*) r, SUM(b) b FROM (").append(union(l)).append(") GROUP BY ty");
        }
        String sql = "SELECT ty, SUM(tok), SUM(r), SUM(b) FROM (" + inner + ") GROUP BY ty ORDER BY ty";
        return Jdbc.query(c, sql, rs -> {
            TypeStat s = new TypeStat();
            s.type = rs.getInt(1);
            s.tokens = rs.getLong(2);
            s.rows = rs.getLong(3);
            s.bytes = rs.getLong(4);
            return s;
        });
    }

    /**
     * Die {@code n} größten Tokens nach {@code m}; {@code type} null = alle Typen. {@code search} ohne
     * Platzhalter sucht nach dem Anfang, mit % oder _ als Muster – wie eingegeben und in Großbuchstaben.
     */
    public List<TokenStat> top(IndexDetail d, Part p, Metric m, Integer type, int n, String search) throws SQLException {
        List<TokenTable> tables = d.tables(p);
        if (tables.isEmpty()) return new ArrayList<>();
        List<Object> binds = new ArrayList<>();
        StringBuilder where = new StringBuilder();
        if (type != null) {
            where.append(" WHERE ty = ?");
            binds.add(type);
        }
        String s = search == null ? "" : search.trim();
        if (!s.isEmpty()) {
            String pat = s.contains("%") || s.contains("_") ? s : s + "%";
            where.append(where.length() == 0 ? " WHERE" : " AND").append(" (t LIKE ? OR t LIKE ?)");
            binds.add(pat);
            binds.add(pat.toUpperCase(Locale.ROOT));
        }
        String order = m == Metric.ROWS ? "4 DESC, 3 DESC" : m == Metric.BYTES ? "5 DESC, 3 DESC" : m == Metric.SCORE ? "6 DESC" : "3 DESC";
        String sql = "SELECT t, ty, SUM(d), COUNT(*), SUM(b), MAX(s) FROM (" + union(tables) + ")" + where
                + " GROUP BY t, ty ORDER BY " + order + ", t FETCH FIRST ? ROWS ONLY";
        binds.add(Math.max(1, n));
        return Jdbc.query(c, sql, rs -> {
            TokenStat t = new TokenStat();
            t.text = rs.getString(1);
            t.type = rs.getInt(2);
            t.docs = rs.getLong(3);
            t.rows = rs.getLong(4);
            t.bytes = rs.getLong(5);
            t.score = rs.getDouble(6);
            return t;
        }, binds.toArray());
    }

    // ================================================================== Belegung

    /** INDEX_SIZE für den Index oder eine Partition. */
    public SizeInfo size(IndexDetail d, Part p) {
        SizeInfo s;
        try {
            String xml = p == null
                    ? Jdbc.clobQuery(c, "SELECT ctx_report.index_size(?, NULL, 'XML') FROM dual", d.name)
                    : Jdbc.clobQuery(c, "SELECT ctx_report.index_size(?, ?, 'XML') FROM dual", d.name, p.name);
            s = CtxDashboardDao.parseSize(xml);
        } catch (SQLException e) {
            s = new SizeInfo();
            s.error = CtxDashboardDao.firstLine(e.getMessage());
        }
        return s;
    }

    // ================================================================== INDEX_STATS

    /**
     * CTX_REPORT.INDEX_STATS als XML für den Index oder eine Partition. Kommt ein ORA-20000 ohne DRG-Text,
     * folgt ein zweiter Versuch in einem neuen Aufruf.
     */
    public FragStats stats(IndexDetail d, Part p) throws SQLException {
        long t0 = System.currentTimeMillis();
        String xml;
        try {
            xml = runStats(d.name, p);
        } catch (SQLException e) {
            if (!emptyCtxError(e)) throw e;
            SqlLog.warn("INDEX_STATS " + d.name + ": Oracle-Text-Fehler ohne Text – zweiter Versuch");
            try {
                xml = runStats(d.name, p);
            } catch (SQLException e2) {
                if (!emptyCtxError(e2)) throw e2;
                throw new SQLException("Oracle Text meldet einen Fehler ohne Text (ORA-20000). Meist hilft es, "
                        + "die Verbindung zu trennen und neu zu verbinden.", e2);
            }
        }
        FragStats f = parseStats(xml);
        f.ms = System.currentTimeMillis() - t0;
        f.at = System.currentTimeMillis();
        f.part = p == null ? null : p.name;
        return f;
    }

    private String runStats(String index, Part p) throws SQLException {
        String block = "DECLARE r CLOB; BEGIN ctx_report.index_stats(index_name => ?, report => r"
                + (p == null ? "" : ", part_name => ?") + ", list_size => " + STATS_LIST_SIZE
                + ", report_format => 'XML'); ? := r; END;";
        SqlLog.query("ctx_report.index_stats(" + Jdbc.lit(index) + (p == null ? "" : ", part_name => " + Jdbc.lit(p.name))
                + ", list_size => " + STATS_LIST_SIZE + ", report_format => 'XML')");
        try (CallableStatement cs = c.prepareCall(block)) {
            int i = 1;
            cs.setString(i++, index);
            if (p != null) cs.setString(i++, p.name);
            cs.registerOutParameter(i, Types.CLOB);
            cs.execute();
            Clob cl = cs.getClob(i);
            try {
                return Jdbc.clobToString(cl);
            } finally {
                if (cl != null) {
                    try {
                        cl.free();
                    } catch (SQLException ignored) {
                        // temporärer LOB – Oracle räumt ihn mit dem Aufruf ohnehin ab
                    }
                }
            }
        }
    }

    static boolean emptyCtxError(SQLException e) {
        String m = e.getMessage();
        return m != null && m.contains("ORA-20000") && !m.contains("DRG-");
    }

    /**
     * Liest STAT_INDEX_STATS, „unique tokens“ aus STAT_TOKEN_STATS und STAT_FRAG_STATS samt der Liste
     * „most fragmented tokens“. Die Fragmentierung wird aus „$I rows“ und „estimated $I rows if optimal“
     * gerechnet (so auch Oracle: 1 − 47/58 = 19 %); die Prozentangabe des Berichts dient als Ersatz.
     */
    static FragStats parseStats(String xml) throws SQLException {
        FragStats f = new FragStats();
        if (xml == null || xml.trim().isEmpty()) throw new SQLException("INDEX_STATS lieferte einen leeren Bericht.");
        Document doc;
        try {
            DocumentBuilderFactory fac = DocumentBuilderFactory.newInstance();
            fac.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            fac.setExpandEntityReferences(false);
            javax.xml.parsers.DocumentBuilder b = fac.newDocumentBuilder();
            b.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());
            doc = b.parse(new InputSource(new StringReader(xml)));
        } catch (Exception e) {
            throw new SQLException("INDEX_STATS-Bericht nicht lesbar: " + e.getMessage(), e);
        }
        Element is = first(doc.getDocumentElement(), "STAT_INDEX_STATS");
        if (is != null) {
            f.indexedDocs = num(stat(is, "indexed documents"));
            f.allocatedDocids = num(stat(is, "allocated docids"));
            f.iRows = num(stat(is, "$I rows"));
        }
        Element ts = first(doc.getDocumentElement(), "STAT_TOKEN_STATS");
        if (ts != null) f.uniqueTokens = num(stat(ts, "unique tokens"));
        Element fs = first(doc.getDocumentElement(), "STAT_FRAG_STATS");
        if (fs != null) {
            f.iDataSize = num(stat(fs, "total size of $I data"));
            long rows = num(stat(fs, "$I rows"));
            if (rows >= 0) f.iRows = rows;
            f.optimalRows = num(stat(fs, "estimated $I rows if optimal"));
            f.garbageDocids = num(stat(fs, "garbage docids"));
            f.garbageSize = num(stat(fs, "estimated garbage size"));
            if (f.iRows > 0 && f.optimalRows >= 0) {
                f.rowFrag = Math.max(0, Math.min(1, 1 - (double) f.optimalRows / f.iRows));
            } else {
                double pct = dbl(stat(fs, "estimated row fragmentation"));
                if (pct >= 0) f.rowFrag = Math.min(1, pct / 100);
            }
            for (Node n = fs.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (!(n instanceof Element) || !"STAT_TOKEN_LIST".equals(n.getNodeName())) continue;
                if (!"most fragmented tokens".equals(((Element) n).getAttribute("NAME"))) continue;
                for (Node k = n.getFirstChild(); k != null; k = k.getNextSibling()) {
                    if (!(k instanceof Element) || !"STAT_TOKEN".equals(k.getNodeName())) continue;
                    TokenStat t = new TokenStat();
                    t.text = text((Element) k, "STAT_TOKEN_TEXT");
                    t.type = typeNo(text((Element) k, "STAT_TOKEN_TYPE"));
                    double pct = dbl(text((Element) k, "STAT_TOKEN_STATISTIC"));
                    t.frag = pct < 0 ? -1 : Math.min(1, pct / 100);
                    if (t.text != null) f.mostFragmented.add(t);
                }
            }
        }
        return f;
    }

    private static Element first(Element root, String tag) {
        org.w3c.dom.NodeList l = root.getElementsByTagName(tag);
        return l.getLength() == 0 ? null : (Element) l.item(0);
    }

    /** Wert des ersten direkten STAT_STATISTIC mit diesem NAME. */
    private static String stat(Element parent, String name) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && "STAT_STATISTIC".equals(n.getNodeName()) && name.equals(((Element) n).getAttribute("NAME"))) {
                return n.getTextContent();
            }
        }
        return null;
    }

    private static String text(Element e, String tag) {
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && tag.equals(n.getNodeName())) return n.getTextContent().trim();
        }
        return null;
    }

    /** Zahlen im Bericht in englischer Schreibweise: Komma trennt Tausender, Punkt Dezimalstellen („16,708 (16.32 KB)“). */
    private static final Pattern NUM = Pattern.compile("-?\\d[\\d,]*(?:\\.\\d+)?");

    static double dbl(String s) {
        if (s == null) return -1;
        Matcher m = NUM.matcher(s);
        if (!m.find()) return -1;
        try {
            return Double.parseDouble(m.group().replace(",", ""));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static long num(String s) {
        double v = dbl(s);
        return v < 0 ? -1 : Math.round(v);
    }

    /** „0:TEXT“ → 0. */
    static int typeNo(String s) {
        if (s == null) return 0;
        int colon = s.indexOf(':');
        try {
            return Integer.parseInt((colon < 0 ? s : s.substring(0, colon)).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ================================================================== Hilfen

    private static String q(String table) {
        return "\"" + table.replace("\"", "") + "\"";
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }
}
