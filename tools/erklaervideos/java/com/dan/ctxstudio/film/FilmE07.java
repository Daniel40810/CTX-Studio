package com.dan.ctxstudio.film;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.Window;
import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.text.JTextComponent;

import com.dan.ctxstudio.modules.dash.DashboardModule;
import com.dan.ctxstudio.modules.index.IndexManagerModule;

/**
 * E07 „Index pflegen“: Dashboard, Fehler eines Tages, Fragmentierung eines Index, optimieren, Wartungsjob.
 *
 * <p>Der Mitschnitt liest nur: Optimiert und geplant wird im Film ohne Wirkung. Der Job in der Liste ist nachgestellt
 * ({@link #nachstellen(String, String, String)}).</p>
 */
final class FilmE07 extends Regie {

    private static final String INDEX = "CTXS_PRUEF_DB_IX";

    private FilmE07(File ziel, File heim) {
        super(ziel, heim);
    }

    public static void main(String[] args) throws Exception {
        start(() -> new FilmE07(ordner("film.ziel"), ordner("film.heim")));
    }

    @Override
    void drehen() throws Exception {
        // die Fehler eines Tages: aufgezeichnet sind alle zusammen, und alle sind von diesem Tag
        datenbank.ergaenze((sql, p) -> sql.contains("FROM ctx_user_index_errors WHERE err_timestamp >= ? AND err_timestamp < ? + 1")
                ? datenbank.antwort("SELECT err_index_name, err_timestamp, err_textkey, err_text FROM ctx_user_index_errors WHERE (? IS NULL", Arrays.asList(null, null)) : null);
        verbinden();
        modul("index");
        modul("dashboard");
        ruhe(2500);
        DashboardModule m = module("dashboard");
        parken();
        ruhe(600);
        bild("start");
        ort("karten", flaeche((Component) teil(m, "cIdx"), null).union(flaeche((Component) teil(m, "cCare"), null)));
        ort("groesse", tafel(teil(m, "sizeChart")));
        ort("pflege", tafel(teil(m, "careChart")));
        JComponent trend = teil(m, "trend");
        ort("fehler", tafel(trend));
        JTable tabelle = teil(m, "table");
        edt(() -> ((JComponent) tabelle.getParent().getParent()).scrollRectToVisible(new Rectangle(0, 0, 10, 270)));
        ruhe(300);
        parken();
        bild("tabelle");
        ort("ampel", tabellenzeile(tabelle, 0).union(tabellenzeile(tabelle, 3)));
        ort("rot", tabellenzeile(tabelle, 0));
        edt(() -> ((JComponent) teil2(m, "cIdx")).scrollRectToVisible(new Rectangle(0, -40, 10, 60)));
        ruhe(300);

        // ---- Fehler
        Rectangle saeule = holen(() -> {
            List<?> tage = teil(m, "trendDays");
            int n = tage.indexOf(java.time.LocalDate.of(2026, 12, 18));
            float b = (trend.getWidth() - 34 - 8) / (float) tage.size();
            return flaeche(trend, new Rectangle((int) (34 + n * b), 12, (int) b + 1, trend.getHeight() - 36));
        });
        anklicken("saeule", saeule);
        Window w = naechstes(null);
        parken();
        bild("saeule");
        ort("fehlerliste", w);
        JTable liste = holen(() -> alle((Container) w, JTable.class).get(0));
        ort("fehlerzeilen", tabellenzeile(liste, 0).union(tabellenzeile(liste, liste.getRowCount() - 1)));
        anklicken("zu", knopf("Schließen"));
        ruhig();
        parken();
        bild("zu");
        ort("index_zeile", tabellenzeile(tabelle, 1));

        // ---- Fragmentierung
        edt(() -> m.openDetail(INDEX));
        ruhig();
        ruhe(1500);
        parken();
        bild("index");
        Object d = teil(m, "detailPanel");
        ort("fragmentierung", (Component) teil(d, "cFrag"));
        Component optimieren = teil(d, "optimizeBtn");
        edt(() -> ((JComponent) optimieren).scrollRectToVisible(new Rectangle(0, -200, 10, 260)));
        ruhe(300);
        bild("index_unten");
        anklicken("optimieren", optimieren);
        Window o = naechstes(null);
        ruhig();
        parken();
        bild("optimieren");
        ort("stufen", o);
        anklicken("ausfuehren", holen(() -> alle((Container) o, javax.swing.AbstractButton.class).stream()
                .filter(b -> "Optimieren".equals(b.getText())).reduce((a, b) -> b).orElseThrow()));
        ruhig();
        parken();
        ruhe(1200);
        bild("ausfuehren");

        // ---- Wartungsjob
        IndexManagerModule im = module("index");
        anklicken("planen", knopf("Planen"));
        Window p = naechstes(null);
        parken();
        bild("planen");
        ort("plan", p);
        JComboBox<?> aktion = teil(p, "action");
        waehle("aktion", aktion, holen(() -> aktion.getItemAt(2)));
        waehle("zeitplan", teil(p, "preset"), "Sonntags 03:00");
        JTextComponent vorschau = teil(p, "preview");
        ort("vorschau", vorschau.getParent().getParent());
        System.out.println(vorschau.getText());
        nachstellen(((JTextComponent) teil(p, "jobName")).getText(), "BEGIN ctx_ddl.optimize_index('" + INDEX + "', 'FULL', maxtime => 60); END;",
                ((JTextComponent) teil(p, "interval")).getText());
        anklicken("anlegen", knopf("Job anlegen"));
        ruhig();
        parken();
        ruhe(600);
        bild("anlegen");
        JTable jobs = teil(im, "jobTable");
        ort("job", tabellenzeile(jobs, 0));
        ort("knoepfe", flaeche(knopf("Jetzt ausführen"), null).union(flaeche(knopf("Job löschen"), null)));
        ort("reiter", (Component) teil(im, "tabs"));
        System.out.println(jobs.getRowCount() + " Job");
        ort("reiterleiste", reiter((JTabbedPane) teil(im, "tabs"), "Jobs"));
    }

    private static Object teil2(Object von, String name) {
        try {
            return teil(von, name);
        } catch (Exception x) {
            throw new IllegalStateException(x);
        }
    }

    /** Die Glastafel, in der dieses Diagramm liegt. */
    private static Component tafel(Object diagramm) {
        for (Container c = ((Component) diagramm).getParent(); c != null; c = c.getParent()) {
            if (c instanceof com.dan.ctxstudio.ui.FGlassPanel) {
                return c;
            }
        }
        throw new IllegalStateException();
    }

    /** Der angelegte Job in der Liste: noch nie gelaufen, das nächste Mal am kommenden Sonntag. */
    private void nachstellen(String name, String aktion, String plan) {
        Map<String, Object> jobs = datenbank.antwort("SELECT job_name, job_action, repeat_interval, enabled, state", List.of());
        jobs.put("zeilen", List.of(Arrays.asList(name, aktion, plan, "TRUE", "SCHEDULED", null, "2026-12-27 03:00:00.0")));
    }
}
