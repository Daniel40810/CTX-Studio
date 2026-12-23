package com.dan.ctxstudio.film;

import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.List;

import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JPasswordField;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.text.JTextComponent;
import javax.swing.tree.DefaultMutableTreeNode;

import com.dan.ctxstudio.model.CtxPreference;
import com.dan.ctxstudio.modules.classify.ClassifyModule;
import com.dan.ctxstudio.modules.console.SqlConsoleModule;
import com.dan.ctxstudio.modules.docs.DocumentsModule;
import com.dan.ctxstudio.modules.index.IndexManagerModule;
import com.dan.ctxstudio.modules.query.QueryLabModule;
import com.dan.ctxstudio.modules.thes.ThesaurusModule;

/** E01 „Rundgang“: verbinden, Startseite, alle Bereiche der Leiste links, Protokoll. */
final class FilmE01 extends Regie {

    private FilmE01(File ziel, File heim) {
        super(ziel, heim);
    }

    public static void main(String[] args) throws Exception {
        start(() -> new FilmE01(ordner("film.ziel"), ordner("film.heim")));
    }

    @Override
    protected boolean passwortBekannt() {
        return false;
    }

    @Override
    void drehen() throws Exception {
        // ---- Verbinden
        parken();
        bild("start");
        Component verbinden = holen(() -> alle((Container) fenster.getRootPane(), AbstractButton.class).stream()
                .filter(b -> "Verbinden".equals(b.getText())).findFirst().orElseThrow());
        ort("profil", holen(() -> alle((Container) fenster.getRootPane(), JComboBox.class).get(0)));
        anklicken("anmelden", verbinden);
        Window w = naechstes(null);
        ort("anmeldung", w);
        parken();
        bild("anmelden");
        JPasswordField feld = holen(() -> alle(w, JPasswordField.class).get(0));
        ort("passwort", feld);
        tippe("kennwort", feld, "leuchtturm");
        anklicken("weiter", knopf("Verbinden"));
        bis(() -> com.dan.ctxstudio.app.StudioContext.get().isConnected());
        ruhig();
        parken();
        ruhe(1600); // bis die Zahlen hochgezählt haben
        bild("verbunden");
        Container start = (Container) module("home").getView();
        List<com.dan.ctxstudio.ui.FStatCard> karten = holen(() -> alle(start, com.dan.ctxstudio.ui.FStatCard.class));
        ort("kennzahlen", flaeche(karten.get(0), null).union(flaeche(karten.get(3), null)));
        ort("umgebung", holen(() -> alle(start, JTable.class).get(0).getParent().getParent()));
        ort("leiste", navi("home").union(navi("console")));

        // ---- Die Bereiche im Voraus füllen, ohne Bild
        vorbereiten();
        modul("home");
        parken();
        ruhe(1600);
        bild("bereit");

        // ---- Rundgang
        for (String id : new String[] {"index", "prefs", "query", "docs", "thes", "classify", "textanalyse", "dashboard", "console"}) {
            anklicken(id, navi(id));
            ruhig();
            parken();
            ruhe(1500);
            bild(id);
        }

        // ---- Protokoll
        Component protokoll = holen(() -> alle((Container) fenster.getRootPane(), AbstractButton.class).stream()
                .filter(b -> "Protokoll".equals(b.getText())).findFirst().orElseThrow());
        anklicken("protokoll", protokoll);
        parken();
        ruhe(400);
        bild("protokoll");
        ort("mitschrift", (Component) teil(fenster, "log"));
        ort("skript", knopf("Session-Script"));
    }

    private void vorbereiten() throws Exception {
        modul("index");
        IndexManagerModule im = module("index");
        edt(() -> im.openIndex("ORT_DOSSIER_IX"));
        ruhig();
        modul("prefs");
        ruhig();
        JTree katalog = teil(module("prefs"), "tree");
        edt(() -> {
            for (int i = 0; i < katalog.getRowCount(); i++) {
                Object n = ((DefaultMutableTreeNode) katalog.getPathForRow(i).getLastPathComponent()).getUserObject();
                if (n instanceof CtxPreference p && "CD_LEXER_DE".equals(p.name)) {
                    katalog.setSelectionRow(i);
                    katalog.scrollRowToVisible(Math.min(i + 6, katalog.getRowCount() - 1));
                    return;
                }
            }
            throw new IllegalStateException("CD_LEXER_DE steht nicht im Katalog");
        });
        ruhig();
        modul("query");
        QueryLabModule q = module("query");
        edt(() -> q.openQuery("ORT_DOSSIER_IX", "leuchtturm AND (insel OR hafen)"));
        ruhig();
        strg(teil(q, "query"), KeyEvent.VK_ENTER);
        modul("docs");
        DocumentsModule d = module("docs");
        ruhig();
        edt(() -> d.open("LEUCHTTURM_IX", "AAAdYqAAMAABlzPAAA", "leuchtturm"));
        ruhig();
        JTabbedPane sicht = teil(d, "tabs");
        edt(() -> sicht.setSelectedIndex(1));
        ruhig();
        JTable liste = teil(d, "listTable");
        System.out.println("Dokumente: " + holen(() -> ((JComboBox<?>) teil(d, "indexCombo")).getSelectedItem() + " " + liste.getRowCount()));
        modul("thes");
        ThesaurusModule t = module("thes");
        ruhig();
        JTabbedPane reiter = teil(t, "tabs");
        edt(() -> {
            for (int i = 0; i < reiter.getTabCount(); i++) {
                if (reiter.getTitleAt(i).startsWith("Netz")) {
                    reiter.setSelectedIndex(i);
                }
            }
        });
        ruhig();
        edt(() -> alle(reiter, AbstractButton.class).stream().filter(b -> "Ganzer Thesaurus".equals(b.getText())).findFirst().orElseThrow().doClick());
        ruhe(3500);
        modul("classify");
        ruhig();
        ClassifyModule kl = module("classify");
        edt(() -> kl.reload("KLASSE_REGEL_IX", null));
        ruhig();
        modul("textanalyse");
        ruhig();
        modul("dashboard");
        ruhig();
        modul("console");
        SqlConsoleModule k = module("console");
        JTextComponent editor = teil(k, "editor");
        edt(() -> editor.setText("SELECT * FROM \"LEUCHTTURM\" WHERE ROWNUM <= 500"));
        edt(((AbstractButton) knopf("Ausführen"))::doClick);
        ruhig();
    }
}
