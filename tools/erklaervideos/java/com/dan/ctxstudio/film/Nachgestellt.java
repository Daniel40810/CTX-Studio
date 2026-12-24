package com.dan.ctxstudio.film;

import java.math.BigDecimal;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Antworten, die der Mitschnitt nicht enthält, zusammengesetzt aus aufgezeichneten: andere Reihenfolge, andere Spalten, eine
 * Zeile mehr. Der Mitschnitt liest nur; was im Film angelegt oder gespeichert wird, gibt es in der Datenbank nicht.
 */
final class Nachgestellt {

    private static final String PREFERENCES = "SELECT pre_owner, pre_name, pre_class, pre_object FROM ctx_preferences WHERE pre_owner IN (USER, 'CTXSYS') AND";
    private static final String STOPPLISTEN = "SELECT spl_owner, spl_name, spl_type FROM ctx_stoplists";

    private Nachgestellt() {
    }

    /** Was der Index-Assistent zum Auswählen liest. */
    static void kataloge(Abspieler d) {
        d.setze("SELECT table_name FROM user_tables WHERE table_name NOT LIKE 'DR$%' UNION SELECT view_name FROM user_views ORDER BY 1", List.of(),
                d.antwort("SELECT table_name FROM user_tables WHERE table_name NOT LIKE 'DR$%'", List.of()));
        Map<String, Object> pref = d.antwort(PREFERENCES, List.of());
        List<List<Object>> z = zeilen(pref);
        z.sort(Comparator.comparing((List<Object> x) -> (String) x.get(2)).thenComparing(x -> "CTXSYS".equals(x.get(0)) ? 1 : 0).thenComparing(x -> (String) x.get(1)));
        d.setze("SELECT pre_owner, pre_name, pre_class, pre_object FROM ctx_preferences "
                + "WHERE pre_owner IN (USER, 'CTXSYS') ORDER BY pre_class, DECODE(pre_owner, USER, 0, 1), pre_name", List.of(), antwort(spalten(pref), z));
        namen(d, "SELECT spl_owner || '.' || spl_name FROM ctx_stoplists WHERE spl_owner IN (USER, 'CTXSYS') ORDER BY DECODE(spl_owner, USER, 0, 1), spl_name", STOPPLISTEN);
        namen(d, "SELECT sgp_owner || '.' || sgp_name FROM ctx_section_groups WHERE sgp_owner IN (USER, 'CTXSYS') ORDER BY DECODE(sgp_owner, USER, 0, 1), sgp_name",
                "SELECT sgp_owner, sgp_name, sgp_type FROM ctx_section_groups");
        // Spalten, soweit sie nicht aufgezeichnet sind, aus den Beispieltabellen
        for (String t : new String[] {"CLUSTER_DOK", "LOGBUCH_EINTRAG"}) {
            List<List<Object>> s = new ArrayList<>();
            for (List<Object> x : spalten(d.antwort("SELECT * FROM \"" + t + "\"", List.of()))) {
                s.add(List.of(x.get(0), x.get(2)));
            }
            d.setze("SELECT column_name, data_type FROM user_tab_columns WHERE table_name = ? ORDER BY column_id", List.of(t),
                    antwort(List.of(text("COLUMN_NAME"), text("DATA_TYPE")), s));
        }
    }

    private static void namen(Abspieler d, String frage, String aus) {
        List<List<Object>> z = new ArrayList<>();
        zeilen(d.antwort(aus, List.of())).forEach(x -> z.add(List.of(x.get(0) + "." + x.get(1))));
        d.setze(frage, List.of(), antwort(List.of(text("NAME")), z));
    }

    /** Eine Preference mehr im Katalog, einsortiert unter den eigenen ihrer Klasse. */
    static void preference(Abspieler d, String name, String klasse, String objekt) {
        dazu(d.antwort(PREFERENCES, List.of()), Arrays.asList("CTX_DEMO", name, klasse, objekt), 2);
    }

    static void stoppliste(Abspieler d, String name) {
        dazu(d.antwort(STOPPLISTEN, List.of()), Arrays.asList("CTX_DEMO", name, "BASIC_STOPLIST"), -1);
    }

    private static void dazu(Map<String, Object> antwort, List<Object> neu, int klasse) {
        List<List<Object>> z = zeilen(antwort);
        int stelle = 0;
        for (int i = 0; i < z.size(); i++) {
            List<Object> x = z.get(i);
            if ("CTX_DEMO".equals(x.get(0)) && (klasse < 0 || x.get(klasse).equals(neu.get(klasse))) && ((String) x.get(1)).compareTo((String) neu.get(1)) < 0) {
                stelle = i + 1;
            }
        }
        z.add(stelle, neu);
        antwort.put("zeilen", z);
    }

    /** Die Zeilen einer Antwort als neue Liste. */
    @SuppressWarnings("unchecked")
    static List<List<Object>> zeilen(Map<String, Object> antwort) {
        return new ArrayList<>((List<List<Object>>) antwort.get("zeilen"));
    }

    @SuppressWarnings("unchecked")
    static List<List<Object>> spalten(Map<String, Object> antwort) {
        return (List<List<Object>>) antwort.get("spalten");
    }

    /** Eine Spalte mit Text. */
    static List<Object> text(String name) {
        return List.of(name, BigDecimal.valueOf(Types.VARCHAR), "VARCHAR2");
    }

    static Map<String, Object> antwort(List<List<Object>> spalten, List<List<Object>> zeilen) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("spalten", spalten);
        m.put("zeilen", zeilen);
        return m;
    }
}
