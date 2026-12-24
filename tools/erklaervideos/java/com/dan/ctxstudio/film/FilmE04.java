package com.dan.ctxstudio.film;

import java.awt.Component;
import java.awt.Container;
import java.io.File;
import java.util.List;

import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JRadioButton;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.text.JTextComponent;

import com.dan.ctxstudio.modules.docs.DocumentsModule;

/** E04 „Dokumente“: Dateien im Index, ihr Text, Tokens, Fundstellen, Snippet, Probleme. */
final class FilmE04 extends Regie {

    private FilmE04(File ziel, File heim) {
        super(ziel, heim);
    }

    public static void main(String[] args) throws Exception {
        start(() -> new FilmE04(ordner("film.ziel"), ordner("film.heim")));
    }

    @Override
    void drehen() throws Exception {
        verbinden();
        modul("docs");
        DocumentsModule m = module("docs");
        JComboBox<?> index = teil(m, "indexCombo");
        JTable liste = teil(m, "listTable");
        JTextComponent suche = teil(m, "queryField");
        JTabbedPane reiter = teil(m, "tabs");
        JComboBox<?> zustand = teil(m, "statusCombo");
        edt(() -> m.open("LEUCHTTURM_IX", null, null));
        ruhig();
        parken();
        ruhe(500);
        bild("start");

        // ---- Dokument öffnen
        waehle("index", index, eintrag(index, "DOKUMENT_IX"));
        ruhig();
        bild("index");
        ort("liste", liste.getParent().getParent());
        ort("reiter", reiter);
        anklicken("word", tabellenzeile(liste, 2));
        ruhig();
        parken();
        bild("word");
        Container text = reiterteil(m, "textTab");
        anklicken("html", schalter(text, "HTML", JRadioButton.class));
        ruhig();
        parken();
        ruhe(400);
        bild("html");

        // ---- Tokens
        anklicken("tokens", reiter(reiter, "Tokens"));
        ruhig();
        parken();
        ruhe(400);
        bild("tokens");
        JTable tokens = teil(teil(m, "tokensTab"), "table");
        ort("zerlegt", tabellenzeile(tokens, 0).union(tabellenzeile(tokens, 2)));
        ort("hafenmeister", tabellenzeile(tokens, 17).union(tabellenzeile(tokens, 19)));

        // ---- Fundstellen: erst die PDF-Datei öffnen, denn das gewählte Dokument bleibt auch beim Filtern in der Liste
        anklicken("text", reiter(reiter, "Text"));
        ruhig();
        anklicken("pdf", tabellenzeile(liste, 0));
        ruhig();
        parken();
        ruhe(400);
        bild("pdf");
        ort("suche", suche);
        edt(() -> suche.setText(""));
        tippe("tippen", suche, "leuchtturm");
        robotEnter(suche);
        ruhig();
        ruhe(300);
        bild("gefunden");
        System.out.println("Gefunden: " + holen(() -> ((JLabel) teil(m, "listInfo")).getText()) + ", Zeilen " + liste.getRowCount());
        ort("treffer", tabellenzeile(liste, 0).union(tabellenzeile(liste, 1)));
        anklicken("markup", reiter(reiter, "Markup"));
        ruhig();
        parken();
        ruhe(400);
        bild("markup");
        ort("zaehler", (Component) teil(teil(m, "markupTab"), "counter"));
        AbstractButton weiter = teil(teil(m, "markupTab"), "next");
        for (int i = 1; i <= 3; i++) {
            anklicken("weiter" + i, weiter);
        }
        parken();
        bild("weiter3");
        anklicken("snippet", reiter(reiter, "Snippet"));
        ruhig();
        parken();
        ruhe(400);
        bild("snippet");
        ort("auszug", (Component) teil(teil(m, "snippetTab"), "rendered"));

        // ---- Drumherum
        List<Component> karten = List.of((Component) teil(m, "profile"), (Component) teil(m, "liveSql"));
        ort("steckbrief", karten.get(0).getParent().getParent());
        ort("befehl", karten.get(1).getParent().getParent());
        edt(() -> suche.setText(""));
        robotEnter(suche);
        ruhig();
        parken();
        bild("alle");
        waehle("probleme", zustand, "Nur Probleme");
        ruhig();
        bild("probleme");
        System.out.println("Probleme: " + holen(() -> ((JLabel) teil(m, "listInfo")).getText()));
        ort("listeninfo", (Component) teil(m, "listInfo"));
        ort("abfragen", knopf("Im Query-Labor"));
    }

    private static Container reiterteil(DocumentsModule m, String name) throws Exception {
        return teil(teil(m, name), "view");
    }
}
