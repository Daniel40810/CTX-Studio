package com.dan.ctxstudio.film;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.sql.rowset.serial.SerialClob;

/**
 * Ein ganz gelesenes Abfrageergebnis. Der Mitschnitt gibt dem Programm genau das zurück, was er aufgezeichnet hat,
 * und das Abspielen später dasselbe noch einmal.
 */
final class Ergebnis {

    /** Mehr Zeilen liest das Programm nirgends auf einmal. */
    private static final int ZEILEN = 20_000;
    private static final int ZEICHEN = 400_000;

    final List<String> namen = new ArrayList<>();
    final List<Integer> arten = new ArrayList<>();
    final List<String> typen = new ArrayList<>();
    /** Werte: String, BigDecimal, Timestamp oder null; bei BLOB nur die Länge. */
    final List<Object[]> zeilen = new ArrayList<>();

    static Ergebnis lies(ResultSet rs) throws SQLException {
        Ergebnis e = new Ergebnis();
        ResultSetMetaData md = rs.getMetaData();
        int n = md.getColumnCount();
        for (int i = 1; i <= n; i++) {
            e.namen.add(md.getColumnLabel(i));
            e.arten.add(md.getColumnType(i));
            e.typen.add(md.getColumnTypeName(i));
        }
        while (rs.next() && e.zeilen.size() < ZEILEN) {
            Object[] z = new Object[n];
            for (int i = 1; i <= n; i++) {
                z[i - 1] = wert(rs, i, e.arten.get(i - 1));
            }
            e.zeilen.add(z);
        }
        return e;
    }

    private static Object wert(ResultSet rs, int i, int art) throws SQLException {
        switch (art) {
            case Types.NUMERIC, Types.DECIMAL, Types.INTEGER, Types.BIGINT, Types.SMALLINT, Types.TINYINT, Types.FLOAT, Types.REAL, Types.DOUBLE, 100, 101:
                return rs.getBigDecimal(i);
            case Types.DATE, Types.TIME, Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE, -101, -102:
                return rs.getTimestamp(i);
            case Types.CLOB, Types.NCLOB:
                return text(rs.getClob(i));
            case Types.BLOB:
                Blob b = rs.getBlob(i);
                return b == null ? null : BigDecimal.valueOf(b.length());
            default:
                try {
                    return rs.getString(i);
                } catch (SQLException e) {
                    return "<" + rs.getMetaData().getColumnTypeName(i) + ">"; // Objekttypen lassen sich nicht als Text lesen
                }
        }
    }

    static String text(Clob c) throws SQLException {
        if (c == null) {
            return null;
        }
        StringBuilder b = new StringBuilder();
        try (Reader r = c.getCharacterStream()) {
            char[] puffer = new char[8192];
            for (int n = r.read(puffer); n > 0 && b.length() < ZEICHEN; n = r.read(puffer)) {
                b.append(puffer, 0, n);
            }
        } catch (IOException e) {
            throw new SQLException(e);
        }
        return b.toString();
    }

    static Clob clob(String s) throws SQLException {
        return s == null ? null : new SerialClob(s.toCharArray());
    }

    static BigDecimal zahl(Object o) {
        return o == null ? null : o instanceof BigDecimal d ? d : new BigDecimal(o.toString().trim());
    }

    static String zeichen(Object o) {
        return o == null ? null : o instanceof BigDecimal d ? (d.signum() == 0 ? "0" : d.stripTrailingZeros().toPlainString()) : o.toString();
    }

    // ------------------------------------------------------------------ Datei

    void nach(Map<String, Object> m) {
        List<Object> sp = new ArrayList<>();
        for (int i = 0; i < namen.size(); i++) {
            sp.add(List.of(namen.get(i), arten.get(i), typen.get(i) == null ? "" : typen.get(i)));
        }
        m.put("spalten", sp);
        List<Object> zs = new ArrayList<>();
        for (Object[] z : zeilen) {
            List<Object> l = new ArrayList<>();
            for (Object o : z) {
                l.add(o instanceof Timestamp t ? t.toString() : o);
            }
            zs.add(l);
        }
        m.put("zeilen", zs);
    }

    @SuppressWarnings("unchecked")
    static Ergebnis aus(Map<String, Object> m) {
        Ergebnis e = new Ergebnis();
        for (Object o : (List<Object>) m.get("spalten")) {
            List<Object> l = (List<Object>) o;
            e.namen.add((String) l.get(0));
            e.arten.add(((BigDecimal) l.get(1)).intValue());
            e.typen.add((String) l.get(2));
        }
        for (Object o : (List<Object>) m.get("zeilen")) {
            Object[] z = ((List<Object>) o).toArray();
            for (int i = 0; i < z.length; i++) {
                int a = e.arten.get(i);
                if (z[i] instanceof String s && (a == Types.DATE || a == Types.TIME || a == Types.TIMESTAMP || a == Types.TIMESTAMP_WITH_TIMEZONE || a == -101 || a == -102)) {
                    z[i] = Timestamp.valueOf(s);
                }
            }
            e.zeilen.add(z);
        }
        return e;
    }

    // ------------------------------------------------------------------ für das Programm

    ResultSet alsResultSet() {
        int[] zeile = {-1};
        boolean[] leer = {false};
        return (ResultSet) Proxy.newProxyInstance(Ergebnis.class.getClassLoader(), new Class<?>[] {ResultSet.class}, (p, m, a) -> {
            String name = m.getName();
            if (name.startsWith("get") && a != null && a.length >= 1 && (a[0] instanceof Integer || a[0] instanceof String)) {
                int i = a[0] instanceof Integer n ? n - 1 : spalte((String) a[0]);
                Object o = zeilen.get(zeile[0])[i];
                leer[0] = o == null;
                return als(name.substring(3), o, arten.get(i));
            }
            return switch (name) {
                case "next" -> ++zeile[0] < zeilen.size();
                case "wasNull" -> leer[0];
                case "findColumn" -> spalte((String) a[0]) + 1;
                case "getMetaData" -> spalten();
                case "getRow" -> zeile[0] + 1;
                default -> sonst(p, m, a);
            };
        });
    }

    static Object als(String art, Object o, int typ) throws SQLException {
        return switch (art) {
            case "String", "NString" -> zeichen(o);
            case "Int" -> o == null ? 0 : zahl(o).intValue();
            case "Long" -> o == null ? 0L : zahl(o).longValue();
            case "Double" -> o == null ? 0d : zahl(o).doubleValue();
            case "BigDecimal" -> zahl(o);
            case "Timestamp" -> o;
            case "Date" -> o == null ? null : new Date(((Timestamp) o).getTime());
            case "Clob" -> clob(zeichen(o));
            case "Object" -> typ == Types.CLOB || typ == Types.NCLOB ? clob((String) o) : typ == Types.BLOB && o != null ? "<BLOB " + zeichen(o) + " Bytes>" : o;
            default -> throw new SQLException("Mitschnitt kennt get" + art + " nicht");
        };
    }

    private int spalte(String name) throws SQLException {
        for (int i = 0; i < namen.size(); i++) {
            if (namen.get(i).equalsIgnoreCase(name)) {
                return i;
            }
        }
        throw new SQLException("Ungültiger Spaltenname: " + name, "99999", 17006);
    }

    private ResultSetMetaData spalten() {
        return (ResultSetMetaData) Proxy.newProxyInstance(Ergebnis.class.getClassLoader(), new Class<?>[] {ResultSetMetaData.class}, (p, m, a) -> switch (m.getName()) {
            case "getColumnCount" -> namen.size();
            case "getColumnLabel", "getColumnName" -> namen.get((Integer) a[0] - 1);
            case "getColumnType" -> arten.get((Integer) a[0] - 1);
            case "getColumnTypeName" -> typen.get((Integer) a[0] - 1);
            default -> sonst(p, m, a);
        });
    }

    /** Was für den Mitschnitt keine Rolle spielt: schließen, Einstellungen, Object-Methoden. */
    static Object sonst(Object p, Method m, Object[] a) {
        return switch (m.getName()) {
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            case "toString" -> m.getDeclaringClass().getSimpleName() + " (Mitschnitt)";
            default -> {
                Class<?> r = m.getReturnType();
                yield r == boolean.class ? (Object) false : r == int.class ? (Object) 0 : r == long.class ? (Object) 0L : null;
            }
        };
    }
}
