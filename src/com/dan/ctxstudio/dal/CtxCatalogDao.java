package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.CtxPreference;
import java.sql.*;
import java.util.*;

/** Katalog: Tabellen/Spalten, Preferences, Stoplists, Section Groups. */
public class CtxCatalogDao {

    private final Connection c;

    public CtxCatalogDao(CtxSession s) {
        this.c = s.getConnection();
    }

    public List<String> tables() throws SQLException {
        return Jdbc.query(c, "SELECT table_name FROM user_tables WHERE table_name NOT LIKE 'DR$%' "
                + "UNION SELECT view_name FROM user_views ORDER BY 1", rs -> rs.getString(1));
    }

    /** Spalten mit Datentyp, als "NAME  (TYP)". */
    public List<String[]> columns(String table) throws SQLException {
        return Jdbc.query(c, "SELECT column_name, data_type FROM user_tab_columns WHERE table_name = ? ORDER BY column_id",
                rs -> new String[]{rs.getString(1), rs.getString(2)}, table);
    }

    public List<CtxPreference> preferences() throws SQLException {
        return Jdbc.query(c, "SELECT pre_owner, pre_name, pre_class, pre_object FROM ctx_preferences "
                + "WHERE pre_owner IN (USER, 'CTXSYS') ORDER BY pre_class, DECODE(pre_owner, USER, 0, 1), pre_name", rs -> {
                    CtxPreference p = new CtxPreference();
                    p.owner = rs.getString(1);
                    p.name = rs.getString(2);
                    p.prefClass = rs.getString(3);
                    p.object = rs.getString(4);
                    return p;
                });
    }

    public List<String[]> preferenceValues(String owner, String name) throws SQLException {
        return Jdbc.query(c, "SELECT prv_attribute, prv_value FROM ctx_preference_values WHERE prv_owner = ? AND prv_preference = ? "
                + "ORDER BY prv_attribute", rs -> new String[]{rs.getString(1), rs.getString(2)}, owner, name);
    }

    public List<String> stoplists() throws SQLException {
        return Jdbc.query(c, "SELECT spl_owner || '.' || spl_name FROM ctx_stoplists WHERE spl_owner IN (USER, 'CTXSYS') "
                + "ORDER BY DECODE(spl_owner, USER, 0, 1), spl_name", rs -> rs.getString(1));
    }

    public List<String> sectionGroups() throws SQLException {
        return Jdbc.query(c, "SELECT sgp_owner || '.' || sgp_name FROM ctx_section_groups WHERE sgp_owner IN (USER, 'CTXSYS') "
                + "ORDER BY DECODE(sgp_owner, USER, 0, 1), sgp_name", rs -> rs.getString(1));
    }

    /** Preferences gruppiert nach Klasse (DATASTORE, FILTER, LEXER, WORDLIST, STORAGE …). */
    public Map<String, List<String>> preferencesByClass() throws SQLException {
        Map<String, List<String>> m = new LinkedHashMap<>();
        for (CtxPreference p : preferences()) {
            m.computeIfAbsent(p.prefClass, k -> new ArrayList<>()).add(p.qualified());
        }
        m.put("STOPLIST", stoplists());
        m.put("SECTION_GROUP", sectionGroups());
        // MULTI_LEXER separat – der Wizard verlangt für sie eine Sprachspalte
        List<String> multi = new ArrayList<>();
        for (CtxPreference p : preferences()) if ("LEXER".equals(p.prefClass) && "MULTI_LEXER".equals(p.object)) multi.add(p.qualified());
        m.put("MULTI_LEXER", multi);
        return m;
    }
}
