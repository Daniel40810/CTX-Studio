package com.dan.ctxstudio.film;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;

import com.dan.ctxstudio.modules.console.SqlConsoleModule;
import com.dan.ctxstudio.ui.FButton;
import com.dan.ctxstudio.ui.FGlassPanel;

/**
 * E10 „SQL-Konsole“: Anweisung unter dem Cursor, Vorlage, Volltext in einer gewöhnlichen Abfrage, PL/SQL mit Ausgabe, eine
 * Fehlermeldung. Alles hier ist aufgezeichnet, nachgestellt ist nichts.
 */
final class FilmE10 extends Regie {

    private static final String KATEGORIEN = """
            SELECT k.name AS kategorie, COUNT(*) AS meldungen
              FROM meldung m JOIN kategorie k ON k.id = m.kategorie_soll
             WHERE CONTAINS(m.text, 'hafen') > 0
             GROUP BY k.name
             ORDER BY meldungen DESC""";
    private static final String BLOCK = """
            DECLARE
              n NUMBER;
            BEGIN
              FOR w IN (SELECT column_value AS wort
                          FROM TABLE(sys.odcivarchar2list('Sturm', 'Nebel', 'Hafen', 'Lotse', 'Kutter'))) LOOP
                n := ctx_query.count_hits('MELDUNG_IX', w.wort);
                dbms_output.put_line(RPAD(w.wort, 8) || n || ' Meldungen');
              END LOOP;
            END;""";
    private static final String FALSCH = """
            SELECT id, text
              FROM meldung
             WHERE CONTAINS(text, 'sturm AND') > 0""";

    private FilmE10(File ziel, File heim) {
        super(ziel, heim);
    }

    public static void main(String[] args) throws Exception {
        start(() -> new FilmE10(ordner("film.ziel"), ordner("film.heim")));
    }

    @Override
    protected List<String> mitschnitte() {
        return List.of("mitschnitt.jsonl", "mitschnitt_staffel3.jsonl");
    }

    @Override
    void drehen() throws Exception {
        verbinden();
        modul("console");
        SqlConsoleModule m = module("console");
        JTextComponent editor = teil(m, "editor");
        JTable ergebnis = teil(m, "resultTable");
        JTabbedPane reiter = teil(m, "tabs");
        parken();
        ruhe(500);
        bild("start");
        ort("anweisung", zeilen(editor, 1, 4));
        ort("ergebnis", reiter);

        // ---- die Anweisung unter dem Cursor
        anklicken("cursor", zeilen(editor, 2, 2));
        starten("alle", m, editor);
        ort("zeilen", tabellenzeile(ergebnis, 0).union(tabellenzeile(ergebnis, 5)));
        ort("auskunft", (Component) teil(m, "info"));

        // ---- eine Vorlage
        Container karte = SwingUtilities.getAncestorOfClass(FGlassPanel.class, editor);
        FButton fehler = schalter(karte, "Fehler", FButton.class);
        ort("vorlagen", fehler.getParent());
        anklicken("vorlage", fehler);
        ruhe(300);
        parken();
        bild("vorlage");
        ort("angehaengt", zeilen(editor, 6, 8));
        starten("fehler", m, editor);
        ort("fehlerzeilen", tabellenzeile(ergebnis, 0).union(tabellenzeile(ergebnis, 2)));

        // ---- Volltext in einer gewöhnlichen Abfrage
        schreibe("tippen_kategorien", editor, KATEGORIEN, 6);
        ort("contains", zeilen(editor, 3, 3));
        starten("kategorien", m, editor);
        ort("vorn", tabellenzeile(ergebnis, 0));
        ort("csv", knopf("CSV"));

        // ---- PL/SQL
        schreibe("tippen_block", editor, BLOCK, 10);
        starten("ausgabe", m, editor);
        JTextComponent ausgabe = teil(m, "output");
        ort("ausgabezeilen", zeilen(ausgabe, 4, 8));
        ort("reiter_ausgabe", reiter(reiter, "Ausgabe"));
        System.out.println(ausgabe.getText());

        // ---- eine Fehlermeldung
        schreibe("tippen_falsch", editor, FALSCH, 5);
        ort("falsch", zeilen(editor, 3, 3));
        starten("meldung", m, editor);
        ort("meldungszeilen", zeilen(ausgabe, 1, 3));
        System.out.println(ausgabe.getText());
    }

    /** Strg+Eingabe im Editor; danach das Bild. */
    private void starten(String name, SqlConsoleModule m, JTextComponent editor) throws Exception {
        bild("vor_" + name);
        strg(editor, KeyEvent.VK_ENTER);
        ruhe(400);
        bild(name);
        System.out.println(name + ": " + holen(() -> ((JLabel) teil(m, "info")).getText()));
    }

    /** Die Fläche dieser Zeilen (ab 1 gezählt), so breit wie ihr längster Text. */
    private static Rectangle zeilen(JTextComponent feld, int von, int bis) throws Exception {
        return holen(() -> {
            String[] z = feld.getText().replace("\r", "").split("\n", -1);
            Rectangle r = null;
            int anfang = 0;
            for (int i = 1; i <= Math.min(bis, z.length); i++) {
                if (i >= von) {
                    int leer = z[i - 1].length() - z[i - 1].stripLeading().length();
                    Rectangle a = feld.modelToView2D(anfang + leer).getBounds();
                    Rectangle b = a.union(feld.modelToView2D(anfang + z[i - 1].length()).getBounds());
                    r = r == null ? b : r.union(b);
                }
                anfang += z[i - 1].length() + 1;
            }
            return flaeche(feld, r.intersection(((javax.swing.JComponent) feld).getVisibleRect()));
        });
    }
}
