package com.dan.ctxstudio.film;

import java.awt.Component;
import java.awt.Window;
import java.io.File;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import javax.swing.JComboBox;
import javax.swing.JTable;
import javax.swing.text.JTextComponent;

import com.dan.ctxstudio.model.SyncMode;
import com.dan.ctxstudio.modules.index.IndexManagerModule;

/**
 * E03 „Index anlegen“: Assistent öffnen, Tabelle, vorgeschlagener Name, Preferences, Synchronisation, anlegen.
 *
 * <p>Der Mitschnitt liest nur; ein Index entsteht darin nicht. Was die Datenbank zum neuen Index antwortet, ist deshalb
 * hier aus aufgezeichneten Antworten zusammengesetzt ({@link #nachstellen()}): so viele Dokumente, wie die Tabelle Zeilen
 * hat, und die Einstellungen eines Index mit denselben Preferences.</p>
 */
final class FilmE03 extends Regie {

    private static final String TABELLE = "LOGBUCH_EINTRAG";
    private static final String INDEX = "LOGBUCH_EINTRAG_TXT_IDX";

    private FilmE03(File ziel, File heim) {
        super(ziel, heim);
    }

    public static void main(String[] args) throws Exception {
        start(() -> new FilmE03(ordner("film.ziel"), ordner("film.heim")));
    }

    @Override
    void drehen() throws Exception {
        Nachgestellt.kataloge(datenbank);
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
        if (!INDEX.equals(holen(name::getText))) {
            throw new IllegalStateException("Vorgeschlagen ist " + holen(name::getText));
        }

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

    /** Die Antworten nach dem Anlegen: der Index steht in der Liste und hat die Einstellungen von MELDUNG_IX (gleiche Preferences). */
    private void nachstellen() {
        BigDecimal anzahl = BigDecimal.valueOf(Nachgestellt.zeilen(datenbank.antwort("SELECT * FROM \"" + TABELLE + "\"", List.of())).size());
        Map<String, Object> liste = datenbank.antwort("SELECT ci.*, ui.status AS ui_status", List.of());
        List<List<Object>> z = Nachgestellt.zeilen(liste);
        List<Object> neu = new ArrayList<>(z.stream().filter(x -> "MELDUNG_IX".equals(x.get(1))).findFirst().orElseThrow());
        List<String> s = Nachgestellt.spalten(liste).stream().map(x -> (String) x.get(0)).toList();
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
}
