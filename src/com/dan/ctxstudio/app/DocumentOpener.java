package com.dan.ctxstudio.app;

/** Öffnet ein Dokument eines Index im Modul Dokumente (Index, ROWID, optionale Abfrage). */
@FunctionalInterface
public interface DocumentOpener {

    void open(String index, String rowid, String query);
}
