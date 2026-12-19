package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.*;
import java.sql.*;
import java.util.*;

/**
 * Dokumente-Modul: Basistabelle eines Index blättern und CTX_DOC für einzelne Dokumente
 * (FILTER, MARKUP, HIGHLIGHT, SNIPPET, TOKENS). Schlüssel ist immer die ROWID ({@code ctx_doc.set_key_type('ROWID')}),
 * Ergebnisse kommen über die In-Memory-Varianten (CLOB, PL/SQL-Tabellen) – es entstehen keine Tabellen im Schema.
 * Alle Methoden blockierend (Worker-Thread).
 */
public class CtxDocDao {

    /** Länge der Vorschau in der Dokumentliste. */
    public static final int PREVIEW = 160;
    /** Marker für Treffer im Klartext-Markup (werden in der Anzeige zu Hervorhebungen). */
    public static final String HIT_START = "\u0001";
    public static final String HIT_END = "\u0002";
    public static final String HTML_HIT_START = "<span class=\"hit\">";
    public static final String HTML_HIT_END = "</span>";

    private static final String LABEL_PATTERN = ".*(TITEL|TITLE|BETREFF|SUBJECT|BEZEICHNUNG|UEBERSCHRIFT|ÜBERSCHRIFT|NAME|THEMA|DATEI).*";

    private final Connection c;

    public CtxDocDao(CtxSession s) {
        this.c = s.getConnection();
    }

    /** Ergebnis einer Listenabfrage: eine Seite und die Gesamtzahl. */
    public static class Page {
        public final List<DocRow> rows = new ArrayList<>();
        public long total;
    }

    /** Einstellungen für CTX_DOC.SNIPPET; leere Werte = Standard von Oracle. */
    public static class SnippetOptions {
        public String startTag = "<b>";
        public String endTag = "</b>";
        public String separator = "<b>...</b>";
        public Integer radius;
        public Integer maxLength;
        public boolean entityTranslation = true;
    }

    // ================================================================== Quelle

    public DocSource source(CtxIndexInfo i) throws SQLException {
        DocSource s = new DocSource();
        s.info = i;
        s.index = i.name;
        s.table = i.table;
        s.column = i.column;
        for (String[] col : Jdbc.query(c, "SELECT column_name, data_type FROM user_tab_columns WHERE table_name = ? ORDER BY column_id",
                rs -> new String[]{rs.getString(1), rs.getString(2)}, i.table)) {
            s.columns.add(col);
            if (col[0].equals(i.column)) s.columnType = col[1];
        }
        s.pk = Jdbc.query(c, "SELECT cc.column_name FROM user_constraints k JOIN user_cons_columns cc "
                + "ON cc.constraint_name = k.constraint_name AND cc.table_name = k.table_name "
                + "WHERE k.table_name = ? AND k.constraint_type = 'P' ORDER BY cc.position", rs -> rs.getString(1), i.table);
        for (String[] o : Jdbc.query(c, "SELECT ixo_class, ixo_object FROM ctx_user_index_objects WHERE ixo_index_name = ? ORDER BY ixo_class",
                rs -> new String[]{rs.getString(1), rs.getString(2)}, i.name)) {
            s.objects.put(o[0], o[1]);
        }
        s.values = Jdbc.query(c, "SELECT ixv_class, ixv_attribute, ixv_value FROM ctx_user_index_values WHERE ixv_index_name = ? "
                + "AND ixv_class IN ('DATASTORE', 'FILTER', 'SECTION_GROUP', 'LEXER') ORDER BY ixv_class, ixv_attribute",
                rs -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3)}, i.name);
        s.labelColumn = pickLabel(s);
        List<long[]> parts = Jdbc.query(c, "SELECT ixp_id, ixp_docid_count FROM ctx_user_index_partitions WHERE ixp_index_name = ? ORDER BY ixp_id",
                rs -> new long[]{rs.getLong(1), rs.getLong(2)}, i.name);
        s.partitions = parts.size();
        List<String> candidates = new ArrayList<>();
        long sum = 0;
        if (parts.isEmpty()) {
            candidates.add("DR$" + i.name + "$K");
        } else {
            for (long[] p : parts) {
                candidates.add(String.format("DR$%s#%04d$K", i.name, p[0]));
                sum += p[1];
            }
        }
        for (String t : candidates) {
            if (Jdbc.count(c, "SELECT COUNT(*) FROM user_tables WHERE table_name = ?", t) > 0) s.keyTables.add(t);
        }
        s.rows = Jdbc.count(c, "SELECT COUNT(*) FROM " + q(i.table));
        s.indexed = parts.isEmpty() ? i.docCount : sum;
        CtxIndexDao idx = new CtxIndexDao(c);
        s.changeTables = idx.changeQueueTables(i.name);
        s.pending = Jdbc.count(c, "SELECT COUNT(*) FROM ctx_user_pending WHERE pnd_index_name = ?", i.name);
        for (String t : s.changeTables) s.pending += Jdbc.count(c, "SELECT COUNT(DISTINCT dml_rid) FROM " + q(t));
        s.errors = Jdbc.count(c, "SELECT COUNT(*) FROM ctx_user_index_errors WHERE err_index_name = ?", i.name);
        return s;
    }

    private static String pickLabel(DocSource s) {
        for (String[] col : s.columns) {
            String n = col[0].toUpperCase(Locale.ROOT);
            String t = col[1] == null ? "" : col[1].toUpperCase(Locale.ROOT);
            if (col[0].equals(s.column) || s.pk.contains(col[0]) || !t.contains("CHAR")) continue;
            if (n.matches(LABEL_PATTERN)) return col[0];
        }
        // Text kommt aus Detail-Tabelle, Prozedur oder BLOB: dann wenigstens die erste Textspalte zeigen
        String t0 = s.columnType == null ? "" : s.columnType.toUpperCase(Locale.ROOT);
        String d = s.datastore();
        boolean columnSaysNothing = d.startsWith("DETAIL") || d.startsWith("USER") || d.startsWith("NESTED") || t0.contains("BLOB");
        if (!columnSaysNothing) return null;
        for (String[] col : s.columns) {
            String t = col[1] == null ? "" : col[1].toUpperCase(Locale.ROOT);
            if (!col[0].equals(s.column) && !s.pk.contains(col[0]) && t.contains("CHAR")) return col[0];
        }
        return null;
    }

    // ================================================================== Liste

    /**
     * Eine Seite der Basistabelle mit Status je Zeile (Fehler → ausstehend → indexiert → nicht im Index).
     *
     * @param query        optionale CONTAINS-Abfrage (filtert und sortiert nach Score)
     * @param problemsOnly nur Zeilen, die nicht (aktuell) im Index sind
     */
    public Page list(DocSource s, String query, boolean problemsOnly, int offset, int limit) throws SQLException {
        boolean contains = query != null && !query.trim().isEmpty();
        String inner = innerSelect(s, contains, false);
        String where = problemsOnly ? " WHERE st <> '" + DocRow.INDEXED + "'" : "";
        List<Object> binds = new ArrayList<>(Arrays.asList(s.index, s.index));
        if (contains) binds.add(query.trim());
        Page page = new Page();
        page.total = Jdbc.count(c, "SELECT COUNT(*) FROM (" + inner + ")" + where, binds.toArray());
        List<Object> pb = new ArrayList<>(binds);
        pb.add(Math.max(0, offset));
        pb.add(Math.max(1, limit));
        page.rows.addAll(Jdbc.query(c, "SELECT rid, pk, lbl, pv, sz, st, err_text, sc FROM (" + inner + ")" + where
                + " ORDER BY sc DESC NULLS LAST, o1, o2 OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", CtxDocDao::row, pb.toArray()));
        return page;
    }

    /** Eine Zeile über ihre ROWID (z. B. aus dem Query-Labor oder der Fehlerliste). */
    public DocRow byRowid(DocSource s, String rowid) throws SQLException {
        return Jdbc.single(c, "SELECT rid, pk, lbl, pv, sz, st, err_text, sc FROM (" + innerSelect(s, false, true) + ")",
                CtxDocDao::row, s.index, s.index, rowid);
    }

    private static DocRow row(ResultSet rs) throws SQLException {
        DocRow r = new DocRow();
        r.rowid = rs.getString(1);
        r.key = rs.getString(2);
        r.label = rs.getString(3);
        r.preview = rs.getString(4);
        long sz = rs.getLong(5);
        r.size = rs.wasNull() ? null : sz;
        r.status = rs.getString(6);
        r.errorText = rs.getString(7);
        int sc = rs.getInt(8);
        r.score = rs.wasNull() ? null : sc;
        return r;
    }

    private static String innerSelect(DocSource s, boolean contains, boolean byRowid) {
        String col = "t." + q(s.column);
        String pk = "NULL";
        if (!s.pk.isEmpty()) {
            StringBuilder b = new StringBuilder();
            for (String p : s.pk) b.append(b.length() == 0 ? "" : " || ' · ' || ").append("TO_CHAR(t.").append(q(p)).append(")");
            pk = b.toString();
        }
        String label = s.labelColumn == null ? "NULL" : "SUBSTR(t." + q(s.labelColumn) + ", 1, 200)";
        String ord = s.pk.isEmpty() ? "t.ROWID" : "t." + q(s.pk.get(0));
        StringBuilder k = new StringBuilder();
        for (String kt : s.keyTables) {
            k.append(k.length() == 0 ? "" : " OR ").append("EXISTS (SELECT 1 FROM ").append(q(kt)).append(" k WHERE k.textkey = t.ROWID)");
        }
        StringBuilder chg = new StringBuilder();
        for (String ct : s.changeTables) chg.append(" OR EXISTS (SELECT 1 FROM ").append(q(ct)).append(" c WHERE c.dml_rid = t.ROWID)");
        String status = "CASE WHEN e.err_textkey IS NOT NULL THEN '" + DocRow.ERROR + "' "
                + "WHEN p.pnd_rowid IS NOT NULL" + chg + " THEN '" + DocRow.PENDING + "' "
                + (k.length() > 0 ? "WHEN " + k + " THEN '" + DocRow.INDEXED + "' ELSE '" + DocRow.MISSING + "' "
                                  : "ELSE '" + DocRow.UNKNOWN + "' ")
                + "END";
        return "SELECT ROWIDTOCHAR(t.ROWID) rid, " + pk + " pk, " + label + " lbl, " + previewExpr(s, col) + " pv, "
                + sizeExpr(s, col) + " sz, " + status + " st, e.err_text, " + (contains ? "SCORE(1)" : "NULL") + " sc, "
                + ord + " o1, t.ROWID o2 FROM " + q(s.table) + " t "
                + "LEFT JOIN (SELECT pnd_rowid FROM ctx_user_pending WHERE pnd_index_name = ? GROUP BY pnd_rowid) p ON p.pnd_rowid = t.ROWID "
                + "LEFT JOIN (SELECT err_textkey, MAX(err_text) err_text FROM ctx_user_index_errors WHERE err_index_name = ? "
                + "GROUP BY err_textkey) e ON e.err_textkey = ROWIDTOCHAR(t.ROWID)"
                + (contains ? " WHERE CONTAINS(" + col + ", ?, 1) > 0" : "")
                + (byRowid ? " WHERE t.ROWID = CHARTOROWID(?)" : "");
    }

    private static String previewExpr(DocSource s, String col) {
        String d = s.datastore();
        if (d.startsWith("DETAIL") || d.startsWith("USER") || d.startsWith("NESTED")) return "NULL"; // Spalte ist nur ein Platzhalter
        String t = s.columnType == null ? "" : s.columnType.toUpperCase(Locale.ROOT);
        if (t.equals("CLOB") || t.equals("NCLOB")) return "DBMS_LOB.SUBSTR(" + col + ", " + PREVIEW + ", 1)";
        if (t.contains("CHAR")) return "SUBSTR(" + col + ", 1, " + PREVIEW + ")";
        return "NULL";
    }

    private static String sizeExpr(DocSource s, String col) {
        String d = s.datastore();
        if (d.startsWith("DETAIL") || d.startsWith("USER") || d.startsWith("NESTED")) return "NULL";
        String t = s.columnType == null ? "" : s.columnType.toUpperCase(Locale.ROOT);
        if (t.endsWith("LOB")) return "DBMS_LOB.GETLENGTH(" + col + ")";
        if (t.contains("CHAR")) return "LENGTH(" + col + ")";
        return "NULL";
    }

    // ================================================================== CTX_DOC

    /** CTX_DOC.FILTER: der Text, den Oracle Text indiziert (Klartext oder HTML). */
    public String filter(String index, String rowid, boolean plaintext) throws SQLException {
        SqlLog.query("ctx_doc.filter(" + Jdbc.lit(index) + ", " + Jdbc.lit(rowid) + ", plaintext => " + bool(plaintext) + ")");
        String block = "DECLARE r CLOB; BEGIN ctx_doc.set_key_type('ROWID'); "
                + "ctx_doc.filter(index_name => ?, textkey => ?, restab => r, plaintext => " + bool(plaintext) + "); ? := r; END;";
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.setString(1, index);
            cs.setString(2, rowid);
            cs.registerOutParameter(3, Types.CLOB);
            cs.execute();
            return Jdbc.clobToString(cs.getClob(3));
        }
    }

    /**
     * CTX_DOC.MARKUP. Im Klartext-Modus stehen {@link #HIT_START}/{@link #HIT_END} um die Treffer,
     * sonst {@code <span class="hit">…</span>}.
     */
    public String markup(String index, String rowid, String query, boolean plaintext) throws SQLException {
        SqlLog.query("ctx_doc.markup(" + Jdbc.lit(index) + ", " + Jdbc.lit(rowid) + ", " + Jdbc.lit(query) + ", plaintext => " + bool(plaintext) + ")");
        String block = "DECLARE r CLOB; BEGIN ctx_doc.set_key_type('ROWID'); "
                + "ctx_doc.markup(index_name => ?, textkey => ?, text_query => ?, restab => r, plaintext => " + bool(plaintext)
                + ", starttag => ?, endtag => ?); ? := r; END;";
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.setString(1, index);
            cs.setString(2, rowid);
            cs.setString(3, query);
            cs.setString(4, plaintext ? HIT_START : HTML_HIT_START);
            cs.setString(5, plaintext ? HIT_END : HTML_HIT_END);
            cs.registerOutParameter(6, Types.CLOB);
            cs.execute();
            return Jdbc.clobToString(cs.getClob(6));
        }
    }

    /** CTX_DOC.HIGHLIGHT (Klartext): Fundstellen als {Offset (1-basiert), Länge}. */
    public List<long[]> highlight(String index, String rowid, String query) throws SQLException {
        SqlLog.query("ctx_doc.highlight(" + Jdbc.lit(index) + ", " + Jdbc.lit(rowid) + ", " + Jdbc.lit(query) + ", plaintext => TRUE)");
        String block = "DECLARE h ctx_doc.highlight_tab; " + BUFFER_DECL + " BEGIN ctx_doc.set_key_type('ROWID'); "
                + "ctx_doc.highlight(index_name => ?, textkey => ?, text_query => ?, restab => h, plaintext => TRUE); "
                + "FOR i IN 1 .. h.COUNT LOOP put(h(i).offset || CHR(9) || h(i).length || CHR(10)); END LOOP; r := r || b; ? := r; END;";
        List<long[]> out = new ArrayList<>();
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.setString(1, index);
            cs.setString(2, rowid);
            cs.setString(3, query);
            cs.registerOutParameter(4, Types.CLOB);
            cs.execute();
            String r = Jdbc.clobToString(cs.getClob(4));
            if (r == null) return out;
            for (String line : r.split("\n")) {
                String[] p = line.split("\t");
                if (p.length == 2) out.add(new long[]{Long.parseLong(p[0].trim()), Long.parseLong(p[1].trim())});
            }
        }
        return out;
    }

    /** CTX_DOC.SNIPPET (Funktion mit BOOLEAN-Parameter – daher PL/SQL-Block). */
    public String snippet(String index, String rowid, String query, SnippetOptions o) throws SQLException {
        String call = snippetCall(index, rowid, query, o, true);
        SqlLog.query(snippetCall(index, rowid, query, o, false).replaceAll("\\s+", " "));
        String block = "BEGIN ctx_doc.set_key_type('ROWID'); ? := " + call + "; END;";
        try (CallableStatement cs = c.prepareCall(block)) {
            int i = 1;
            cs.registerOutParameter(i++, Types.VARCHAR);
            cs.setString(i++, index);
            cs.setString(i++, rowid);
            cs.setString(i++, query);
            cs.setString(i++, o.startTag);
            cs.setString(i++, o.endTag);
            cs.setString(i++, o.separator);
            if (o.radius != null) cs.setInt(i++, o.radius);
            if (o.maxLength != null) cs.setInt(i, o.maxLength);
            cs.execute();
            return cs.getString(1);
        }
    }

    private static String snippetCall(String index, String rowid, String query, SnippetOptions o, boolean binds) {
        StringBuilder b = new StringBuilder("ctx_doc.snippet(\n    index_name         => ").append(binds ? "?" : Jdbc.lit(index))
                .append(",\n    textkey            => ").append(binds ? "?" : Jdbc.lit(rowid))
                .append(",\n    text_query         => ").append(binds ? "?" : Jdbc.lit(query))
                .append(",\n    starttag           => ").append(binds ? "?" : Jdbc.lit(o.startTag))
                .append(",\n    endtag             => ").append(binds ? "?" : Jdbc.lit(o.endTag))
                .append(",\n    entity_translation => ").append(bool(o.entityTranslation))
                .append(",\n    separator          => ").append(binds ? "?" : Jdbc.lit(o.separator));
        if (o.radius != null) b.append(",\n    radius             => ").append(binds ? "?" : String.valueOf(o.radius));
        if (o.maxLength != null) b.append(",\n    max_length         => ").append(binds ? "?" : String.valueOf(o.maxLength));
        return b.append(")").toString();
    }

    /** CTX_DOC.TOKENS: {Token, Offset, Länge} in Textreihenfolge. */
    public List<Object[]> tokens(String index, String rowid) throws SQLException {
        SqlLog.query("ctx_doc.tokens(" + Jdbc.lit(index) + ", " + Jdbc.lit(rowid) + ")");
        String block = "DECLARE t ctx_doc.token_tab; " + BUFFER_DECL + " BEGIN ctx_doc.set_key_type('ROWID'); "
                + "ctx_doc.tokens(index_name => ?, textkey => ?, restab => t); "
                + "FOR i IN 1 .. t.COUNT LOOP put(t(i).token || CHR(9) || t(i).offset || CHR(9) || t(i).length || CHR(10)); END LOOP; "
                + "r := r || b; ? := r; END;";
        List<Object[]> out = new ArrayList<>();
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.setString(1, index);
            cs.setString(2, rowid);
            cs.registerOutParameter(3, Types.CLOB);
            cs.execute();
            String r = Jdbc.clobToString(cs.getClob(3));
            if (r == null) return out;
            for (String line : r.split("\n")) {
                String[] p = line.split("\t");
                if (p.length == 3) out.add(new Object[]{p[0], Long.parseLong(p[1].trim()), Long.parseLong(p[2].trim())});
            }
        }
        return out;
    }

    /** Puffer für große Ergebnislisten: VARCHAR2-Stücke an einen CLOB hängen. */
    private static final String BUFFER_DECL = "r CLOB; b VARCHAR2(32767); "
            + "PROCEDURE put(s VARCHAR2) IS BEGIN IF NVL(LENGTH(b), 0) + LENGTH(s) > 32000 THEN r := r || b; b := NULL; END IF; "
            + "b := b || s; END;";

    // ================================================================== Live-SQL (lesbar, mit Literalen)

    public static String filterScript(String index, String rowid, boolean plaintext) {
        return "-- Text, den Oracle Text für dieses Dokument indiziert\n"
                + "DECLARE\n  r CLOB;\nBEGIN\n  ctx_doc.set_key_type('ROWID');\n"
                + "  ctx_doc.filter(\n    index_name => " + Jdbc.lit(index) + ",\n    textkey    => " + Jdbc.lit(rowid)
                + ",\n    restab     => r,\n    plaintext  => " + bool(plaintext) + ");\n"
                + "  dbms_output.put_line(dbms_lob.substr(r, 4000, 1));\nEND;\n/";
    }

    public static String markupScript(String index, String rowid, String query, boolean plaintext) {
        return "-- Dokument mit hervorgehobenen Treffern\n"
                + "DECLARE\n  r CLOB;\nBEGIN\n  ctx_doc.set_key_type('ROWID');\n"
                + "  ctx_doc.markup(\n    index_name => " + Jdbc.lit(index) + ",\n    textkey    => " + Jdbc.lit(rowid)
                + ",\n    text_query => " + Jdbc.lit(query) + ",\n    restab     => r,\n    plaintext  => " + bool(plaintext)
                + ",\n    starttag   => '<<',\n    endtag     => '>>');\n"
                + "  dbms_output.put_line(dbms_lob.substr(r, 4000, 1));\nEND;\n/";
    }

    public static String highlightScript(String index, String rowid, String query) {
        return "-- Fundstellen als Offset/Länge im Klartext\n"
                + "DECLARE\n  h ctx_doc.highlight_tab;\nBEGIN\n  ctx_doc.set_key_type('ROWID');\n"
                + "  ctx_doc.highlight(\n    index_name => " + Jdbc.lit(index) + ",\n    textkey    => " + Jdbc.lit(rowid)
                + ",\n    text_query => " + Jdbc.lit(query) + ",\n    restab     => h,\n    plaintext  => TRUE);\n"
                + "  FOR i IN 1 .. h.COUNT LOOP\n    dbms_output.put_line(h(i).offset || ' / ' || h(i).length);\n  END LOOP;\nEND;\n/";
    }

    public static String snippetScript(String index, String rowid, String query, SnippetOptions o) {
        return "-- Kurzauszug rund um die Treffer\nBEGIN\n  ctx_doc.set_key_type('ROWID');\n  dbms_output.put_line(\n  "
                + snippetCall(index, rowid, query, o, false).replace("\n", "\n  ") + ");\nEND;\n/";
    }

    public static String tokensScript(String index, String rowid) {
        return "-- Tokens, wie der Lexer des Index sie für dieses Dokument bildet\n"
                + "DECLARE\n  t ctx_doc.token_tab;\nBEGIN\n  ctx_doc.set_key_type('ROWID');\n"
                + "  ctx_doc.tokens(\n    index_name => " + Jdbc.lit(index) + ",\n    textkey    => " + Jdbc.lit(rowid)
                + ",\n    restab     => t);\n"
                + "  FOR i IN 1 .. t.COUNT LOOP\n    dbms_output.put_line(t(i).token || ' @ ' || t(i).offset || ' / ' || t(i).length);\n"
                + "  END LOOP;\nEND;\n/";
    }

    private static String bool(boolean b) {
        return b ? "TRUE" : "FALSE";
    }

    private static String q(String ident) {
        return IndexSpec.ident(ident);
    }
}
