package com.dan.ctxstudio.model;

/** Eine Zeile der Basistabelle im Dokumente-Modul. */
public class DocRow {

    public static final String INDEXED = "indexiert";
    public static final String PENDING = "ausstehend";
    public static final String ERROR = "Fehler";
    public static final String MISSING = "nicht im Index";
    public static final String UNKNOWN = "unbekannt";

    public String rowid;
    /** Primärschlüssel als Text (mehrteilig mit „ · “), sonst null. */
    public String key;
    public String label;
    public String preview;
    public Long size;
    public String status;
    public String errorText;
    public Integer score;

    /** Anzeige-Schlüssel: Primärschlüssel, sonst ROWID. */
    public String displayKey() {
        return key != null ? key : rowid;
    }

    /** Vorschau für die Liste: Bezeichnung und Spalteninhalt. */
    public String displayPreview() {
        String p = preview == null ? "" : preview.replaceAll("<[^>]{0,200}>", " ").replaceAll("\\s+", " ").trim();
        if (label != null && !label.trim().isEmpty()) return p.isEmpty() || p.equals(label.trim()) ? label.trim() : label.trim() + " — " + p;
        return p;
    }
}
