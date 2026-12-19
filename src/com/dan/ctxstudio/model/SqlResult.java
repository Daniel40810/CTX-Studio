package com.dan.ctxstudio.model;

import java.util.ArrayList;
import java.util.List;

/** Ergebnis eines beliebigen SQL-Statements (Konsole). */
public class SqlResult {
    public final List<String> columns = new ArrayList<>();
    public final List<Object[]> rows = new ArrayList<>();
    public boolean query;
    public int updateCount = -1;
    public long millis;
    public boolean truncated;
    public String dbmsOutput;
}
