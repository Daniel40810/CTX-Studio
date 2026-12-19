package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.ConnectionProfile;
import java.sql.*;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.*;

/**
 * Aktive Datenbanksitzung. Alle DB-Aufrufe laufen seriell auf einem eigenen Worker-Thread,
 * damit der EDT frei bleibt und die Connection nie parallel benutzt wird.
 */
public class CtxSession implements AutoCloseable {

    private final ConnectionProfile profile;
    private final Connection connection;
    private final ExecutorService worker;
    private String user;
    private String dbVersion;
    private String ctxVersion;
    private boolean ctxAvailable;
    private final Set<String> flags = ConcurrentHashMap.newKeySet();
    private final List<Runnable> closeHooks = new CopyOnWriteArrayList<>();

    private CtxSession(ConnectionProfile profile, Connection connection) {
        this.profile = profile;
        this.connection = connection;
        this.worker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "ctx-db-worker");
            t.setDaemon(true);
            return t;
        });
    }

    public static CtxSession open(ConnectionProfile p, String password) throws Exception {
        Driver d = DriverLoader.load(p.getDriverJar());
        Properties props = new Properties();
        props.setProperty("user", p.getUser());
        props.setProperty("password", password == null ? "" : password);
        props.setProperty("v$session.program", "CTX Studio Deluxe");
        SqlLog.info("Verbinde mit " + p.toJdbcUrl() + " als " + p.getUser());
        Connection c = d.connect(p.toJdbcUrl(), props);
        if (c == null) throw new SQLException("Treiber akzeptiert URL nicht: " + p.toJdbcUrl());
        c.setAutoCommit(true);
        CtxSession s = new CtxSession(p, c);
        s.readMeta();
        return s;
    }

    private void readMeta() {
        try {
            user = Jdbc.single(connection, "SELECT USER FROM DUAL", rs -> rs.getString(1));
            dbVersion = Jdbc.single(connection, "SELECT banner FROM v$version WHERE ROWNUM = 1", rs -> rs.getString(1));
        } catch (SQLException e) {
            try {
                DatabaseMetaData md = connection.getMetaData();
                dbVersion = md.getDatabaseProductVersion();
            } catch (SQLException ignored) {
                dbVersion = "?";
            }
        }
        ctxAvailable = false;
        ctxVersion = "nicht verfügbar";
        try {
            // CTX_VERSION hat nicht in jeder Installation ein Public Synonym – daher voll qualifiziert
            ctxVersion = Jdbc.single(connection, "SELECT ver_dict FROM ctxsys.ctx_version", rs -> rs.getString(1));
            ctxAvailable = true;
        } catch (SQLException e) {
            try {
                // Maßgeblich für die App: sind die CTX_USER_*-Views lesbar?
                Jdbc.single(connection, "SELECT COUNT(*) FROM ctx_user_indexes WHERE ROWNUM = 1", rs -> rs.getLong(1));
                ctxAvailable = true;
                ctxVersion = dbVersionNumber();
                SqlLog.info("CTXSYS.CTX_VERSION für " + user + " nicht lesbar – Oracle Text über CTX_USER_INDEXES erkannt, "
                        + "Version = DB-Version.");
            } catch (SQLException e2) {
                SqlLog.warn("Oracle Text nicht nutzbar: " + e2.getMessage()
                        + " — ist Oracle Text in dieser PDB installiert und hat der Benutzer die Rolle CTXAPP?");
            }
        }
        if (ctxAvailable) {
            try (CallableStatement cs = connection.prepareCall("BEGIN ctx_doc.set_key_type('ROWID'); END;")) {
                cs.execute(); // Snippets im Query-Labor übergeben ROWIDs
            } catch (SQLException e) {
                SqlLog.warn("CTX_DOC.SET_KEY_TYPE('ROWID') fehlgeschlagen: " + e.getMessage());
            }
        }
    }

    /** Vollständige DB-Versionsnummer (z. B. 21.3.0.0.0); Oracle Text hat dieselbe Version wie die Datenbank. */
    private String dbVersionNumber() {
        try {
            String v = Jdbc.single(connection, "SELECT version_full FROM product_component_version "
                    + "WHERE product LIKE 'Oracle Database%' AND ROWNUM = 1", rs -> rs.getString(1));
            if (v != null) return v;
        } catch (SQLException ignored) {
            // vor 18c gibt es VERSION_FULL nicht
        }
        try {
            DatabaseMetaData md = connection.getMetaData();
            return md.getDatabaseMajorVersion() + "." + md.getDatabaseMinorVersion();
        } catch (SQLException ignored) {
            return "?";
        }
    }

    public <T> Future<T> submit(Callable<T> task) {
        return worker.submit(task);
    }

    public Connection getConnection() { return connection; }
    public ConnectionProfile getProfile() { return profile; }
    public String getUser() { return user; }
    public String getDbVersion() { return dbVersion; }
    public String getCtxVersion() { return ctxVersion; }
    public boolean isCtxAvailable() { return ctxAvailable; }

    /** true beim ersten Aufruf mit diesem Schlüssel in dieser Sitzung (z. B. „temporäre Policy angelegt“). */
    public boolean firstTime(String key) {
        return flags.add(key);
    }

    /** Aufräumen beim Trennen bzw. Beenden – läuft auf dem DB-Thread, höchstens 5 s je Aufgabe. */
    public void onClose(Runnable r) {
        closeHooks.add(r);
    }

    /** Bricht das laufende Statement ab (falls der Treiber es unterstützt). */
    public void cancelRunning(Statement st) {
        try {
            if (st != null) st.cancel();
        } catch (SQLException ignored) {
            // egal
        }
    }

    @Override
    public void close() {
        for (Runnable r : closeHooks) {
            try {
                worker.submit(r).get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                SqlLog.warn("Aufräumen beim Trennen: " + e);
            }
        }
        worker.shutdownNow();
        try {
            connection.close();
        } catch (SQLException ignored) {
            // egal
        }
        SqlLog.info("Verbindung getrennt.");
    }
}
