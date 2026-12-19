package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.model.CtxPreference;
import java.util.List;
import javax.swing.JComponent;

/**
 * Editor für eine Katalog-Klasse (Attribut-Preferences, Stoplists, später Section Groups).
 * Das Preferences-Modul verwaltet Katalog, Zustände, Knöpfe, Live-DDL und Werkbank und
 * delegiert alles Klassenspezifische an den passenden Editor.
 */
abstract class CatalogEditor {

    /** Wird bei jeder Änderung im Editor aufgerufen. */
    protected final Runnable onChange;

    CatalogEditor(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Ansicht für den Reiter „Editor“. */
    abstract JComponent view();

    /** Lädt einen gespeicherten Eintrag – läuft auf dem DB-Worker-Thread. */
    abstract Object load(CtxSession s, CtxPreference p) throws Exception;

    /** Zeigt einen geladenen Eintrag (EDT); {@code editable} = eigener Eintrag. */
    abstract void show(CtxPreference p, Object data, boolean editable);

    /** Beginnt einen neuen Entwurf; {@code copy} ist ein {@link #snapshot()} einer Vorlage oder null. */
    abstract void startDraft(String prefClass, String object, Object copy);

    /** Aktueller Inhalt als Vorlage für „Kopieren“. */
    abstract Object snapshot();

    /** Leert den Editor und zeigt eine Meldung. */
    abstract void clear(String message);

    /** Anzahl der Änderungen gegenüber dem geladenen Stand. */
    abstract int changeCount();

    /** Eingabeprobleme als „Feld: Meldung“; leer = speicherbar. */
    abstract List<String> problems();

    /** Vollständige Definition (Neuanlage) mit dem aktuellen Inhalt. */
    abstract String createScript(String name, String object);

    /** Nur die Änderungen gegenüber dem geladenen Stand; null = nichts zu tun. */
    abstract String updateScript(String name);

    abstract String dropScript(String name);

    /** Kurzinfo unter dem Editor, z. B. „5 von 22 Attributen gesetzt“. */
    abstract String summary();

    /** Hinweis bei eigenen Einträgen (orange), z. B. zur Wirkung auf bestehende Indizes. */
    abstract String ownNotice();

    /** Bezeichnung für Meldungen: „Preference“, „Stoplist“ … */
    abstract String noun();

    /** Gibt es einen eigenen Eintrag dieses Namens schon? – DB-Worker-Thread. */
    abstract boolean exists(CtxSession s, String name) throws Exception;
}
