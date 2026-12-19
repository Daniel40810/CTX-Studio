package com.dan.ctxstudio.modules.docs;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;

/**
 * Ein Reiter des Dokumente-Moduls. Lädt nur, wenn er sichtbar ist und sich Dokument, Abfrage
 * oder eigene Einstellungen geändert haben.
 */
abstract class DocTab {

    final DocumentsModule host;
    final JPanel view = new JPanel(new BorderLayout(0, 8));
    private String loadedKey;

    DocTab(DocumentsModule host) {
        this.host = host;
        view.setOpaque(false);
        view.setBorder(new EmptyBorder(8, 4, 4, 4));
    }

    abstract String title();

    /** Kann der Reiter gerade ohne gewähltes Dokument arbeiten (z. B. Analyse mit eigenem Text)? */
    boolean worksWithoutDocument() { return false; }

    /** Braucht der Reiter eine CONTAINS-Abfrage (Markup, Highlight, Snippet)? */
    boolean needsQuery() { return false; }

    /** Schlüssel für „schon geladen“ – Reiter mit eigenen Einstellungen hängen diese an. */
    String loadKey(DocRequest r) { return r.key(); }

    abstract void load(DocRequest r);

    abstract void showMessage(String text);

    abstract String script(DocRequest r);

    final void ensure(DocRequest r) {
        if (r == null && !worksWithoutDocument()) {
            loadedKey = null;
            showMessage("Dokument links in der Liste wählen.");
            host.setLiveSql("-- Dokument links in der Liste wählen.");
            return;
        }
        if (needsQuery() && r != null && !r.hasQuery()) {
            loadedKey = null;
            showMessage("Dieser Reiter braucht eine Abfrage – oben links im Feld „Abfrage“ eingeben und mit Enter bestätigen.");
            host.setLiveSql("-- " + title() + " braucht eine CONTAINS-Abfrage.");
            return;
        }
        host.setLiveSql(script(r));
        String k = loadKey(r);
        if (k.equals(loadedKey)) return;
        loadedKey = k;
        load(r);
    }

    /** Anderes Dokument gewählt: reiterbezogene Merker zurücksetzen. */
    void documentChanged() { }

    /** Ist genau dieser Stand schon geladen? */
    final boolean isLoaded(DocRequest r) {
        return r != null && loadKey(r).equals(loadedKey);
    }

    final void invalidate() {
        loadedKey = null;
    }

    /** Fehler beim Laden: Meldung im Reiter, nächster Aufruf lädt neu. */
    void failed(Throwable t) {
        loadedKey = null;
        showError(DocView.shortError(t));
    }

    void showError(String text) {
        showMessage("Nicht möglich: " + text);
    }
}
