package com.dan.ctxstudio.film;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.io.File;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.text.JTextComponent;

import com.dan.ctxstudio.modules.query.OperatorPalette;
import com.dan.ctxstudio.modules.query.QueryLabModule;

/** E02 „Suchen im Query-Labor“: Index wählen, Abfrage tippen, Treffer und Fundstellen, unscharf suchen, Explain, Treffer zählen. */
final class FilmE02 extends Regie {

    private FilmE02(File ziel, File heim) {
        super(ziel, heim);
    }

    public static void main(String[] args) throws Exception {
        start(() -> new FilmE02(ordner("film.ziel"), ordner("film.heim")));
    }

    @Override
    void drehen() throws Exception {
        verbinden();
        modul("query");
        QueryLabModule m = module("query");
        JTextComponent abfrage = teil(m, "query");
        JTable treffer = teil(m, "hitTable");
        JComboBox<?> index = teil(m, "indexCombo");
        JTabbedPane reiter = teil(m, "rightTabs");
        Component info = teil(m, "resultInfo");
        parken();
        ort("abfrage", abfrage);
        ort("treffer", treffer.getParent().getParent());
        ort("reiter", reiter);
        ort("info", info);
        bild("leer");

        // ---- Suchen
        Object dossier = holen(() -> {
            for (int i = 0; i < index.getItemCount(); i++) {
                if (String.valueOf(index.getItemAt(i)).startsWith("ORT_DOSSIER_IX")) {
                    return index.getItemAt(i);
                }
            }
            throw new IllegalStateException("ORT_DOSSIER_IX steht nicht zur Wahl");
        });
        waehle("index", index, dossier);
        ruhig();
        bild("index");
        edt(abfrage::selectAll);
        punkt("schreibstelle", abfrage, 60, 14);
        tippe("tippen", abfrage, "leuchtturm AND (insel OR hafen)");
        strg(abfrage, KeyEvent.VK_ENTER);
        bild("gefunden");
        System.out.println("Treffer: " + holen(() -> treffer.getRowCount()) + "  " + holen(() -> ((javax.swing.JLabel) info).getText()));
        ort("score", holen(() -> flaeche(treffer, treffer.getCellRect(0, 0, true).union(treffer.getCellRect(Math.min(4, treffer.getRowCount() - 1), 0, true)))));
        anklicken("zweiter", tabellenzeile(treffer, 1));
        ruhig();
        parken();
        bild("zweiter");

        // ---- Unscharf
        edt(() -> abfrage.setText(""));
        ruhe(100);
        bild("geleert");
        OperatorPalette palette = holen(() -> alle((Container) m.getView(), OperatorPalette.class)).get(0);
        ort("palette", palette);
        JComponent unscharf = null;
        for (Component c : palette.getComponents()) {
            if ("?Fuzzy".equals(teil(c, "label"))) {
                unscharf = (JComponent) c;
            }
        }
        anklicken("unscharf", unscharf);
        parken();
        tippe("vertippt", abfrage, "leuchturm");
        strg(abfrage, KeyEvent.VK_ENTER);
        bild("trotzdem");
        System.out.println("Unscharf: " + holen(() -> treffer.getRowCount()));

        // ---- Explain
        edt(() -> abfrage.setText("leuchtturm AND (insel OR hafen)"));
        strg(abfrage, KeyEvent.VK_ENTER);
        Component explain = knopf("Explain");
        ort("explain_knopf", explain);
        bild("vor_explain");
        edt(((javax.swing.AbstractButton) explain)::doClick);
        ruhig();
        bild("explain");
        ort("baum", (Component) teil(m, "explainTree"));
        Component zaehlen = knopf("Treffer zählen");
        ort("zaehlen_knopf", zaehlen);
        edt(((javax.swing.AbstractButton) zaehlen)::doClick);
        ruhig();
        bild("gezaehlt");
        System.out.println(holen(() -> ((javax.swing.JLabel) info).getText()));
    }
}
