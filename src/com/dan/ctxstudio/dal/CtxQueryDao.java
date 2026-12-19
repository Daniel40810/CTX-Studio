package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.QueryHit;
import java.sql.*;
import java.util.*;

/** Abfragen: CONTAINS, COUNT_HITS, CTX_DOC.SNIPPET/MARKUP, CTX_QUERY.EXPLAIN. */
public class CtxQueryDao {

    public static final String EXPLAIN_TABLE = "CTXS_EXPLAIN";
    private final Connection c;

    public CtxQueryDao(CtxSession s) {
        this.c = s.getConnection();
    }

    /**
     * Führt eine CONTAINS-Abfrage aus.
     *
     * @param keyColumn optionale Anzeigespalte (z. B. ID oder Titel), darf null sein
     * @param withSnippet CTX_DOC.SNIPPET je Treffer berechnen (Oracle 11g+)
     */
    public List<QueryHit> contains(String table, String column, String dataType, String keyColumn, String index,
                                   String query, int maxRows, boolean withSnippet) throws SQLException {
        String col = q(column);
        String preview;
        String dt = dataType == null ? "" : dataType.toUpperCase();
        if (dt.equals("CLOB") || dt.equals("NCLOB")) preview = "DBMS_LOB.SUBSTR(" + col + ", 300, 1)";
        else if (dt.contains("CHAR")) preview = "SUBSTR(" + col + ", 1, 300)";
        else preview = "NULL";
        String key = keyColumn == null || keyColumn.isEmpty() ? "NULL" : "TO_CHAR(" + q(keyColumn) + ")";
        String snip = withSnippet ? "ctx_doc.snippet(" + Jdbc.lit(index) + ", ROWID, ?)" : "NULL";
        String sql = "SELECT * FROM (SELECT SCORE(1) AS sc, ROWIDTOCHAR(ROWID) AS rid, " + key + " AS k, " + preview + " AS pv, "
                + snip + " AS sn FROM " + q(table) + " WHERE CONTAINS(" + col + ", ?, 1) > 0 ORDER BY SCORE(1) DESC) "
                + "WHERE ROWNUM <= " + Math.max(1, maxRows);
        SqlLog.sql(sql.replace("?", Jdbc.lit(query)));
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            int i = 1;
            if (withSnippet) ps.setString(i++, query);
            ps.setString(i, query);
            List<QueryHit> hits = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    QueryHit h = new QueryHit();
                    h.score = rs.getInt(1);
                    h.rowid = rs.getString(2);
                    h.key = rs.getString(3);
                    h.preview = rs.getString(4);
                    h.snippet = rs.getString(5);
                    hits.add(h);
                }
            }
            return hits;
        }
    }

    /** CATSEARCH für CTXCAT-Indizes. */
    public List<QueryHit> catsearch(String table, String column, String keyColumn, String query, String structured, int maxRows) throws SQLException {
        String key = keyColumn == null || keyColumn.isEmpty() ? "NULL" : "TO_CHAR(" + q(keyColumn) + ")";
        String sql = "SELECT * FROM (SELECT ROWIDTOCHAR(ROWID), " + key + ", SUBSTR(" + q(column) + ", 1, 300) FROM " + q(table)
                + " WHERE CATSEARCH(" + q(column) + ", ?, ?) > 0) WHERE ROWNUM <= " + Math.max(1, maxRows);
        return Jdbc.query(c, sql, rs -> {
            QueryHit h = new QueryHit();
            h.score = 100;
            h.rowid = rs.getString(1);
            h.key = rs.getString(2);
            h.preview = rs.getString(3);
            return h;
        }, query, structured == null || structured.trim().isEmpty() ? null : structured);
    }

    /** COUNT_HITS hat einen BOOLEAN-Parameter (EXACT) – aus SQL heraus nicht aufrufbar, daher PL/SQL-Block. */
    public long countHits(String index, String query) throws SQLException {
        String block = "BEGIN ? := ctx_query.count_hits(index_name => ?, text_query => ?, exact => TRUE); END;";
        SqlLog.query("ctx_query.count_hits(" + Jdbc.lit(index) + ", " + Jdbc.lit(query) + ", exact => TRUE)");
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.registerOutParameter(1, Types.NUMERIC);
            cs.setString(2, index);
            cs.setString(3, query);
            cs.execute();
            return cs.getLong(1);
        }
    }

    /** Hervorgehobenes HTML-Dokument via CTX_DOC.MARKUP (In-Memory-CLOB). */
    public String markup(String index, String rowid, String query) throws SQLException {
        String block = "DECLARE r CLOB; BEGIN ctx_doc.set_key_type('ROWID'); "
                + "ctx_doc.markup(index_name => ?, textkey => ?, text_query => ?, restab => r, plaintext => FALSE, "
                + "starttag => '<span class=\"hit\">', endtag => '</span>'); ? := r; END;";
        SqlLog.query("ctx_doc.markup(" + Jdbc.lit(index) + ", " + Jdbc.lit(rowid) + ", " + Jdbc.lit(query) + ")");
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.setString(1, index);
            cs.setString(2, rowid);
            cs.setString(3, query);
            cs.registerOutParameter(4, Types.CLOB);
            cs.execute();
            return Jdbc.clobToString(cs.getClob(4));
        }
    }

    public boolean explainTableExists() throws SQLException {
        return Jdbc.count(c, "SELECT COUNT(*) FROM user_tables WHERE table_name = ?", EXPLAIN_TABLE) > 0;
    }

    public void createExplainTable() throws SQLException {
        Jdbc.plsql(c, "CREATE TABLE " + EXPLAIN_TABLE + " (explain_id VARCHAR2(30), id NUMBER, parent_id NUMBER, "
                + "operation VARCHAR2(30), options VARCHAR2(30), object_name VARCHAR2(80), position NUMBER, cardinality NUMBER)");
    }

    /**
     * CTX_QUERY.EXPLAIN. Liefert Zeilen {id, parent_id, operation, options, object_name, position, cardinality}
     * in Baum-Reihenfolge (CONNECT BY).
     */
    public List<Object[]> explain(String index, String query) throws SQLException {
        String id = "CTXS" + (System.currentTimeMillis() % 100000000L);
        Jdbc.execute(c, "DELETE FROM " + EXPLAIN_TABLE + " WHERE explain_id LIKE 'CTXS%'");
        Jdbc.plsql(c, "BEGIN ctx_query.explain(index_name => " + Jdbc.lit(index) + ", text_query => " + Jdbc.lit(query)
                + ", explain_table => " + Jdbc.lit(EXPLAIN_TABLE) + ", sharelevel => 0, explain_id => " + Jdbc.lit(id) + "); END;");
        return Jdbc.query(c, "SELECT id, parent_id, operation, options, object_name, position, cardinality, LEVEL FROM " + EXPLAIN_TABLE
                + " WHERE explain_id = ? START WITH parent_id = 0 CONNECT BY PRIOR id = parent_id AND explain_id = ? "
                + "ORDER SIBLINGS BY position", rs -> new Object[]{rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
                    rs.getString(5), rs.getLong(6), rs.getObject(7), rs.getInt(8)}, id, id);
    }

    private static String q(String ident) {
        return com.dan.ctxstudio.model.IndexSpec.ident(ident);
    }
}
