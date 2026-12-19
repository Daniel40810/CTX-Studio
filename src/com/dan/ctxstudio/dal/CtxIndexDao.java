package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.*;
import java.sql.*;
import java.util.*;

/** Index-Verwaltung: CTX_USER_INDEXES, CTX_DDL, CTX_REPORT. Alle Methoden blockierend (Worker-Thread). */
public class CtxIndexDao {

    private final Connection c;

    public CtxIndexDao(CtxSession s) {
        this.c = s.getConnection();
    }

    CtxIndexDao(Connection c) {
        this.c = c;
    }

    public List<CtxIndexInfo> listIndexes() throws SQLException {
        List<CtxIndexInfo> list = Jdbc.query(c,
                "SELECT ci.*, ui.status AS ui_status, ui.domidx_status, ui.domidx_opstatus "
              + "FROM ctx_user_indexes ci LEFT JOIN user_indexes ui ON ui.index_name = ci.idx_name "
              // interne Indizes trainierter Sentiment-Klassifizierer gehören zum Klassifizierer (Modul Textanalyse)
              + "WHERE ci.idx_name " + CtxSentimentDao.NOT_CLASSIFIER_INDEX + " "
              // temporäre Analyse-Policy der Sitzung (Dokumente → Analyse), entfernt beim Trennen
              + "AND ci.idx_name <> '" + CtxAnalysisDao.TEMP_POLICY + "' "
              + "ORDER BY ci.idx_name", rs -> {
                    CtxIndexInfo i = new CtxIndexInfo();
                    i.name = rs.getString("IDX_NAME");
                    i.table = rs.getString("IDX_TABLE");
                    i.column = rs.getString("IDX_TEXT_NAME");
                    i.type = CtxIndexType.parse(Jdbc.opt(rs, "IDX_TYPE"));
                    i.status = Jdbc.opt(rs, "IDX_STATUS");
                    String op = Jdbc.opt(rs, "DOMIDX_OPSTATUS");
                    String ds = Jdbc.opt(rs, "DOMIDX_STATUS");
                    i.domainStatus = op != null && !"VALID".equalsIgnoreCase(op) ? op : ds;
                    String dc = Jdbc.opt(rs, "IDX_DOCID_COUNT");
                    i.docCount = dc == null ? 0 : Long.parseLong(dc);
                    i.syncType = Jdbc.opt(rs, "IDX_SYNC_TYPE");
                    i.syncInterval = Jdbc.opt(rs, "IDX_SYNC_INTERVAL");
                    i.syncMemory = Jdbc.opt(rs, "IDX_SYNC_MEMORY");
                    i.policy = Jdbc.opt(rs, "UI_STATUS") == null; // kein USER_INDEXES-Eintrag → Policy
                    return i;
                });
        Map<String, Long> pend = countMap("SELECT pnd_index_name, COUNT(*) FROM ctx_user_pending GROUP BY pnd_index_name");
        for (Map.Entry<String, Long> e : changeQueueCounts().entrySet()) pend.merge(e.getKey(), e.getValue(), Long::sum);
        Map<String, Long> err = countMap("SELECT err_index_name, COUNT(*) FROM ctx_user_index_errors GROUP BY err_index_name");
        // Lokal partitionierte Indizes: IDX_DOCID_COUNT bleibt 0, die DocIDs stehen je Partition
        Map<String, long[]> parts = new HashMap<>();
        for (Object[] r : Jdbc.query(c, "SELECT ixp_index_name, SUM(ixp_docid_count), COUNT(*) FROM ctx_user_index_partitions "
                + "GROUP BY ixp_index_name", rs -> new Object[]{rs.getString(1), rs.getLong(2), rs.getLong(3)})) {
            parts.put((String) r[0], new long[]{(Long) r[1], (Long) r[2]});
        }
        for (CtxIndexInfo i : list) {
            long[] pt = parts.get(i.name);
            if (pt != null) {
                i.docCount = pt[0];
                i.partitions = (int) pt[1];
            }
            Long p = pend.get(i.name);
            Long e = err.get(i.name);
            i.pending = p == null ? 0 : p;
            i.errors = e == null ? 0 : e;
        }
        catDocCounts(list);
        return list;
    }

    /**
     * CTXCAT: IDX_DOCID_COUNT führt Oracle nicht nach, er bleibt beim Stand des CREATE INDEX (SEEWETTER_CAT_IX:
     * 10 statt 30). Das $I hat eine Zeile je Token und Dokument – die Dokumente zählen aus den verschiedenen
     * DR$ROWID. Scheitert das, bleibt es bei IDX_DOCID_COUNT.
     */
    private void catDocCounts(List<CtxIndexInfo> list) {
        Map<String, CtxIndexInfo> cat = new HashMap<>();
        for (CtxIndexInfo i : list) {
            if (i.type == CtxIndexType.CTXCAT && !i.policy) cat.put("DR$" + i.name + "$I", i);
        }
        if (cat.isEmpty()) return;
        try {
            StringBuilder sql = new StringBuilder();
            for (String t : Jdbc.query(c, "SELECT table_name FROM user_tab_columns WHERE column_name = 'DR$ROWID' "
                    + "AND table_name LIKE 'DR$%$I'", rs -> rs.getString(1))) {
                if (!cat.containsKey(t)) continue;
                if (sql.length() > 0) sql.append(" UNION ALL ");
                sql.append("SELECT ").append(Jdbc.lit(t)).append(", COUNT(DISTINCT \"DR$ROWID\") FROM ")
                   .append(IndexSpec.ident(t));
            }
            if (sql.length() == 0) return;
            for (Object[] r : Jdbc.query(c, sql.toString(), rs -> new Object[]{rs.getString(1), rs.getLong(2)})) {
                cat.get((String) r[0]).docCount = (Long) r[1];
            }
        } catch (SQLException e) {
            SqlLog.warn("CTXCAT-Dokumente aus $I nicht zählbar – bleibt bei IDX_DOCID_COUNT: " + e.getMessage());
        }
    }

    /**
     * Ausstehende Änderungen ab COMPATIBLE 20: Oracle Text führt sie je Index in {@code DR$<index>$C}
     * (bzw. {@code DR$<index>#nnnn$C} je Partition), nicht mehr in CTX_USER_PENDING.
     */
    public Map<String, Long> changeQueueCounts() {
        Map<String, Long> m = new HashMap<>();
        try {
            List<String> tables = changeQueueTables(null);
            if (tables.isEmpty()) return m;
            StringBuilder sql = new StringBuilder();
            for (String t : tables) {
                if (sql.length() > 0) sql.append(" UNION ALL ");
                sql.append("SELECT ").append(Jdbc.lit(indexOfChangeTable(t))).append(", COUNT(DISTINCT dml_rid) FROM ")
                   .append(IndexSpec.ident(t));
            }
            for (Object[] r : Jdbc.query(c, sql.toString(), rs -> new Object[]{rs.getString(1), rs.getLong(2)})) {
                m.merge((String) r[0], (Long) r[1], Long::sum);
            }
        } catch (SQLException e) {
            SqlLog.warn("Änderungs-Warteschlangen (DR$…$C) nicht lesbar: " + e.getMessage());
        }
        return m;
    }

    /** Tabellen DR$…$C mit Spalte DML_RID – für einen Index (oder alle, wenn index null ist). */
    public List<String> changeQueueTables(String index) throws SQLException {
        List<String> all = Jdbc.query(c, "SELECT t.table_name FROM user_tables t WHERE t.table_name LIKE 'DR$%$C' "
                + "AND EXISTS (SELECT 1 FROM user_tab_columns c WHERE c.table_name = t.table_name AND c.column_name = 'DML_RID') "
                + "ORDER BY t.table_name", rs -> rs.getString(1));
        if (index == null) return all;
        List<String> mine = new ArrayList<>();
        for (String t : all) if (index.equals(indexOfChangeTable(t))) mine.add(t);
        return mine;
    }

    static String indexOfChangeTable(String table) {
        String n = table.substring(3, table.length() - 2); // DR$ … $C
        int p = n.lastIndexOf('#');
        return p > 0 ? n.substring(0, p) : n;
    }

    private Map<String, Long> countMap(String sql) throws SQLException {
        Map<String, Long> m = new HashMap<>();
        for (Object[] r : Jdbc.query(c, sql, rs -> new Object[]{rs.getString(1), rs.getLong(2)})) {
            m.put((String) r[0], (Long) r[1]);
        }
        return m;
    }

    public List<CtxIndexError> errors(String index) throws SQLException {
        return Jdbc.query(c, "SELECT err_index_name, err_timestamp, err_textkey, err_text FROM ctx_user_index_errors "
                + "WHERE (? IS NULL OR err_index_name = ?) ORDER BY err_timestamp DESC", rs -> {
                    CtxIndexError e = new CtxIndexError();
                    e.index = rs.getString(1);
                    e.timestamp = rs.getTimestamp(2);
                    e.textKey = rs.getString(3);
                    e.text = rs.getString(4);
                    return e;
                }, index, index);
    }

    /** Objekte (Preferences) des Index: Klasse → Objekt. */
    public List<String[]> indexObjects(String index) throws SQLException {
        return Jdbc.query(c, "SELECT ixo_class, ixo_object FROM ctx_user_index_objects WHERE ixo_index_name = ? ORDER BY ixo_class",
                rs -> new String[]{rs.getString(1), rs.getString(2)}, index);
    }

    /** Attribute der Index-Objekte. */
    public List<String[]> indexValues(String index) throws SQLException {
        return Jdbc.query(c, "SELECT ixv_class, ixv_attribute, ixv_value FROM ctx_user_index_values WHERE ixv_index_name = ? "
                + "ORDER BY ixv_class, ixv_attribute", rs -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3)}, index);
    }

    public String createIndexScript(String index) throws SQLException {
        return Jdbc.clobQuery(c, "SELECT ctx_report.create_index_script(?) FROM dual", index);
    }

    public String describeIndex(String index) throws SQLException {
        return Jdbc.clobQuery(c, "SELECT ctx_report.describe_index(?) FROM dual", index);
    }

    public String createPolicyScript(String policy) throws SQLException {
        try {
            return Jdbc.clobQuery(c, "SELECT ctx_report.create_policy_script(?) FROM dual", policy);
        } catch (SQLException e) {
            if (isEntityPolicyError(e)) return entityPolicyNote(policy, "--");
            throw e;
        }
    }

    public String describePolicy(String policy) throws SQLException {
        try {
            return Jdbc.clobQuery(c, "SELECT ctx_report.describe_policy(?) FROM dual", policy);
        } catch (SQLException e) {
            if (isEntityPolicyError(e)) return entityPolicyNote(policy, "");
            throw e;
        }
    }

    /** DRG-13706: CTX_REPORT unterstützt Entity-Extraction-Policies (CTX_ENTITY) nicht. */
    private static boolean isEntityPolicyError(SQLException e) {
        return e.getMessage() != null && e.getMessage().contains("DRG-13706");
    }

    private static String entityPolicyNote(String policy, String prefix) {
        SqlLog.info(policy + " ist eine Entity-Extraction-Policy – CTX_REPORT liefert dafür keinen Bericht (DRG-13706).");
        String p = prefix.isEmpty() ? "" : prefix + " ";
        return p + policy + " ist eine Entity-Extraction-Policy (CTX_ENTITY).\n"
                + p + "CTX_REPORT unterstützt diesen Policy-Typ nicht (DRG-13706).\n"
                + p + "Objekte und Attribute stehen im Reiter Übersicht.\n";
    }

    /**
     * Belegung aller Segmente des Index laut USER_SEGMENTS: DR$-Tabellen, ihre Indizes (auch IOT)
     * und LOB-Segmente. Unabhängig von CTX_REPORT.INDEX_SIZE.
     */
    public String segmentSummary(String index) throws SQLException {
        String p = "DR$" + index + "$";
        String m = "SUBSTR(%s, 1, LENGTH(?)) = ?";
        String sql = "SELECT s.segment_name, s.segment_type, s.bytes FROM user_segments s WHERE "
                + String.format(m, "s.segment_name")
                + " OR s.segment_name IN (SELECT x.index_name FROM user_indexes x WHERE " + String.format(m, "x.table_name") + ")"
                + " OR s.segment_name IN (SELECT l.segment_name FROM user_lobs l WHERE " + String.format(m, "l.table_name") + ")"
                + " OR s.segment_name IN (SELECT l.index_name FROM user_lobs l WHERE " + String.format(m, "l.table_name") + ")"
                + " ORDER BY s.bytes DESC, s.segment_name";
        List<Object[]> rows = Jdbc.query(c, sql, rs -> new Object[]{rs.getString(1), rs.getString(2), rs.getLong(3)},
                p, p, p, p, p, p, p, p);
        StringBuilder b = new StringBuilder();
        b.append("BELEGUNG LAUT USER_SEGMENTS (unabhängig von CTX_REPORT)\n");
        long sum = 0;
        for (Object[] r : rows) {
            long bytes = (Long) r[2];
            sum += bytes;
            b.append(String.format("  %-32s %-16s %,10d KB%n", r[0], r[1], bytes / 1024));
        }
        b.append(String.format("  Summe: %d Segmente, %,d KB%n%n", rows.size(), sum / 1024));
        return b.toString();
    }

    public String indexSize(String index) throws SQLException {
        return Jdbc.clobQuery(c, "SELECT ctx_report.index_size(?) FROM dual", index);
    }

    /** CTX_REPORT.INDEX_STATS — kann bei großen Indizes lange laufen. */
    public String indexStats(String index) throws SQLException {
        String block = "DECLARE r CLOB; BEGIN ctx_report.index_stats(index_name => ?, report => r); ? := r; END;";
        SqlLog.query("ctx_report.index_stats(" + Jdbc.lit(index) + ")");
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.setString(1, index);
            cs.registerOutParameter(2, Types.CLOB);
            cs.execute();
            return Jdbc.clobToString(cs.getClob(2));
        }
    }

    /**
     * Fragmentierung aus der $I-Tabelle: Zeilen vs. eindeutige Tokens.
     * Liefert {rows, distinctTokens}. Kann bei sehr großen Indizes dauern.
     */
    public long[] fragmentation(String index) throws SQLException {
        String tab = "\"DR$" + index.replace("\"", "") + "$I\"";
        Long[] r = Jdbc.single(c, "SELECT COUNT(*), COUNT(DISTINCT token_text || '|' || token_type) FROM " + tab,
                rs -> new Long[]{rs.getLong(1), rs.getLong(2)});
        return r == null ? new long[]{0, 0} : new long[]{r[0], r[1]};
    }

    public void sync(String index, String memory, int parallel) throws SQLException {
        StringBuilder b = new StringBuilder("BEGIN ctx_ddl.sync_index(idx_name => ").append(Jdbc.lit(index));
        if (memory != null && !memory.trim().isEmpty()) b.append(", memory => ").append(Jdbc.lit(memory.trim()));
        if (parallel > 1) b.append(", parallel_degree => ").append(parallel);
        b.append("); END;");
        Jdbc.plsql(c, b.toString());
    }

    public void optimize(String index, OptimizeMode mode, Integer maxTimeMin, String token, Integer tokenType) throws SQLException {
        StringBuilder b = new StringBuilder("BEGIN ctx_ddl.optimize_index(idx_name => ").append(Jdbc.lit(index))
                .append(", optlevel => ").append(Jdbc.lit(mode.name()));
        if (maxTimeMin != null && maxTimeMin > 0 && mode == OptimizeMode.FULL) b.append(", maxtime => ").append(maxTimeMin);
        if (mode == OptimizeMode.TOKEN && token != null) b.append(", token => ").append(Jdbc.lit(token));
        if ((mode == OptimizeMode.TOKEN || mode == OptimizeMode.TOKEN_TYPE) && tokenType != null) b.append(", token_type => ").append(tokenType);
        b.append("); END;");
        Jdbc.plsql(c, b.toString());
    }

    public void rebuild(String index, String params) throws SQLException {
        String sql = "ALTER INDEX " + IndexSpec.ident(index) + " REBUILD"
                + (params != null && !params.trim().isEmpty() ? " PARAMETERS (" + Jdbc.lit(params.trim()) + ")" : "");
        Jdbc.plsql(c, sql);
    }

    public void drop(String index, boolean force) throws SQLException {
        Jdbc.plsql(c, "DROP INDEX " + IndexSpec.ident(index) + (force ? " FORCE" : ""));
    }

    public void create(String ddl) throws SQLException {
        Jdbc.plsql(c, ddl);
    }
}
