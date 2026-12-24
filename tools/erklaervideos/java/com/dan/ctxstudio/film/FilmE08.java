package com.dan.ctxstudio.film;

import java.awt.Component;
import java.awt.Rectangle;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.text.JTextComponent;

import com.dan.ctxstudio.model.ClusterSet;
import com.dan.ctxstudio.model.RuleIndex;
import com.dan.ctxstudio.modules.classify.ClassifyModule;

/**
 * E08 „Klassifikation“: eine Meldung zuordnen, zwei Klassifikatoren an Meldungen messen, die sie nicht kennen, Gruppen ansehen.
 * Alles hier ist aufgezeichnet, nachgestellt ist nichts; trainiert und geclustert wird im Film nicht.
 */
final class FilmE08 extends Regie {

    private static final String MELDUNG = "Der Kutter bringt frische Krabben und Schollen zur Fischauktion nach Büsum.";
    /** Der Kreis mit 29 Meldungen, davon 26 über Fähren. */
    private static final long KREIS = 13;

    private FilmE08(File ziel, File heim) {
        super(ziel, heim);
    }

    public static void main(String[] args) throws Exception {
        start(() -> new FilmE08(ordner("film.ziel"), ordner("film.heim")));
    }

    @Override
    protected List<String> mitschnitte() {
        return List.of("mitschnitt.jsonl", "mitschnitt_staffel3.jsonl");
    }

    @Override
    void drehen() throws Exception {
        // die Namen der Kategorien, wie sie der Knopf „Namen“ einstellt; gelesen wird die ganze Tabelle KATEGORIE
        Files.writeString(new File(heim, ".ctxstudio/klassifikation.properties").toPath(),
                "CTX_DEMO.names.KLASSE_REGEL_IX=KATEGORIE|ID|NAME\nCTX_DEMO.names.KLASSE_SVM_IX=KATEGORIE|ID|NAME\n"
                        + "CTX_DEMO.names.CTXS_PRUEF_DB_RX=\n");
        List<List<Object>> namen = Nachgestellt.zeilen(datenbank.antwort("SELECT * FROM \"KATEGORIE\"", List.of())).stream().map(z -> z.subList(0, 2)).toList();
        datenbank.setze("SELECT ID, NAME FROM KATEGORIE", List.of(), Nachgestellt.antwort(List.of(Arrays.asList("ID", new BigDecimal(2), "NUMBER"), Nachgestellt.text("NAME")), namen));
        verbinden();
        modul("classify");
        ClassifyModule m = module("classify");
        JTree baum = teil(m, "tree");
        JTabbedPane reiter = teil(m, "tabs");
        parken();
        ruhe(500);
        bild("start");
        ort("liste", baum.getParent().getParent());

        // ---- Regeln
        anklicken("regeln", klassifikator(baum, "KLASSE_REGEL_IX"));
        ruhig();
        parken();
        ruhe(400);
        bild("regeln");
        Object rt = teil(m, "rulesTab");
        ort("regelliste", ((Component) teil(rt, "table")).getParent().getParent());

        // ---- eine Meldung zuordnen
        Object mt = teil(m, "matchesTab");
        anklicken("matches", reiter(reiter, "MATCHES"));
        ruhig();
        waehle("quelle", teil(mt, "source"), "MELDUNG_IX");
        ruhig();
        parken();
        bild("quelle");
        JTextComponent text = teil(mt, "text");
        ort("textfeld", text.getParent().getParent());
        schreibe("tippen", text, MELDUNG, 3);
        anklicken("pruefen", (Component) teil(mt, "runBtn"));
        ruhig();
        parken();
        ruhe(400);
        bild("pruefen");
        ort("ergebnis", (Component) teil(mt, "summary"));
        JTable treffer = teil(mt, "table");
        ort("regel", tabellenzeile(treffer, 0));
        ort("wort", ((JComponent) teil(mt, "markup")).getParent().getParent());

        // ---- auswerten
        Object et = teil(m, "evalTab");
        anklicken("auswertung", reiter(reiter, "Auswertung"));
        ruhig();
        parken();
        bild("auswertung");
        edt(() -> nimm(et, "source", "MELDUNG_IX"));
        ruhig();
        parken();
        bild("vorbereitet");
        JTextComponent filter = teil(et, "filter");
        ort("filter", filter);
        schreibe("filter_tippen", filter, "d.TEIL = 'TEST'", 1);
        JTabbedPane ergebnis = teil(et, "results");
        edt(() -> ergebnis.setSelectedIndex(1));
        ruhe(200);
        bild("bereit");
        anklicken("auswerten", (Component) teil(et, "runBtn"));
        ruhig();
        parken();
        ruhe(500);
        bild("auswerten");
        ort("zahlen", (Component) teil(et, "kpi"));
        ort("matrix", (Component) teil(et, "matrix"));

        // ---- der zweite Klassifikator
        anklicken("svm", klassifikator(baum, "KLASSE_SVM_IX"));
        ruhig();
        edt(() -> {
            nimm(et, "source", "MELDUNG_IX");
            ((JTextComponent) offen(et, "filter")).setText("d.TEIL = 'TEST'");
        });
        ruhig();
        parken();
        ruhe(300);
        bild("svm");
        anklicken("auswerten_svm", (Component) teil(et, "runBtn"));
        ruhig();
        parken();
        ruhe(500);
        bild("auswerten_svm");

        // ---- Gruppen
        Object ct = teil(m, "clusterTab");
        edt(() -> nimm(ct, "source", "MELDUNG_IX"));
        ruhig();
        anklicken("gruppen", zweig(baum, u -> u instanceof String[]));
        ruhig();
        parken();
        ruhe(600);
        bild("gruppen");
        Component karte = teil(ct, "map");
        ort("karte", karte);
        Rectangle kreis = kreis(ct, karte);
        anklicken("kreis", kreis);
        ruhig();
        parken();
        ruhe(300);
        bild("kreis");
        ort("begriffe", (Component) teil(ct, "terms"));
        ort("meldungen", ((Component) teil(ct, "docTable")).getParent().getParent());

        // ---- Training
        Object tt = teil(m, "trainTab");
        edt(() -> nimm(tt, "source", "MELDUNG_IX"));
        ruhig();
        anklicken("training", reiter(reiter, "Training"));
        ruhig();
        parken();
        ruhe(400);
        bild("training");
        ort("formular", (Component) tt);
        ort("befehl", ((Component) teil(m, "ddl")).getParent().getParent());
        System.out.println(((JTextComponent) teil(m, "ddl")).getText());
    }

    private static Rectangle klassifikator(JTree baum, String index) throws Exception {
        return zweig(baum, u -> u instanceof RuleIndex r && r.index.equals(index));
    }

    private static Object offen(Object von, String name) {
        try {
            return teil(von, name);
        } catch (Exception x) {
            throw new IllegalStateException(x);
        }
    }

    /** Stellt eine Auswahlliste ohne Mausweg um, wo der Film ihn überspringt. */
    private static void nimm(Object tab, String liste, String text) {
        JComboBox<?> b = (JComboBox<?>) offen(tab, liste);
        for (int i = 0; i < b.getItemCount(); i++) {
            if (text.equals(String.valueOf(b.getItemAt(i)))) {
                b.setSelectedIndex(i);
                return;
            }
        }
        throw new IllegalArgumentException(text + " steht nicht zur Wahl");
    }

    /** Der Kreis der Karte: Das Programm rechnet Mitte und Maßstab beim Malen aus. */
    private static Rectangle kreis(Object tab, Component karte) throws Exception {
        ClusterSet.Cluster c = holen(() -> ((ClusterSet) offen(tab, "set")).clusters.get(KREIS));
        double mass = teil(karte, "scale");
        double x = (double) teil(karte, "cx") + (double) teil(c, "x") * mass;
        double y = (double) teil(karte, "cy") + (double) teil(c, "y") * mass;
        double r = (double) teil(c, "r") * mass;
        System.out.println("Kreis " + c.id + ": " + c.size + " Meldungen");
        return flaeche(karte, new Rectangle((int) (x - r), (int) (y - r), (int) (2 * r), (int) (2 * r)));
    }
}
