package com.dan.ctxstudio.film;

import java.awt.Component;
import java.awt.Window;
import java.io.File;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JRadioButton;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.text.JTextComponent;

import com.dan.ctxstudio.modules.query.QueryLabModule;
import com.dan.ctxstudio.modules.thes.ThesaurusModule;

/**
 * E06 „Thesaurus“: Begriffe und Netz, Expansion mit Trefferzahlen, Übergabe ans Query-Labor, neuer Unterbegriff.
 *
 * <p>Gespeichert wird im Film nichts: Der Mitschnitt liest nur. Was die Datenbank nach dem Speichern antwortet, setzt
 * {@link #nachstellen()} aus der aufgezeichneten Antwort und dem neuen Begriff zusammen.</p>
 */
final class FilmE06 extends Regie {

    private static final String NEU = "BARKASSE";

    private FilmE06(File ziel, File heim) {
        super(ziel, heim);
    }

    public static void main(String[] args) throws Exception {
        start(() -> new FilmE06(ordner("film.ziel"), ordner("film.heim")));
    }

    @Override
    void drehen() throws Exception {
        verbinden();
        modul("query");
        modul("thes");
        ThesaurusModule m = module("thes");
        JTree baum = teil(m, "tree");
        JTabbedPane reiter = teil(m, "tabs");
        parken();
        ruhe(600);
        bild("start");
        ort("baum", baum.getParent().getParent());
        ort("schiffe", holen(() -> flaeche(baum, baum.getRowBounds(0).union(baum.getRowBounds(6)))));
        ort("karte", reiter);

        // ---- Netz
        anklicken("netz", reiter(reiter, "Netz"));
        ruhig();
        ruhe(2500);
        parken();
        bild("netz");
        anklicken("ganz", schalter(reiter, "Ganzer Thesaurus", JRadioButton.class));
        ruhe(3500);
        parken();
        bild("ganz");

        // ---- Expansion
        anklicken("expansion", reiter(reiter, "Expansion"));
        ruhig();
        parken();
        bild("expansion");
        Object ex = teil(m, "expansion");
        waehle("operator", teil(ex, "op"), "NT");
        waehle("ebene", teil(ex, "level"), 2);
        anklicken("expandieren", (Component) teil(ex, "runBtn"));
        ruhig();
        parken();
        ruhe(300);
        bild("expandieren");
        JTable woerter = teil(ex, "table");
        ort("woerter", tabellenzeile(woerter, 0).union(tabellenzeile(woerter, woerter.getRowCount() - 1)));
        JComboBox<?> index = teil(ex, "index");
        waehle("index", index, "MELDUNG_IX");
        anklicken("zaehlen", (Component) teil(ex, "countBtn"));
        ruhig();
        parken();
        bild("zaehlen");
        ort("zahlen", (Component) teil(ex, "hits"));
        System.out.println(holen(() -> ((JLabel) teil(ex, "hits")).getText()));

        // ---- Query-Labor
        anklicken("labor", (Component) teil(ex, "labBtn"));
        ruhig();
        QueryLabModule q = module("query");
        strg((Component) teil(q, "query"), java.awt.event.KeyEvent.VK_ENTER);
        ruhig();
        JTable treffer = teil(q, "hitTable");
        for (int i = 0; i < treffer.getRowCount(); i++) {
            int z = i;
            if (String.valueOf(holen(() -> treffer.getValueAt(z, 2))).contains("Frachter")) {
                edt(() -> treffer.setRowSelectionInterval(z, z));
                break;
            }
        }
        ruhig();
        parken();
        ruhe(300);
        bild("labor");
        ort("abfrage", (Component) teil(q, "query"));
        ort("dokument", (Component) teil(q, "rightTabs"));
        System.out.println(holen(() -> ((JLabel) teil(q, "resultInfo")).getText()));

        // ---- Neuer Begriff
        modul("thes");
        edt(() -> reiter.setSelectedIndex(0));
        ruhig();
        parken();
        bild("karte");
        Object karte = teil(m, "card");
        anklicken("beziehung", (Component) teil(karte, "addBtn"));
        Window w = naechstes(null);
        parken();
        bild("beziehung");
        ort("dialog", w);
        waehle("art", teil(w, "type"), "NT – Unterbegriff");
        JComboBox<?> begriff = teil(w, "target");
        ort("begriff", begriff);
        JTextComponent feld = (JTextComponent) begriff.getEditor().getEditorComponent();
        edt(() -> feld.setText(""));
        tippe("tippen", feld, "Barkasse");
        anklicken("dazu", knopf("Hinzufügen"));
        ruhig();
        parken();
        bild("dazu");
        ort("befehl", ((Component) teil(m, "ddl")).getParent().getParent());
        edt(() -> reiter.setSelectedIndex(2));
        ruhe(3500);
        bild("netz_neu");
        nachstellen();
        anklicken("speichern", (Component) teil(m, "saveBtn"));
        ruhig();
        ruhe(3500);
        parken();
        bild("speichern");
        System.out.println("Fertig: " + holen(() -> ((JLabel) teil(m, "listInfo")).getText()));
    }

    /** Die Antworten nach dem Speichern: derselbe Thesaurus mit einem Unterbegriff mehr. */
    private void nachstellen() {
        Map<String, Object> liste = datenbank.antwort("SELECT t.ths_name, (SELECT COUNT(*)", List.of());
        liste.put("zeilen", List.of(Arrays.asList("KUESTE", BigDecimal.valueOf(21))));
        Map<String, Object> begriffe = datenbank.antwort("SELECT thp_phrase, thp_qualifier, thp_scope_note", List.of("KUESTE"));
        @SuppressWarnings("unchecked") List<List<Object>> z = new ArrayList<>((List<List<Object>>) begriffe.get("zeilen"));
        z.add(1, Arrays.asList(NEU, null, null));
        begriffe.put("zeilen", z);
        Map<String, Object> alles = datenbank.antwort("DECLARE d CLOB; BEGIN ctx_thes.export_thesaurus(", List.of("KUESTE"));
        @SuppressWarnings("unchecked") Map<String, Object> aus = new LinkedHashMap<>((Map<String, Object>) alles.get("aus"));
        aus.put("2", ((String) aus.get("2")).replace("DEICH\n  RT  WARFT", NEU + "\n  BT  SCHIFF\nDEICH\n  RT  WARFT")
                .replace("  NT  FRACHTER\n", "  NT  FRACHTER\n  NT  " + NEU + "\n"));
        alles.put("aus", aus);
    }
}
