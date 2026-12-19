package com.dan.ctxstudio.model;

/**
 * Zeile aus CTX_USER_INDEXES + Status aus USER_INDEXES + Pending/Fehler-Zähler.
 * CTX_USER_INDEXES enthält auch Policies (CTX_DDL.CREATE_POLICY) – erkennbar am fehlenden USER_INDEXES-Eintrag.
 */
public class CtxIndexInfo {

    public String name;
    public String table;
    public String column;
    public CtxIndexType type = CtxIndexType.CONTEXT;
    public String status;          // CTX: IDX_STATUS
    public String domainStatus;    // USER_INDEXES.DOMIDX_STATUS / OPSTATUS
    public long docCount;
    /** Anzahl lokaler Partitionen (0 = nicht partitioniert); docCount ist dann die Summe der Partitionen. */
    public int partitions;
    public long pending;
    public long errors;
    public String syncType;
    public String syncInterval;
    public String syncMemory;
    /** true = Policy (für CTX_DOC.POLICY_*), kein Index: kein CONTAINS, kein Sync/Optimize. */
    public boolean policy;

    /** Zusammengefasster Status für die Anzeige. */
    public String displayStatus() {
        if (policy) return "POLICY";
        if (domainStatus != null && !"VALID".equalsIgnoreCase(domainStatus)) return domainStatus;
        if (status != null && !status.isEmpty()) return status;
        return domainStatus == null ? "?" : domainStatus;
    }

    public String syncDisplay() {
        if (syncType == null || syncType.isEmpty()) return "MANUAL";
        if (syncInterval != null && !syncInterval.isEmpty()) return syncType + " " + syncInterval;
        return syncType;
    }

    @Override
    public String toString() {
        return policy ? name + "  ·  POLICY" : name + "  ·  " + type.name() + "  ·  " + table;
    }
}
