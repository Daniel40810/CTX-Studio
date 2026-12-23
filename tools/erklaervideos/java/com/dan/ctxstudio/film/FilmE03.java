package com.dan.ctxstudio.film;

import java.awt.Component;
import java.awt.Window;
import java.io.File;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.JComboBox;
import javax.swing.JTable;
import javax.swing.text.JTextComponent;

import com.dan.ctxstudio.model.SyncMode;
import com.dan.ctxstudio.modules.index.IndexManagerModule;

/**
 * E03 „Index anlegen“: Assistent öffnen, Tabelle, Name, Preferences, Synchronisation, anlegen.
 *
 * <p>Der Mitschnitt liest nur; ein Index entsteht darin nicht. Was die Datenbank zum neuen Index antwortet, ist deshalb
 * hier aus aufgezeichneten Antworten zusammengesetzt ({@link #nachstellen()}): so viele Dokumente, wie die Tabelle Zeilen
 * hat, und die Einstellungen eines Index mit denselben Preferences.</p>
 */
final class FilmE03 extends Regie {

    private static final String TABELLE = "LOGBUCH_EINTRAG";
    private static final String INDEX = "LOGBUCH_EINTRAG_IX";

    private FilmE03(File ziel, File heim) {
        super(ziel, heim);
    }

    public static void main(String[] args) throws Exception {
        start(() -> new FilmE03(ordner("film.ziel"), ordner("film.heim")));
    }

    @Override
    void drehen() throws Exception {
        kataloge();
        verbinden();
        modul("index");
        IndexManagerModule m = module("index");
        edt(() -> m.openIndex("LOGBUCH_IX"));
        ruhig();
        parken();
        ruhe(1500);
        bild("liste");
        JTable tabelle = teil(m, "table");
        ort("tabelle", tabelle.getParent().getParent());
        ort("synchron", knopf("Sync"));

        // ---- Assistent
        anklicken("neu", knopf("Neu"));
        Window w = naechstes(null);
        ruhig();
        parken();
        bild("neu");
        ort("assistent", w);
        JTextComponent vorschau = teil(w, "preview");
        ort("vorschau", vorschau.getParent().getParent());
        JComboBox<?> tab = teil(w, "table");
        waehle("tabelle_wahl", tab, TABELLE);
        ruhig();
        bild("tabelle_wahl");
        ort("spalte", (Component) teil(w, "column"));
        JTextComponent name = teil(w, "name");
        ort("name", name);
        edt(() -> {
            name.requestFocusInWindow();
            name.selectAll();
        });
        ruhe(150);
        bild("name_markiert");
        tippe("name_tippen", name, INDEX);

        // ---- Preferences
        Map<String, JComboBox<?>> einstellungen = teil(w, "prefs");
        waehle("lexer", einstellungen.get("LEXER"), "CTX_DEMO.CD_LEXER_DE");
        waehle("wortliste", einstellungen.get("WORDLIST"), "CTX_DEMO.CD_WORTLISTE_DE");
        waehle("stoppwoerter", einstellungen.get("STOPLIST"), "CTX_DEMO.CD_STOPP_DE");

        // ---- Synchronisation
        JComboBox<?> sync = teil(w, "sync");
        edt(() -> ((javax.swing.JComponent) sync.getParent()).scrollRectToVisible(new java.awt.Rectangle(0, sync.getY() - 170, 10, 460)));
        ruhe(300);
        bild("unten");
        waehle("sync", sync, SyncMode.ON_COMMIT);
        String befehl = holen(vorschau::getText);
        System.out.println(befehl);

        // ---- Anlegen
        nachstellen();
        anklicken("anlegen", knopf("Index anlegen"));
        ruhig();
        edt(() -> m.openIndex(INDEX));
        ruhig();
        parken();
        ruhe(1500);
        bild("angelegt");
        for (int i = 0; i < tabelle.getRowCount(); i++) {
            int z = i;
            if (INDEX.equals(String.valueOf(holen(() -> tabelle.getValueAt(z, 0))))) {
                ort("zeile", tabellenzeile(tabelle, i));
            }
        }
        ort("dokumente", (Component) teil(m, "cardDocs"));
        ort("offen", (Component) teil(m, "cardPending"));
    }

    // ------------------------------------------------------------------ Antworten der Datenbank

    /** Was der Assistent zum Auswählen liest, aus denselben Zeilen in anderer Reihenfolge. */
    private void kataloge() {
        datenbank.setze("SELECT table_name FROM user_tables WHERE table_name NOT LIKE 'DR$%' UNION SELECT view_name FROM user_views ORDER BY 1", List.of(),
                datenbank.antwort("SELECT table_name FROM user_tables WHERE table_name NOT LIKE 'DR$%'", List.of()));
        Map<String, Object> pref = datenbank.antwort("SELECT pre_owner, pre_name, pre_class, pre_object FROM ctx_preferences WHERE pre_owner IN (USER, 'CTXSYS') AND", List.of());
        List<List<Object>> zeilen = zeilen(pref);
        zeilen.sort(Comparator.comparing((List<Object> z) -> (String) z.get(2)).thenComparing(z -> "CTXSYS".equals(z.get(0)) ? 1 : 0).thenComparing(z -> (String) z.get(1)));
        datenbank.setze("SELECT pre_owner, pre_name, pre_class, pre_object FROM ctx_preferences "
                + "WHERE pre_owner IN (USER, 'CTXSYS') ORDER BY pre_class, DECODE(pre_owner, USER, 0, 1), pre_name", List.of(), antwort(spalten(pref), zeilen));
        namen("SELECT spl_owner || '.' || spl_name FROM ctx_stoplists WHERE spl_owner IN (USER, 'CTXSYS') ORDER BY DECODE(spl_owner, USER, 0, 1), spl_name",
                "SELECT spl_owner, spl_name, spl_type FROM ctx_stoplists");
        namen("SELECT sgp_owner || '.' || sgp_name FROM ctx_section_groups WHERE sgp_owner IN (USER, 'CTXSYS') ORDER BY DECODE(sgp_owner, USER, 0, 1), sgp_name",
                "SELECT sgp_owner, sgp_name, sgp_type FROM ctx_section_groups");
        for (String t : new String[] {"CLUSTER_DOK", TABELLE}) {
            List<List<Object>> s = new ArrayList<>();
            for (List<Object> x : spalten(datenbank.antwort("SELECT * FROM \"" + t + "\"", List.of()))) {
                s.add(List.of(x.get(0), x.get(2)));
            }
            datenbank.setze("SELECT column_name, data_type FROM user_tab_columns WHERE table_name = ? ORDER BY column_id", List.of(t),
                    antwort(List.of(text("COLUMN_NAME"), text("DATA_TYPE")), s));
        }
    }

    private void namen(String frage, String aus) {
        List<List<Object>> z = new ArrayList<>();
        zeilen(datenbank.antwort(aus, List.of())).forEach(x -> z.add(List.of(x.get(0) + "." + x.get(1))));
        datenbank.setze(frage, List.of(), antwort(List.of(text("NAME")), z));
    }

    /** Die Antworten nach dem Anlegen: der Index steht in der Liste und hat die Einstellungen von MELDUNG_IX (gleiche Preferences). */
    private void nachstellen() {
        BigDecimal anzahl = BigDecimal.valueOf(zeilen(datenbank.antwort("SELECT * FROM \"" + TABELLE + "\"", List.of())).size());
        Map<String, Object> liste = datenbank.antwort("SELECT ci.*, ui.status AS ui_status", List.of());
        List<List<Object>> z = zeilen(liste);
        List<Object> neu = new ArrayList<>(z.stream().filter(x -> "MELDUNG_IX".equals(x.get(1))).findFirst().orElseThrow());
        List<String> s = spalten(liste).stream().map(x -> (String) x.get(0)).toList();
        neu.set(s.indexOf("IDX_NAME"), INDEX);
        neu.set(s.indexOf("IDX_TABLE"), TABELLE);
        neu.set(s.indexOf("IDX_DOCID_COUNT"), anzahl);
        neu.set(s.indexOf("IDX_SYNC_TYPE"), "ON COMMIT");
        z.add(neu);
        z.sort(Comparator.comparing(x -> (String) x.get(1)));
        liste.put("zeilen", z);
        for (String f : new String[] {"SELECT ixo_class, ixo_object FROM ctx_user_index_objects WHERE ixo_index_name = ? ORDER BY ixo_class",
                "SELECT ixv_class, ixv_attribute, ixv_value FROM ctx_user_index_values WHERE ixv_index_name = ? ORDER BY ixv_class, ixv_attribute"}) {
            datenbank.setze(f, List.of(INDEX), datenbank.antwort(f, List.of("MELDUNG_IX")));
        }
    }

    @SuppressWarnings("unchecked")
    private static List<List<Object>> zeilen(Map<String, Object> antwort) {
        return new ArrayList<>((List<List<Object>>) antwort.get("zeilen"));
    }

    @SuppressWarnings("unchecked")
    private static List<List<Object>> spalten(Map<String, Object> antwort) {
        return (List<List<Object>>) antwort.get("spalten");
    }

    /** Eine Spalte mit Text. */
    private static List<Object> text(String name) {
        return List.of(name, BigDecimal.valueOf(java.sql.Types.VARCHAR), "VARCHAR2");
    }

    private static Map<String, Object> antwort(List<List<Object>> spalten, List<List<Object>> zeilen) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("spalten", spalten);
        m.put("zeilen", zeilen);
        return m;
    }
}
