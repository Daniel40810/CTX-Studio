package com.dan.ctxstudio.film;

import java.io.BufferedReader;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.CallableStatement;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Set;

import com.dan.ctxstudio.dal.DriverLoader;

/** Antwortet dem Programm aus dem Mitschnitt statt aus der Datenbank. Was dort fehlt, steht am Ende in {@link #fehlt()}. */
final class Abspieler {

    private final Map<String, Map<String, Object>> antworten = new HashMap<>();
    private final Set<String> fehlt = new TreeSet<>();
    /** Das Ergebnis eines Explain liest das Programm mit einer eigenen Abfrage; welches gemeint ist, sagt der Aufruf davor. */
    private String explain = "";

    @SuppressWarnings("unchecked")
    Abspieler(File datei) throws Exception {
        try (BufferedReader r = Files.newBufferedReader(datei.toPath(), StandardCharsets.UTF_8)) {
            for (String z = r.readLine(); z != null; z = r.readLine()) {
                Map<String, Object> m = (Map<String, Object>) Json.lies(z);
                if (m.containsKey("sql")) {
                    antworten.putIfAbsent(frage((String) m.get("sql"), (List<Object>) m.get("p")), m);
                }
            }
        }
    }

    /** Eine Antwort ergänzen oder ersetzen. */
    void setze(String sql, List<Object> parameter, Map<String, Object> antwort) {
        antworten.put(schluessel(sql, parameter), antwort);
    }

    Set<String> fehlt() {
        return fehlt;
    }

    /** Die Kennung eines Explain ist jedes Mal eine andere und spielt keine Rolle. */
    static String schluessel(String sql, List<Object> parameter) {
        return (sql.replaceAll("\\s+", " ").trim() + " | " + Json.schreib(parameter)).replaceAll("CTXS\\d{3,}", "CTXS#");
    }

    private String frage(String sql, List<Object> parameter) {
        String s = schluessel(sql, parameter);
        if (sql.contains("ctx_query.explain(")) {
            explain = s;
        }
        return sql.startsWith("SELECT") && sql.contains(" FROM CTXS_EXPLAIN ") ? s + " | " + explain : s;
    }

    @SuppressWarnings("unchecked")
    void einhaengen() throws Exception {
        Field f = DriverLoader.class.getDeclaredField("CACHE");
        f.setAccessible(true);
        ((Map<String, Driver>) f.get(null)).put("", (Driver) huelle(Driver.class, (m, a) -> switch (m.getName()) {
            case "connect" -> verbindung();
            case "acceptsURL" -> true;
            default -> null;
        }));
    }

    private Connection verbindung() {
        return (Connection) huelle(Connection.class, (m, a) -> switch (m.getName()) {
            case "createStatement" -> anweisung(Statement.class, null);
            case "prepareStatement" -> anweisung(PreparedStatement.class, (String) a[0]);
            case "prepareCall" -> anweisung(CallableStatement.class, (String) a[0]);
            case "getAutoCommit" -> true;
            case "isValid" -> true;
            case "createClob" -> clob();
            default -> null;
        });
    }

    private static Clob clob() {
        StringBuilder b = new StringBuilder();
        return (Clob) huelle(Clob.class, (m, a) -> switch (m.getName()) {
            case "setString" -> {
                b.append((String) a[1]);
                yield ((String) a[1]).length();
            }
            case "length" -> (long) b.length();
            case "getSubString" -> b.toString();
            default -> null;
        });
    }

    @SuppressWarnings("unchecked")
    private Object anweisung(Class<?> k, String vorbereitet) {
        Map<Integer, Object> ein = new TreeMap<>();
        Map<Integer, Integer> aus = new HashMap<>();
        Map<String, Object>[] antwort = new Map[] {null};
        boolean[] leer = {false};
        return huelle(k, (m, a) -> {
            String n = m.getName();
            if (n.startsWith("set") && a != null && a.length >= 2 && a[0] instanceof Integer i) {
                ein.put(i, n.equals("setNull") ? null : a[1] instanceof Clob c ? c.getSubString(1, (int) c.length()) : a[1]);
                return null;
            }
            if (n.equals("registerOutParameter")) {
                aus.put((Integer) a[0], a[1] instanceof Integer t ? t : Types.VARCHAR);
                return null;
            }
            if (n.startsWith("execute")) {
                Map<String, Object> r = finde(vorbereitet == null ? (String) a[0] : vorbereitet, Aufnahme.werte(ein));
                antwort[0] = r;
                if (r.get("fehler") instanceof Map<?, ?> f) {
                    throw new SQLException((String) f.get("text"), (String) f.get("status"), Ergebnis.zahl(f.get("nummer")).intValue());
                }
                boolean abfrage = r.containsKey("spalten");
                return switch (n) {
                    case "executeQuery" -> Ergebnis.aus(r).alsResultSet();
                    case "execute" -> abfrage;
                    case "executeUpdate" -> anzahl(r);
                    default -> new int[] {anzahl(r)};
                };
            }
            if (n.equals("getResultSet")) {
                return Ergebnis.aus(antwort[0]).alsResultSet();
            }
            if (n.equals("getUpdateCount")) {
                return antwort[0] == null || antwort[0].containsKey("spalten") ? -1 : anzahl(antwort[0]);
            }
            if (n.equals("wasNull")) {
                return leer[0];
            }
            if (n.startsWith("get") && a != null && a.length == 1 && a[0] instanceof Integer i && aus.containsKey(i)) {
                Object w = antwort[0].get("aus") instanceof Map<?, ?> x ? x.get(String.valueOf(i)) : null;
                leer[0] = w == null;
                return Ergebnis.als(n.substring(3), w, aus.get(i));
            }
            return null;
        });
    }

    private static int anzahl(Map<String, Object> r) {
        return r.get("anzahl") == null ? 0 : Ergebnis.zahl(r.get("anzahl")).intValue();
    }

    private synchronized Map<String, Object> finde(String sql, List<Object> parameter) {
        String s = frage(sql, parameter);
        Map<String, Object> r = antworten.get(s);
        if (r != null) {
            return r;
        }
        if (!sql.stripLeading().regionMatches(true, 0, "SELECT", 0, 6)) {
            return new LinkedHashMap<>(Map.of("anzahl", 0));
        }
        fehlt.add(s);
        Map<String, Object> leer = new LinkedHashMap<>();
        leer.put("spalten", new ArrayList<>());
        leer.put("zeilen", new ArrayList<>());
        return leer;
    }

    private static Object huelle(Class<?> k, Aufnahme.Griff g) {
        return java.lang.reflect.Proxy.newProxyInstance(Abspieler.class.getClassLoader(), new Class<?>[] {k}, (p, m, a) -> {
            Object o = m.getDeclaringClass() == Object.class ? null : g.ruf(m, a);
            return o != null ? o : Ergebnis.sonst(p, m, a);
        });
    }
}
