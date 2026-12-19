package com.dan.ctxstudio.dal;

import java.io.Reader;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** Schlanke JDBC-Helfer mit Logging. */
public final class Jdbc {

    public interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private Jdbc() { }

    public static <T> List<T> query(Connection c, String sql, RowMapper<T> m, Object... params) throws SQLException {
        SqlLog.sql(sql);
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> out = new ArrayList<>();
                while (rs.next()) out.add(m.map(rs));
                return out;
            }
        }
    }

    public static <T> T single(Connection c, String sql, RowMapper<T> m, Object... params) throws SQLException {
        List<T> l = query(c, sql, m, params);
        return l.isEmpty() ? null : l.get(0);
    }

    public static long count(Connection c, String sql, Object... params) throws SQLException {
        Long v = single(c, sql, rs -> rs.getLong(1), params);
        return v == null ? 0 : v;
    }

    public static String clobQuery(Connection c, String sql, Object... params) throws SQLException {
        return single(c, sql, rs -> clob(rs, 1), params);
    }

    public static int execute(Connection c, String sql, Object... params) throws SQLException {
        SqlLog.sql(sql);
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            ps.execute();
            return ps.getUpdateCount();
        }
    }

    /** Führt einen PL/SQL-Block aus (für Log/Script mit eingesetzten Literalen). */
    public static void plsql(Connection c, String block) throws SQLException {
        SqlLog.sql(block);
        try (Statement st = c.createStatement()) {
            st.execute(block);
        }
    }

    static void bind(PreparedStatement ps, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            if (params[i] == null) ps.setNull(i + 1, Types.VARCHAR);
            else ps.setObject(i + 1, params[i]);
        }
    }

    public static String clob(ResultSet rs, int col) throws SQLException {
        Clob cl = rs.getClob(col);
        return clobToString(cl);
    }

    public static String clobToString(Clob cl) throws SQLException {
        if (cl == null) return null;
        StringBuilder sb = new StringBuilder();
        try (Reader r = cl.getCharacterStream()) {
            char[] buf = new char[8192];
            int n;
            while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        } catch (java.io.IOException e) {
            throw new SQLException(e);
        }
        return sb.toString();
    }

    /** SQL-String-Literal. */
    public static String lit(String s) {
        return s == null ? "NULL" : "'" + s.replace("'", "''") + "'";
    }

    /** Spalte optional lesen (falls die View in dieser DB-Version die Spalte nicht hat). */
    public static String opt(ResultSet rs, String column) {
        try {
            return rs.getString(column);
        } catch (SQLException e) {
            return null;
        }
    }
}
