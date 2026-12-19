package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.CtxPreference;
import com.dan.ctxstudio.model.StopEntry;
import com.dan.ctxstudio.model.StoplistSpec;
import java.sql.*;
import java.util.*;

/** Stoplists: Katalog (eigene + CTXSYS), Einträge aus CTX_STOPWORDS, Skripte ausführen, auf Indizes übertragen. */
public class CtxStoplistDao {

    private final Connection c;

    public CtxStoplistDao(CtxSession s) {
        this.c = s.getConnection();
    }

    /** Stoplists als Katalogeinträge: Klasse STOPLIST, Objekt = BASIC_STOPLIST/MULTI_STOPLIST. */
    public List<CtxPreference> catalog() throws SQLException {
        return Jdbc.query(c, "SELECT spl_owner, spl_name, spl_type FROM ctx_stoplists WHERE spl_owner IN (USER, 'CTXSYS') "
                + "ORDER BY DECODE(spl_owner, 'CTXSYS', 1, 0), spl_name", rs -> {
                    CtxPreference p = new CtxPreference();
                    p.owner = rs.getString(1);
                    p.name = rs.getString(2);
                    p.prefClass = "STOPLIST";
                    p.object = rs.getString(3);
                    return p;
                });
    }

    /** Einträge einer Stoplist; bei BASIC_STOPLIST ohne Sprache. */
    public List<StopEntry> entries(String owner, String name, String type) throws SQLException {
        boolean multi = StoplistSpec.isMulti(type);
        return Jdbc.query(c, "SELECT spw_type, spw_word, spw_language, spw_pattern FROM ctx_stopwords "
                + "WHERE spw_owner = ? AND spw_stoplist = ? ORDER BY spw_type, spw_language, spw_word", rs -> {
                    StopEntry e = new StopEntry(StopEntry.Type.parse(rs.getString(1)), rs.getString(2), rs.getString(3), rs.getString(4));
                    return multi ? e : e.withoutLanguage();
                }, owner, name);
    }

    public boolean exists(String name) throws SQLException {
        return Jdbc.count(c, "SELECT COUNT(*) FROM ctx_user_stoplists WHERE spl_name = ?", name.toUpperCase(Locale.ROOT)) > 0;
    }

    public void execute(String block) throws SQLException {
        Jdbc.plsql(c, block);
    }

    /** Eigene CONTEXT- und CTXRULE-Indizes (keine Policies, kein CTXCAT) – Ziele für „add stopword“. */
    public List<String> targetIndexes() throws SQLException {
        return Jdbc.query(c, "SELECT ci.idx_name FROM ctx_user_indexes ci JOIN user_indexes ui ON ui.index_name = ci.idx_name "
                + "WHERE ci.idx_type IN ('CONTEXT', 'CTXRULE') AND ci.idx_name " + CtxSentimentDao.NOT_CLASSIFIER_INDEX + " ORDER BY ci.idx_name", rs -> rs.getString(1));
    }

    /** Führt die ALTER-INDEX-Anweisungen einzeln aus; liefert die Zahl der erfolgreichen. */
    public int addToIndex(List<String> statements) throws SQLException {
        int n = 0;
        for (String s : statements) {
            Jdbc.plsql(c, s);
            n++;
        }
        return n;
    }
}
