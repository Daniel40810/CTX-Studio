package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.CtxPreference;
import com.dan.ctxstudio.model.SectionEntry;
import com.dan.ctxstudio.model.SectionEntry.Kind;
import java.sql.*;
import java.util.*;

/**
 * Section Groups: Katalog (eigene + CTXSYS), Sections aus CTX_SECTIONS, erlaubte Section-Arten je Gruppentyp
 * (datengetrieben aus CTX_OBJECT_ATTRIBUTES) und die Section-Kopien bestehender Indizes.
 */
public class CtxSectionGroupDao {

    private final Connection c;

    public CtxSectionGroupDao(CtxSession s) {
        this.c = s.getConnection();
    }

    /** Section Groups als Katalogeinträge: Klasse SECTION_GROUP, Objekt = Gruppentyp. */
    public List<CtxPreference> catalog() throws SQLException {
        return Jdbc.query(c, "SELECT sgp_owner, sgp_name, sgp_type FROM ctx_section_groups WHERE sgp_owner IN (USER, 'CTXSYS') "
                + "ORDER BY DECODE(sgp_owner, 'CTXSYS', 1, 0), sgp_name", rs -> {
                    CtxPreference p = new CtxPreference();
                    p.owner = rs.getString(1);
                    p.name = rs.getString(2);
                    p.prefClass = "SECTION_GROUP";
                    p.object = rs.getString(3);
                    return p;
                });
    }

    public List<SectionEntry> sections(String owner, String group) throws SQLException {
        return Jdbc.query(c, "SELECT sec_type, sec_id, sec_name, sec_tag, sec_visible, sec_datatype FROM ctx_sections "
                + "WHERE sec_owner = ? AND sec_section_group = ? ORDER BY sec_id", rs -> {
                    String type = rs.getString(1);
                    int id = rs.getInt(2);
                    Integer secId = rs.wasNull() ? null : id;
                    return new SectionEntry(Kind.parse(type), type, rs.getString(3), rs.getString(4),
                            "Y".equals(rs.getString(5)), rs.getString(6), secId);
                }, owner, group);
    }

    /** Erlaubte Section-Arten je Gruppentyp, z. B. HTML_SECTION_GROUP → ZONE, FIELD, SPECIAL, MDATA, SDATA … */
    public Map<String, Set<Kind>> allowedKinds() throws SQLException {
        Map<String, Set<Kind>> m = new HashMap<>();
        for (String[] r : Jdbc.query(c, "SELECT oat_object, oat_attribute FROM ctx_object_attributes "
                + "WHERE oat_class = 'SECTION_GROUP' AND oat_datatype = 'INTEGER' "
                + "AND oat_attribute IN ('ZONE', 'FIELD', 'ATTR', 'SPECIAL', 'STOP', 'MDATA', 'SDATA', 'NDATA', 'MVDATA')",
                rs -> new String[]{rs.getString(1), rs.getString(2)})) {
            m.computeIfAbsent(r[0], k -> EnumSet.noneOf(Kind.class)).add(Kind.parse(r[1]));
        }
        return m;
    }

    public boolean exists(String name) throws SQLException {
        return Jdbc.count(c, "SELECT COUNT(*) FROM ctx_user_section_groups WHERE sgp_name = ?", name.toUpperCase(Locale.ROOT)) > 0;
    }

    /** Eigene CONTEXT-Indizes mit dem Typ ihrer Section Group: {Index, Gruppentyp}. */
    public List<String[]> targetIndexes() throws SQLException {
        return Jdbc.query(c, "SELECT ci.idx_name, o.ixo_object FROM ctx_user_indexes ci "
                + "JOIN user_indexes ui ON ui.index_name = ci.idx_name "
                + "LEFT JOIN ctx_user_index_objects o ON o.ixo_index_name = ci.idx_name AND o.ixo_class = 'SECTION_GROUP' "
                + "WHERE ci.idx_type = 'CONTEXT' AND ci.idx_name " + CtxSentimentDao.NOT_CLASSIFIER_INDEX + " ORDER BY ci.idx_name", rs -> new String[]{rs.getString(1), rs.getString(2)});
    }

    /** Schlüssel der Sections, die die Indizes schon haben (benannte Sections und Stop-Sections), je Index. */
    public Map<String, Set<String>> indexSections() throws SQLException {
        Map<String, Set<String>> m = new HashMap<>();
        for (String[] r : Jdbc.query(c, "SELECT isc_idx_name, isc_sec_type, isc_sec_name, isc_sec_tag FROM ctx_user_index_sections",
                rs -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)})) {
            Kind k = Kind.parse(r[1]);
            if (r[2] == null && k != Kind.STOP) continue; // Systemsections ohne Namen (COLUMN SDATA …)
            m.computeIfAbsent(r[0], x -> new HashSet<>()).add(SectionEntry.of(k, r[2], r[3], false, null).key());
        }
        return m;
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
