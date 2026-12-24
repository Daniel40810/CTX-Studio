package com.dan.ctxstudio.film;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.CallableStatement;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Sitzt zwischen Programm und JDBC-Treiber und schreibt mit, was gefragt und geantwortet wird: SQL, Parameter,
 * Ergebnis. Anmeldedaten gehen am Mitschnitt vorbei; aufgezeichnet wird erst, was nach dem Verbinden kommt.
 */
final class Aufnahme {

    private final File datei;
    private BufferedWriter aus;
    /** Bis feststeht, wer verbunden ist, bleibt alles im Speicher. */
    private final List<String> wartend = new ArrayList<>();
    private final Map<String, String> zuletzt = new HashMap<>();
    private boolean an = true;
    private int anzahl;
    private int fehler;

    Aufnahme(File datei) {
        this.datei = datei;
    }

    /** Der richtige Benutzer ist verbunden: Was bis hierher kam und was noch kommt, geht in die Datei. */
    synchronized void freigeben() throws IOException {
        datei.getAbsoluteFile().getParentFile().mkdirs();
        aus = Files.newBufferedWriter(datei.toPath(), StandardCharsets.UTF_8);
        List<String> l = new ArrayList<>(wartend);
        wartend.clear();
        l.forEach(this::zeile);
    }

    /** Ein anderer Benutzer war verbunden: Davon bleibt nichts. */
    synchronized void verwerfen() {
        wartend.clear();
        zuletzt.clear();
        anzahl = 0;
        fehler = 0;
    }

    File datei() {
        return datei;
    }

    synchronized int anzahl() {
        return anzahl;
    }

    synchronized int fehler() {
        return fehler;
    }

    /** Eine Zeile, die keine Antwort der Datenbank ist: Abschnitt, Benutzer, Ende. */
    synchronized void notiz(String art, String text) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("art", art);
        m.put("text", text);
        zeile(Json.schreib(m));
    }

    private void zeile(String s) {
        if (!an) {
            return;
        }
        if (aus == null) {
            wartend.add(s);
            return;
        }
        try {
            aus.write(s);
            aus.write('\n');
            aus.flush();
        } catch (IOException e) {
            an = false;
            System.err.println("Mitschnitt nicht schreibbar: " + e);
        }
    }

    synchronized void vergessen() {
        zuletzt.clear();
    }

    /** Gleiche Frage mit gleicher Antwort steht nur einmal in der Datei; nur bei den Zeilen von DBMS_OUTPUT zählt jede. */
    private synchronized void merke(String art, String sql, List<Object> parameter, Map<String, Object> antwort, long ms) {
        Map<String, Object> frage = new LinkedHashMap<>();
        frage.put("art", art);
        frage.put("sql", sql);
        frage.put("p", parameter);
        String f = Json.schreib(frage);
        String a = Json.schreib(antwort);
        anzahl++;
        if (antwort.containsKey("fehler")) {
            fehler++;
        }
        if (a.equals(zuletzt.put(f, a)) && !Abspieler.ZEILE.equals(sql)) {
            return;
        }
        frage.putAll(antwort);
        frage.put("ms", ms);
        zeile(Json.schreib(frage));
    }

    // ------------------------------------------------------------------ JDBC

    Driver treiber(Driver echt) {
        return (Driver) huelle(Driver.class, echt, (m, a) -> {
            Object o = rufe(m, echt, a);
            return "connect".equals(m.getName()) && o != null ? verbindung((Connection) o) : o;
        });
    }

    private Connection verbindung(Connection echt) {
        return (Connection) huelle(Connection.class, echt, (m, a) -> {
            Object o = rufe(m, echt, a);
            return switch (m.getName()) {
                case "createStatement" -> anweisung(Statement.class, (Statement) o, null);
                case "prepareStatement" -> anweisung(PreparedStatement.class, (Statement) o, (String) a[0]);
                case "prepareCall" -> anweisung(CallableStatement.class, (Statement) o, (String) a[0]);
                default -> o;
            };
        });
    }

    private Object anweisung(Class<?> k, Statement echt, String vorbereitet) {
        Map<Integer, Object> ein = new TreeMap<>();
        Map<Integer, Integer> aus = new TreeMap<>();
        Map<Integer, Object> antwort = new HashMap<>();
        Integer[] geaendert = {null};
        String[] sql = {vorbereitet};
        boolean[] leer = {false};
        return huelle(k, echt, (m, a) -> {
            String n = m.getName();
            if (n.startsWith("set") && a != null && a.length >= 2 && a[0] instanceof Integer i && vorbereitet != null) {
                ein.put(i, n.equals("setNull") ? null : a[1] instanceof Clob c ? c.getSubString(1, (int) c.length()) : a[1]);
                return rufe(m, echt, a);
            }
            if (n.equals("registerOutParameter")) {
                aus.put((Integer) a[0], a[1] instanceof Integer t ? t : Types.VARCHAR);
                return rufe(m, echt, a);
            }
            if (n.equals("execute") || n.equals("executeQuery") || n.equals("executeUpdate") || n.equals("executeBatch")) {
                if (vorbereitet == null && a != null) {
                    sql[0] = (String) a[0];
                }
                antwort.clear();
                geaendert[0] = null;
                long t0 = System.currentTimeMillis();
                Object o;
                try {
                    o = rufe(m, echt, a);
                } catch (SQLException e) {
                    Map<String, Object> f = new LinkedHashMap<>();
                    f.put("text", e.getMessage());
                    f.put("status", e.getSQLState());
                    f.put("nummer", e.getErrorCode());
                    merke(art(k), sql[0], werte(ein), Map.of("fehler", f), System.currentTimeMillis() - t0);
                    throw e;
                }
                long ms = System.currentTimeMillis() - t0;
                if (o instanceof ResultSet rs) {
                    return abfrage(k, sql[0], ein, rs, ms);
                }
                if (Boolean.TRUE.equals(o)) {
                    return o; // das Ergebnis holt getResultSet
                }
                Map<String, Object> r = new LinkedHashMap<>();
                if (!aus.isEmpty()) {
                    Map<String, Object> w = new LinkedHashMap<>();
                    for (Map.Entry<Integer, Integer> e : aus.entrySet()) {
                        Object x = ausgabe((CallableStatement) echt, e.getKey(), e.getValue());
                        antwort.put(e.getKey(), x);
                        w.put(String.valueOf(e.getKey()), x);
                    }
                    r.put("aus", w);
                } else {
                    geaendert[0] = o instanceof Integer z ? z : o instanceof int[] ? -1 : echt.getUpdateCount();
                    r.put("anzahl", geaendert[0]);
                }
                merke(art(k), sql[0], werte(ein), r, ms);
                return o;
            }
            if (n.equals("getResultSet")) {
                return abfrage(k, sql[0], ein, (ResultSet) rufe(m, echt, a), 0);
            }
            if (n.equals("getUpdateCount") && geaendert[0] != null) {
                return geaendert[0];
            }
            if (n.equals("wasNull") && !aus.isEmpty()) {
                return leer[0];
            }
            if (n.startsWith("get") && a != null && a.length == 1 && a[0] instanceof Integer i && aus.containsKey(i)) {
                Object x = antwort.get(i);
                leer[0] = x == null;
                return Ergebnis.als(n.substring(3), x, aus.get(i));
            }
            return rufe(m, echt, a);
        });
    }

    private ResultSet abfrage(Class<?> k, String sql, Map<Integer, Object> ein, ResultSet rs, long ms) throws SQLException {
        Ergebnis e;
        try (rs) {
            e = Ergebnis.lies(rs);
        }
        Map<String, Object> r = new LinkedHashMap<>();
        e.nach(r);
        merke(art(k), sql, werte(ein), r, ms);
        return e.alsResultSet();
    }

    private static Object ausgabe(CallableStatement cs, int i, int art) throws SQLException {
        return switch (art) {
            case Types.CLOB, Types.NCLOB -> Ergebnis.text(cs.getClob(i));
            case Types.NUMERIC, Types.DECIMAL, Types.INTEGER, Types.BIGINT, Types.DOUBLE, Types.FLOAT -> cs.getBigDecimal(i);
            default -> cs.getString(i);
        };
    }

    private static String art(Class<?> k) {
        return k == CallableStatement.class ? "aufruf" : "anweisung";
    }

    static List<Object> werte(Map<Integer, Object> ein) {
        List<Object> l = new ArrayList<>();
        for (Object o : ein.values()) {
            l.add(o == null || o instanceof BigDecimal ? o : o instanceof Timestamp || o instanceof java.sql.Date ? o.toString()
                    : o instanceof Integer || o instanceof Long || o instanceof Double ? new BigDecimal(o.toString()) : o.toString());
        }
        return l;
    }

    // ------------------------------------------------------------------

    interface Griff {
        Object ruf(Method m, Object[] a) throws Throwable;
    }

    static Object huelle(Class<?> k, Object echt, Griff g) {
        return Proxy.newProxyInstance(Aufnahme.class.getClassLoader(), new Class<?>[] {k}, (p, m, a) -> {
            if (m.getDeclaringClass() == Object.class) {
                return "equals".equals(m.getName()) ? p == a[0] : rufe(m, echt, a);
            }
            return g.ruf(m, a);
        });
    }

    private static Object rufe(Method m, Object ziel, Object[] a) throws Throwable {
        try {
            return m.invoke(ziel, a);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
