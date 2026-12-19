package com.dan.ctxstudio.model;

/** Synchronisationsmodus eines CONTEXT-Index (PARAMETERS 'SYNC (...)'). */
public enum SyncMode {
    MANUAL("Manuell (CTX_DDL.SYNC_INDEX)"),
    ON_COMMIT("Bei COMMIT"),
    EVERY("Zeitgesteuert (EVERY …)");

    public final String label;

    SyncMode(String label) { this.label = label; }

    @Override
    public String toString() { return label; }
}
