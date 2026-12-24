package com.dan.ctxstudio.film;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.Window;
import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.text.JTextComponent;
import javax.swing.tree.DefaultMutableTreeNode;

import com.dan.ctxstudio.model.CtxPreference;
import com.dan.ctxstudio.modules.prefs.PreferencesModule;
import com.dan.ctxstudio.templates.Template;

/**
 * E05 „Preferences“: Katalog, Lexer, Test-Werkbank, Kopie ändern und speichern, Vorlage.
 *
 * <p>Der Mitschnitt liest nur. Was die Werkbank zeigt, sind die aufgezeichneten Tokens der Meldung mit demselben Text im
 * Index MELDUNG_IX, der denselben Lexer und dieselbe Stoppliste hat. Die gespeicherte Kopie steht nur im Film im Katalog.</p>
 */
final class FilmE05 extends Regie {

    private static final String SATZ = "Die Krabbenkutter melden einen guten Fang vor Büsum, der Preis auf der Auktion steigt.";
    private static final String KOPIE = "CD_LEXER_DE_KOPIE";

    private Map<String, Object> werteDerKopie;

    private FilmE05(File ziel, File heim) {
        super(ziel, heim);
    }

    public static void main(String[] args) throws Exception {
        start(() -> new FilmE05(ordner("film.ziel"), ordner("film.heim")));
    }

    @Override
    void drehen() throws Exception {
        datenbank.ergaenze(this::ergaenzen);
        verbinden();
        modul("prefs");
        PreferencesModule m = module("prefs");
        JTree baum = teil(m, "tree");
        JTabbedPane reiter = teil(m, "tabs");
        zeigen(baum, "CD_LEXER_DE");
        parken();
        ruhe(400);
        bild("start");
        ort("katalog", baum.getParent().getParent());

        // ---- Lexer
        anklicken("lexer", zeile(baum, "CD_LEXER_DE"));
        ruhig();
        parken();
        ruhe(300);
        bild("lexer");
        Object ed = teil(m, "prefEditor");
        anklicken("gesetzt", (Component) teil(ed, "onlySet"));
        ruhig();
        parken();
        bild("gesetzt");
        ort("editor", reiter);

        // ---- Werkbank
        anklicken("werkbank", reiter(reiter, "Test-Werkbank"));
        ruhig();
        parken();
        ruhe(400);
        bild("werkbank");
        Object wb = teil(m, "workbench");
        JComboBox<?> lexer = teil(wb, "lexer");
        ort("wahl_lexer", lexer);
        System.out.println("Lexer der Werkbank: " + lexer.getSelectedItem());
        waehle("stoppliste", teil(wb, "stoplist"), "CTX_DEMO.CD_STOPP_DE");
        JTextComponent text = teil(wb, "input");
        ort("satz", text);
        edt(() -> text.setText(""));
        tippe("tippen", text, SATZ);
        anklicken("zerlegen", knopf("Zerlegen"));
        ruhig();
        parken();
        ruhe(400);
        bild("zerlegen");
        JTable tokens = teil(wb, "tokenTable");
        ort("kutter", tabellenzeile(tokens, 0).union(tabellenzeile(tokens, 2)));
        ort("markiert", (Component) teil(wb, "marked"));
        System.out.println(holen(() -> ((JLabel) teil(wb, "info")).getText()));

        // ---- Kopie
        anklicken("zurueck", reiter(reiter, "Editor"));
        ruhig();
        parken();
        bild("zurueck");
        anklicken("kopieren", (Component) teil(m, "copyBtn"));
        Window w = naechstes(null);
        parken();
        bild("kopieren");
        ort("frage", w);
        anklicken("kopie", holen(() -> alle((Container) w, javax.swing.AbstractButton.class).stream()
                .filter(b -> b.getText() != null && b.getText().startsWith("OK")).findFirst().orElseThrow()));
        ruhig();
        parken();
        ruhe(300);
        bild("kopie");
        JComboBox<?> gross = attribut(ed, "MIXED_CASE");
        waehle("gross", gross, "TRUE");
        JTextComponent ddl = teil(m, "ddl");
        ort("befehl", ddl.getParent().getParent());
        System.out.println(ddl.getText());
        nachstellen();
        anklicken("speichern", (Component) teil(m, "saveBtn"));
        ruhig();
        parken();
        ruhe(400);
        bild("speichern");
        ort("hinweis", (Component) teil(m, "notice"));
        ort("neu_im_katalog", zeile(baum, KOPIE));

        // ---- Vorlage
        zeigen(baum, "Deutsch");
        parken();
        bild("vorlagen");
        anklicken("vorlage", zeile(baum, "Deutsch"));
        ruhig();
        parken();
        bild("vorlage");
        anklicken("anwenden", knopf("Anwenden"));
        Window v = naechstes(null);
        parken();
        bild("anwenden");
        ort("dialog", v);
        ort("assistent", holen(() -> alle((Container) v, JCheckBox.class).get(0)));
        JTable namen = teil(v, "table");
        ort("namen", namen.getParent().getParent());
        JTextComponent praefix = teil(v, "prefix");
        ort("praefix", praefix);
        edt(() -> praefix.setText(""));
        tippe("praefix_tippen", praefix, "HAFEN_");
        Nachgestellt.preference(datenbank, "HAFEN_LEXER_DE", "LEXER", "BASIC_LEXER");
        Nachgestellt.preference(datenbank, "HAFEN_WORTLISTE_DE", "WORDLIST", "BASIC_WORDLIST");
        Nachgestellt.stoppliste(datenbank, "HAFEN_STOPP_DE");
        Nachgestellt.kataloge(datenbank);
        anklicken("anlegen", knopf("Anlegen"));
        Window i = naechstes(null);
        ruhig();
        parken();
        ruhe(400);
        bild("wizard");
        ort("wizard_dialog", i);
        Map<String, JComboBox<?>> wahl = teil(i, "prefs");
        ort("vorgewaehlt", flaeche(wahl.get("LEXER"), null).union(flaeche(wahl.get("STOPLIST"), null)));
        JTextComponent sql = teil(i, "preview");
        System.out.println(sql.getText());
    }

    private static String name(Object o) {
        return o instanceof CtxPreference p ? p.name : o instanceof Template t ? t.name : "";
    }

    private static int nummer(JTree baum, String name) {
        for (int i = 0; i < baum.getRowCount(); i++) {
            if (name(((DefaultMutableTreeNode) baum.getPathForRow(i).getLastPathComponent()).getUserObject()).equals(name)) {
                return i;
            }
        }
        for (int i = 0; i < baum.getRowCount(); i++) {
            if (name(((DefaultMutableTreeNode) baum.getPathForRow(i).getLastPathComponent()).getUserObject()).startsWith(name)) {
                return i;
            }
        }
        throw new IllegalStateException(name + " steht nicht im Katalog");
    }

    /** Rollt so, dass der Eintrag im oberen Drittel steht. */
    private static void zeigen(JTree baum, String name) throws Exception {
        edt(() -> {
            Rectangle r = baum.getRowBounds(nummer(baum, name));
            baum.scrollRectToVisible(new Rectangle(0, Math.max(0, r.y - 150), 10, baum.getVisibleRect().height));
        });
        ruhe(200);
    }

    private static Rectangle zeile(JTree baum, String name) throws Exception {
        return holen(() -> flaeche(baum, baum.getRowBounds(nummer(baum, name)).intersection(baum.getVisibleRect())));
    }

    /** Die Auswahlliste zu diesem Attribut, in Sicht gerollt. */
    private static JComboBox<?> attribut(Object editor, String name) throws Exception {
        List<?> zeilen = teil(teil(editor, "form"), "rows");
        for (Object z : zeilen) {
            Object attr = teil(z, "attr");
            if (name.equals(teil(attr, "name"))) {
                JComboBox<?> b = teil(z, "combo");
                edt(() -> ((JComponent) b.getParent()).scrollRectToVisible(new Rectangle(0, -60, 10, 260)));
                ruhe(200);
                return b;
            }
        }
        throw new IllegalArgumentException(name);
    }

    // ------------------------------------------------------------------ Antworten der Datenbank

    private Map<String, Object> ergaenzen(String sql, List<Object> p) {
        if (sql.contains("FROM ctx_preference_values") && p.equals(List.of("CTX_DEMO", KOPIE))) {
            return werteDerKopie;
        }
        // der Mehrsprachen-Lexer des Schemas benutzt CD_LEXER_DE; aufgezeichnet ist das von seiner Seite aus
        if (sql.startsWith("SELECT slx_name, slx_language FROM ctx_sub_lexers") && p.equals(List.of("CTX_DEMO", "CD_LEXER_DE"))) {
            List<List<Object>> z = new java.util.ArrayList<>();
            for (List<Object> x : Nachgestellt.zeilen(datenbank.antwort("SELECT slx_language, slx_alt_value, slx_sub_name", List.of("CTX_DEMO", "CD_LEXER_MULTI")))) {
                if ("CD_LEXER_DE".equals(x.get(2))) {
                    z.add(List.of("CD_LEXER_MULTI", x.get(0)));
                }
            }
            return Nachgestellt.antwort(List.of(Nachgestellt.text("SLX_NAME"), Nachgestellt.text("SLX_LANGUAGE")), z);
        }
        // die Werkbank: Tokens der Meldung mit genau diesem Text, denselben Lexer und dieselbe Stoppliste vorausgesetzt
        if (sql.contains("ctx_doc.policy_tokens(") && p.subList(0, 3).equals(List.of(SATZ, "CTX_DEMO.CD_LEXER_DE", "CTX_DEMO.CD_STOPP_DE"))) {
            for (List<Object> z : Nachgestellt.zeilen(datenbank.antwort("SELECT rid, pk, lbl, pv, sz, st, err_text, sc FROM", List.of("MELDUNG_IX", "MELDUNG_IX", 0, 50)))) {
                if (SATZ.equals(z.get(3))) {
                    Map<?, ?> aus = (Map<?, ?>) datenbank.antwort("DECLARE t ctx_doc.token_tab;", List.of("MELDUNG_IX", z.get(0))).get("aus");
                    return Map.of("aus", Map.of("5", aus.get("3")));
                }
            }
            throw new IllegalStateException("Diese Meldung ist nicht aufgezeichnet");
        }
        return null;
    }

    /** Nach dem Speichern steht die Kopie im Katalog, mit den Werten des Vorbilds und der einen Änderung. */
    private void nachstellen() {
        Nachgestellt.preference(datenbank, KOPIE, "LEXER", "BASIC_LEXER");
        Map<String, Object> vorbild = datenbank.antwort("SELECT prv_attribute, prv_value FROM ctx_preference_values", List.of("CTX_DEMO", "CD_LEXER_DE"));
        List<List<Object>> w = Nachgestellt.zeilen(vorbild);
        w.replaceAll(x -> "MIXED_CASE".equals(x.get(0)) ? Arrays.asList("MIXED_CASE", "YES") : x);
        werteDerKopie = Nachgestellt.antwort(Nachgestellt.spalten(vorbild), w);
    }
}
