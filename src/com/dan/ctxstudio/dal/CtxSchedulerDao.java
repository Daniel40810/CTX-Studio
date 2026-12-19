package com.dan.ctxstudio.dal;

import java.sql.*;
import java.util.List;

/** Wartungsjobs (Sync/Optimize) über DBMS_SCHEDULER, Präfix CTXS_. */
public class CtxSchedulerDao {

    public static final String PREFIX = "CTXS_";
    private final Connection c;

    public CtxSchedulerDao(CtxSession s) {
        this.c = s.getConnection();
    }

    /** JOB_NAME, JOB_ACTION, REPEAT_INTERVAL, ENABLED, STATE, LAST_START_DATE, NEXT_RUN_DATE. */
    public List<Object[]> jobs() throws SQLException {
        return Jdbc.query(c, "SELECT job_name, job_action, repeat_interval, enabled, state, last_start_date, next_run_date "
                + "FROM user_scheduler_jobs WHERE job_name LIKE '" + PREFIX + "%' ORDER BY job_name", rs -> new Object[]{
                    rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                    rs.getTimestamp(6), rs.getTimestamp(7)});
    }

    public void createJob(String name, String plsqlAction, String repeatInterval) throws SQLException {
        String block = "BEGIN dbms_scheduler.create_job(job_name => " + Jdbc.lit(name)
                + ", job_type => 'PLSQL_BLOCK', job_action => " + Jdbc.lit(plsqlAction)
                + ", repeat_interval => " + Jdbc.lit(repeatInterval)
                + ", enabled => TRUE, comments => 'CTX Studio Deluxe'); END;";
        Jdbc.plsql(c, block);
    }

    public void dropJob(String name) throws SQLException {
        Jdbc.plsql(c, "BEGIN dbms_scheduler.drop_job(" + Jdbc.lit(name) + ", force => TRUE); END;");
    }

    public void runJob(String name) throws SQLException {
        Jdbc.plsql(c, "BEGIN dbms_scheduler.run_job(" + Jdbc.lit(name) + ", use_current_session => FALSE); END;");
    }

    public void setEnabled(String name, boolean enabled) throws SQLException {
        Jdbc.plsql(c, "BEGIN dbms_scheduler." + (enabled ? "enable" : "disable") + "(" + Jdbc.lit(name) + "); END;");
    }
}
