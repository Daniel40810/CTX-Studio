package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.SqlResult;
import java.sql.*;

/** Führt beliebiges SQL/PLSQL aus (SQL-Konsole) inkl. DBMS_OUTPUT. */
public class SqlRunner {

    private final Connection c;
    private volatile Statement current;

    public SqlRunner(CtxSession s) {
        this.c = s.getConnection();
    }

    public SqlResult run(String sql, int maxRows, boolean dbmsOutput) throws SQLException {
        String s = sql.trim();
        while (s.endsWith(";") && !s.toUpperCase().endsWith("END;")) s = s.substring(0, s.length() - 1).trim();
        if (s.endsWith("/")) s = s.substring(0, s.length() - 1).trim();
        SqlLog.sql(s);
        SqlResult r = new SqlResult();
        long t0 = System.currentTimeMillis();
        if (dbmsOutput) execQuiet("BEGIN dbms_output.enable(1000000); END;");
        try (Statement st = c.createStatement()) {
            current = st;
            st.setMaxRows(maxRows + 1);
            boolean isQuery = st.execute(s);
            if (isQuery) {
                r.query = true;
                try (ResultSet rs = st.getResultSet()) {
                    ResultSetMetaData md = rs.getMetaData();
                    int n = md.getColumnCount();
                    for (int i = 1; i <= n; i++) r.columns.add(md.getColumnLabel(i));
                    while (rs.next()) {
                        if (r.rows.size() >= maxRows) { r.truncated = true; break; }
                        Object[] row = new Object[n];
                        for (int i = 1; i <= n; i++) {
                            Object o = rs.getObject(i);
                            if (o instanceof Clob) o = abbreviate(Jdbc.clobToString((Clob) o));
                            else if (o instanceof Blob) o = "<BLOB " + ((Blob) o).length() + " Bytes>";
                            else if (o != null && o.getClass().getName().startsWith("oracle.")) o = rs.getString(i);
                            row[i - 1] = o;
                        }
                        r.rows.add(row);
                    }
                }
            } else {
                r.updateCount = st.getUpdateCount();
            }
        } finally {
            current = null;
        }
        r.millis = System.currentTimeMillis() - t0;
        if (dbmsOutput) r.dbmsOutput = readDbmsOutput();
        return r;
    }

    public void cancel() {
        Statement st = current;
        if (st != null) {
            try {
                st.cancel();
            } catch (SQLException ignored) {
                // egal
            }
        }
    }

    private void execQuiet(String block) {
        try (Statement st = c.createStatement()) {
            st.execute(block);
        } catch (SQLException ignored) {
            // egal
        }
    }

    private String readDbmsOutput() {
        StringBuilder sb = new StringBuilder();
        try (CallableStatement cs = c.prepareCall("BEGIN dbms_output.get_line(?, ?); END;")) {
            cs.registerOutParameter(1, Types.VARCHAR);
            cs.registerOutParameter(2, Types.INTEGER);
            for (int i = 0; i < 10000; i++) {
                cs.execute();
                if (cs.getInt(2) != 0) break;
                String line = cs.getString(1);
                sb.append(line == null ? "" : line).append('\n');
            }
        } catch (SQLException e) {
            return null;
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private static String abbreviate(String s) {
        if (s == null) return null;
        return s.length() > 4000 ? s.substring(0, 4000) + " …" : s;
    }
}
