package com.dan.ctxstudio.film;

import java.awt.Component;
import java.io.File;
import java.util.List;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.text.JTextComponent;

import com.dan.ctxstudio.model.EntityPolicy;
import com.dan.ctxstudio.model.SentimentClassifier;
import com.dan.ctxstudio.modules.text.TextAnalysisModule;

/**
 * E09 „Textanalyse“: Entitäten mit eigenen Regeln und mit denen von Oracle, danach die Stimmung von 40 Bewertungen und ihre
 * Auswertung. Alles hier ist aufgezeichnet, nachgestellt ist nichts.
 */
final class FilmE09 extends Regie {

    private static final String SATZ = "Kutter Hanna, MS Seefalke und SK Anneliese trafen sich am 24.12.2026 vor Husum. Das Leuchtfeuer Iso W 4s war gut zu sehen.";
    private static final String MELDUNG = "Fuel prices rose by 12% in January, the shipping company Baltic Lines Inc. said in London.";
    private static final String BEWERTUNGEN = "CTXS_PRUEF_SA_IX";

    private FilmE09(File ziel, File heim) {
        super(ziel, heim);
    }

    public static void main(String[] args) throws Exception {
        start(() -> new FilmE09(ordner("film.ziel"), ordner("film.heim")));
    }

    @Override
    protected List<String> mitschnitte() {
        return List.of("mitschnitt.jsonl", "mitschnitt_staffel3.jsonl");
    }

    @Override
    void drehen() throws Exception {
        verbinden();
        modul("textanalyse");
        TextAnalysisModule m = module("textanalyse");
        JTree baum = teil(m, "tree");
        JTabbedPane reiter = teil(m, "tabs");
        parken();
        ruhe(500);
        bild("start");
        ort("liste", baum.getParent().getParent());

        // ---- die Regeln von Oracle
        Object tt = teil(m, "testTab");
        anklicken("englisch", regelwerk(baum, "CD_ENTITAETEN_EN"));
        ruhig();
        parken();
        ruhe(300);
        bild("englisch");
        anklicken("test", reiter(reiter, "Test"));
        ruhig();
        parken();
        bild("test");
        JTextComponent text = teil(tt, "text");
        ort("textfeld", text.getParent().getParent());
        schreibe("tippen_en", text, MELDUNG, 3);
        extrahiere("extrahieren_en", tt);

        // ---- eigene Regeln
        anklicken("eigene", regelwerk(baum, "CD_ENTITAETEN_DE"));
        ruhig();
        edt(() -> reiter.setSelectedIndex(0));
        parken();
        ruhe(300);
        bild("eigene");
        JTable regeln = teil(teil(m, "rulesTab"), "table");
        ort("regelliste", tabellenzeile(regeln, 0).union(tabellenzeile(regeln, regeln.getRowCount() - 1)));
        anklicken("zurueck", reiter(reiter, "Test"));
        ruhig();
        parken();
        bild("zurueck");
        schreibe("tippen_de", text, SATZ, 4);
        extrahiere("extrahieren_de", tt);

        // ---- Stimmung
        Object st = teil(m, "saTest");
        JTabbedPane sa = teil(m, "saTabs");
        edt(() -> sa.setSelectedComponent((Component) offen(m, "saTest")));
        anklicken("stimmung", zweig(baum, u -> u instanceof SentimentClassifier k && k.standard()));
        ruhig();
        parken();
        ruhe(400);
        bild("stimmung");
        System.out.println("Quelle: " + ((JComboBox<?>) teil(st, "source")).getSelectedItem());
        anklicken("bewerten", (Component) teil(st, "runBtn"));
        ruhig();
        parken();
        ruhe(500);
        bild("bewerten");
        JTable werte = teil(st, "table");
        ort("werte", werte.getParent().getParent());
        ort("summe", (Component) teil(st, "summary"));
        System.out.println(((JLabel) teil(st, "summary")).getText());
        JTextComponent thema = teil(st, "topic");
        ort("thema", thema);
        tippe("thema_tippen", thema, "staff");
        anklicken("bewerten_thema", (Component) teil(st, "runBtn"));
        ruhig();
        edt(() -> werte.scrollRectToVisible(werte.getCellRect(0, 0, true)));
        parken();
        ruhe(500);
        bild("bewerten_thema");
        System.out.println(((JLabel) teil(st, "summary")).getText());

        // ---- Auswertung
        Object et = teil(m, "saEval");
        Object quelle = teil(et, "src");
        edt(() -> {
            JComboBox<?> b = (JComboBox<?>) offen(quelle, "source");
            for (int i = 0; i < b.getItemCount(); i++) {
                if (BEWERTUNGEN.equals(String.valueOf(b.getItemAt(i)))) {
                    b.setSelectedIndex(i);
                }
            }
        });
        ruhig();
        anklicken("auswertung", reiter(sa, "Auswertung"));
        ruhig();
        parken();
        ruhe(300);
        bild("auswertung");
        anklicken("auswerten", (Component) teil(et, "runBtn"));
        ruhig();
        parken();
        ruhe(600);
        bild("auswerten");
        ort("zahlen", (Component) teil(et, "kpi"));
        ort("verteilung", (Component) teil(et, "histogram"));
        ort("matrix", (Component) teil(et, "matrix"));
        JTable liste = teil(et, "table");
        edt(() -> ((JComponent) offen(et, "histogram")).scrollRectToVisible(new java.awt.Rectangle(0, 0, 10, ((Component) offen(et, "histogram")).getHeight())));
        ruhe(300);
        bild("auswerten_unten");
        ort("verteilung_unten", (Component) teil(et, "histogram"));
        System.out.println(liste.getRowCount() + " Bewertungen ausgewertet");
    }

    private void extrahiere(String name, Object tab) throws Exception {
        anklicken(name, (Component) teil(tab, "runBtn"));
        ruhig();
        parken();
        ruhe(400);
        bild(name);
        ort(name + "_farbig", ((Component) teil(tab, "colored")).getParent().getParent());
        JTable treffer = teil(tab, "table");
        ort(name + "_liste", treffer.getParent().getParent());
        System.out.println(treffer.getRowCount() + " Treffer");
    }

    private static java.awt.Rectangle regelwerk(JTree baum, String name) throws Exception {
        return zweig(baum, u -> u instanceof EntityPolicy p && p.name.equals(name));
    }

    private static Object offen(Object von, String name) {
        try {
            return teil(von, name);
        } catch (Exception x) {
            throw new IllegalStateException(x);
        }
    }
}
