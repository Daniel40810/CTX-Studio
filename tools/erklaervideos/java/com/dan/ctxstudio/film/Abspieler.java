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
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Set;

import com.dan.ctxstudio.dal.DriverLoader;

/** Antwortet dem Programm aus dem Mitschnitt statt aus der Datenbank. Was dort fehlt, steht am Ende in {@link #fehlt()}. */
final class Abspieler {

    /** So holt die SQL-Konsole nach jeder Anweisung ab, was DBMS_OUTPUT geschrieben hat, Zeile für Zeile. */
    static final String ZEILE = "BEGIN dbms_output.get_line(?, ?); END;";
    private static final String AUSGABE_AN = "BEGIN dbms_output.enable(";

    private final Map<String, Map<String, Object>> antworten = new HashMap<>();
    /** Die Zeilen von DBMS_OUTPUT je Anweisung. */
    private final Map<String, List<Map<String, Object>>> ausgaben = new HashMap<>();
    private Iterator<Map<String, Object>> ausgabe = Collections.emptyIterator();
    private final Set<String> fehlt = new TreeSet<>();
    /** Das Ergebnis eines Explain liest das Programm mit einer eigenen Abfrage; welches gemeint ist, sagt der Aufruf davor. */
    private String explain = "";
    /** Antwortet, wenn der Mitschnitt nichts hat: eine Folge darf hier aus aufgezeichneten Antworten etwas zusammensetzen. */
    private java.util.function.BiFunction<String, List<Object>, Map<String, Object>> ergaenzung = (sql, parameter) -> null;

    /** Steht dieselbe Frage in mehreren Dateien, gilt die Antwort aus der ersten. */
    Abspieler(File... dateien) throws Exception {
        for (File d : dateien) {
            lies(d);
        }
    }

    @SuppressWarnings("unchecked")
    private void lies(File datei) throws Exception {
        String davor = "";
        try (BufferedReader r = Files.newBufferedReader(datei.toPath(), StandardCharsets.UTF_8)) {
            for (String z = r.readLine(); z != null; z = r.readLine()) {
                Map<String, Object> m = (Map<String, Object>) Json.lies(z);
                String sql = (String) m.get("sql");
                if (sql == null || sql.startsWith(AUSGABE_AN)) {
                    continue;
                }
                if (sql.equals(ZEILE)) {
                    ausgaben.computeIfAbsent(davor, x -> new ArrayList<>()).add(m);
                    continue;
                }
                davor = frage(sql, (List<Object>) m.get("p"));
                ausgaben.remove(davor);
                antworten.putIfAbsent(davor, m);
            }
        }
    }

    /** Eine Antwort ergänzen oder ersetzen. */
    void setze(String sql, List<Object> parameter, Map<String, Object> antwort) {
        antworten.put(schluessel(sql, parameter), antwort);
    }

    void ergaenze(java.util.function.BiFunction<String, List<Object>, Map<String, Object>> f) {
        ergaenzung = f;
    }

    /** Die aufgezeichnete Antwort, deren Abfrage so beginnt und diese Parameter hat. */
    Map<String, Object> antwort(String anfang, List<Object> parameter) {
        String a = anfang.replaceAll("\\s+", " ").trim();
        String p = " | " + Json.schreib(parameter);
        return antworten.entrySet().stream().filter(e -> e.getKey().startsWith(a) && e.getKey().endsWith(p)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Nicht aufgezeichnet: " + anfang)).getValue();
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
                Map<String, Object> r = finde(vorbereitet == null ? (String) a[0] : vorbereitet, Aufnahme.werte(ein), !aus.isEmpty());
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

    /** Dokumentlisten zeichnet der Mitschnitt mit 50 Zeilen auf, das Programm liest 200: Sind es weniger als 50, ist es dieselbe Antwort. */
    private Map<String, Object> kurzeListe(String s) {
        String ende = ",0,200]";
        Map<String, Object> r = s.endsWith(ende) ? antworten.get(s.substring(0, s.length() - ende.length()) + ",0,50]") : null;
        return r != null && r.get("zeilen") instanceof List<?> z && z.size() < 50 ? r : null;
    }

    /** Das Modul „Dokumente“ übergibt die Marken als Parameter, das Query-Labor schreibt dieselben in den Aufruf; aufgezeichnet ist der zweite. */
    private Map<String, Object> markiert(String sql, List<Object> parameter) {
        if (!sql.contains("starttag => ?, endtag => ?") || parameter.size() != 5) {
            return null;
        }
        String s = sql.replace("starttag => ?, endtag => ?", "starttag => '" + parameter.get(3) + "', endtag => '" + parameter.get(4) + "'");
        Map<String, Object> r = antworten.get(schluessel(s, parameter.subList(0, 3)));
        return r != null && r.get("aus") instanceof Map<?, ?> a ? Map.of("aus", Map.of("6", a.get("4"))) : null;
    }

    /** Der Thesaurus unterscheidet Groß und Klein nicht, und die Sprache zählt nur bei Übersetzungen: aufgezeichnet ist SCHIFF ohne Sprache. */
    private Map<String, Object> expansion(String sql, List<Object> parameter) {
        if (!sql.contains("ctx_thes.exp_tab") || parameter.size() != 4 || sql.contains("ctx_thes.tr")) {
            return null;
        }
        return antworten.get(schluessel(sql, java.util.Arrays.asList(String.valueOf(parameter.get(0)).toUpperCase(java.util.Locale.ROOT), parameter.get(1), parameter.get(2), null)));
    }

    private synchronized Map<String, Object> finde(String sql, List<Object> parameter, boolean liefert) {
        if (sql.equals(ZEILE)) {
            return ausgabe.hasNext() ? ausgabe.next() : Map.of("aus", Map.of("2", 1)); // 1 heißt: keine weitere Zeile
        }
        String s = frage(sql, parameter);
        if (!sql.startsWith(AUSGABE_AN)) {
            ausgabe = ausgaben.getOrDefault(s, List.of()).iterator();
        }
        Map<String, Object> r = antworten.get(s);
        r = r != null ? r : kurzeListe(s);
        r = r != null ? r : markiert(sql, parameter);
        r = r != null ? r : expansion(sql, parameter);
        r = r != null ? r : ergaenzung.apply(sql, parameter);
        if (r != null) {
            return r;
        }
        if (!sql.stripLeading().regionMatches(true, 0, "SELECT", 0, 6)) {
            if (liefert) {
                fehlt.add(s);
            }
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
