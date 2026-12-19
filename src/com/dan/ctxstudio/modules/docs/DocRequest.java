package com.dan.ctxstudio.modules.docs;

import com.dan.ctxstudio.model.DocRow;
import com.dan.ctxstudio.model.DocSource;

/** Was gerade angezeigt wird: Index, Dokument und Abfrage – mit Laufnummer gegen veraltete Antworten. */
final class DocRequest {

    final DocSource source;
    final DocRow row;
    final String query;
    final int seq;

    DocRequest(DocSource source, DocRow row, String query, int seq) {
        this.source = source;
        this.row = row;
        this.query = query == null ? "" : query.trim();
        this.seq = seq;
    }

    String index() { return source.index; }

    String rowid() { return row.rowid; }

    boolean hasQuery() { return !query.isEmpty(); }

    String key() { return source.index + "|" + row.rowid + "|" + query; }
}
