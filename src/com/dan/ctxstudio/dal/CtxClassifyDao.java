package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.ClusterSet;
import com.dan.ctxstudio.model.CtxIndexInfo;
import com.dan.ctxstudio.model.CtxIndexType;
import com.dan.ctxstudio.model.EvalReport;
import com.dan.ctxstudio.model.RuleIndex;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Klassifikation und Clustering: CTXRULE-Indizes und ihre Regeltabellen, MATCHES, Auswertung gegen bekannte
 * Kategorien, Training (CTX_CLS.TRAIN) und Clustering (CTX_CLS.CLUSTERING im Speicher).
 * <p>
 * Zwei Eigenheiten von 21c, an der Datenbank geprüft: KMEAN scheitert, solange die Session ein Komma als
 * Dezimalzeichen hat (ORA-00936 in drvodm.odm_genmodel) und lässt dann ein DRCL-Modell liegen – deshalb laufen
 * alle CTX_CLS-Aufrufe mit NLS_NUMERIC_CHARACTERS '.,', und nach einem Fehler werden neue DRCL-Modelle entfernt.
 * Ein SVM-Training legt ein DRM$-Modell an, das der CTXRULE-Index bei jeder Abfrage braucht.
 */
public class CtxClassifyDao {

    public static final String TEMP_VIEW = "CTXS_TEST_TRAIN_V";
    public static final String TEMP_PREF = "CTXS_TEST_CLUSTER";
    public static final String TEMP_TABLE = "CTXS_TEST_KLASSE";
    public static final String TEMP_INDEX = "CTXS_TEST_KLASSE_IX";
    private static final Pattern NAME = Pattern.compile("[A-Z][A-Z0-9_$#]{0,29}");

    /** CONTEXT-Index als Dokumentquelle. */
    public static final class Source {
        public String index, table, key, keyType, text, textType, datastore;
        /** Basistabelle hat eine Kategoriespalte oder es gibt eine Zuordnungstabelle TABELLE_…KAT… – gute Wahl für Auswertung und Training. */
        public boolean labeled;

        public boolean numericKey() { return "NUMBER".equals(keyType); }

        /** Text steht direkt in der Spalte (sonst taugt sie nicht für MATCHES/Vorschau). */
        public boolean directText() {
            return (datastore == null || "DIRECT_DATASTORE".equals(datastore)) && textType != null
                    && (textType.contains("CHAR") || "CLOB".equals(textType));
        }

        /** Ausdruck für eine Textvorschau. */
        public String previewExpr(String alias, int len) {
            if (!directText()) return "NULL";
            return "CLOB".equals(textType) ? "DBMS_LOB.SUBSTR(" + alias + "." + text + ", " + len + ", 1)" : "SUBSTR(" + alias + "." + text + ", 1, " + len + ")";
        }

        @Override public String toString() { return index; }
    }

    /** Woher die Soll-Kategorie stammt. */
    public static final class EvalSpec {
        public Source source;
        public boolean fromColumn = true;
        public String actualColumn;
        public String mapTable, mapDoc, mapCat;
        public String filter;
    }

    public static final class TrainSpec {
        public Source source;
        public String catTable, catDoc, catCat;
        public boolean svm;
        public String pref;
        /** Neue Preference mit diesen Attributen anlegen (null = vorhandene oder Standard). */
        public Map<String, String> newPrefAttributes;
        public String resultTable;
        public boolean createIndex = true;
        public String indexName;
        public int holdout;
        /** Vorhandener Klassifikator, der ersetzt wird (oder null). */
        public RuleIndex replace;
        /** Dessen SVM-Modell, falls bekannt (wird beim Ersetzen mit gelöscht). */
        public String replaceModel;

        String trainTable() { return holdout > 0 ? TEMP_VIEW : catTable; }

        String buildTable() { return replace != null ? TEMP_TABLE : resultTable; }

        String buildIndex() { return replace != null ? TEMP_INDEX : indexName; }
    }

    public static final class TrainResult {
        public String table, index, model;
        public long rows;
        public long millis;
    }

    public static final class ClusterSpec {
        public Source source;
        public String query;
        public boolean textk;
        public final Map<String, String> attributes = new LinkedHashMap<>();
    }

    private final Connection c;
    private final CtxSession session;

    public CtxClassifyDao(CtxSession s) {
        this.session = s;
        this.c = s.getConnection();
    }

    static boolean validName(String n) {
        return n != null && NAME.matcher(n).matches();
    }

    private static String need(String n) throws SQLException {
        if (!validName(n)) throw new SQLException("Ungültiger Name: " + n);
        return n;
    }

    // ================================================================== Katalog

    public List<RuleIndex> ruleIndexes() throws SQLException {
        List<RuleIndex> out = new ArrayList<>();
        Map<String, String> classifier = new HashMap<>();
        for (String[] r : Jdbc.query(c, "SELECT ixo_index_name, ixo_object FROM ctx_user_index_objects WHERE ixo_class = 'CLASSIFIER'",
                rs -> new String[]{rs.getString(1), rs.getString(2)})) classifier.put(r[0], r[1]);
        for (CtxIndexInfo i : new CtxIndexDao(session).listIndexes()) {
            if (i.policy || i.type != CtxIndexType.CTXRULE) continue;
            RuleIndex ri = new RuleIndex();
            ri.index = i.name;
            ri.table = i.table;
            ri.ruleColumn = i.column;
            ri.status = i.displayStatus();
            ri.docCount = i.docCount;
            ri.pending = i.pending;
            ri.errors = i.errors;
            ri.classifier = classifier.getOrDefault(i.name, "RULE_CLASSIFIER");
            for (Object[] col : Jdbc.query(c, "SELECT column_name, data_type, data_length FROM user_tab_columns WHERE table_name = ? ORDER BY column_id",
                    rs -> new Object[]{rs.getString(1), rs.getString(2), rs.getInt(3)}, i.table)) {
                ri.columns.add(new RuleIndex.Column((String) col[0], (String) col[1], (Integer) col[2]));
            }
            RuleIndex.Column rc = ri.column(ri.ruleColumn);
            ri.ruleType = rc == null ? null : rc.type;
            detectColumns(ri);
            out.add(ri);
        }
        return out;
    }

    /** Kategorie- und Konfidenzspalte am Namen erkennen. */
    static void detectColumns(RuleIndex ri) {
        RuleIndex.Column cat = null, conf = null, firstNum = null;
        for (RuleIndex.Column col : ri.columns) {
            if (!col.isNumber() || col.name.equals(ri.ruleColumn)) continue;
            String n = col.name;
            if (firstNum == null) firstNum = col;
            if (cat == null && (n.contains("CAT") || n.contains("KAT") || n.contains("KLASSE") || n.contains("CLASS"))) cat = col;
            if (conf == null && (n.contains("CONF") || n.contains("KONF") || n.contains("SCORE") || n.contains("GEWICHT"))) conf = col;
        }
        if (cat == null) cat = firstNum;
        if (conf == cat) conf = null;
        ri.catColumn = cat == null ? null : cat.name;
        ri.confColumn = ri.isSvm() ? null : conf == null ? null : conf.name;
    }

    /** Eigene CONTEXT-Indizes mit Basistabelle, Schlüssel, Textspalte und Datastore. */
    public List<Source> sources() throws SQLException {
        Map<String, String> ds = new HashMap<>();
        for (String[] r : Jdbc.query(c, "SELECT ixo_index_name, ixo_object FROM ctx_user_index_objects WHERE ixo_class = 'DATASTORE'",
                rs -> new String[]{rs.getString(1), rs.getString(2)})) ds.put(r[0], r[1]);
        List<Source> out = new ArrayList<>();
        for (String[] r : Jdbc.query(c, "SELECT ci.idx_name, ci.idx_table, ci.idx_key_name, ci.idx_text_name, "
                + "(SELECT data_type FROM user_tab_columns WHERE table_name = ci.idx_table AND column_name = ci.idx_text_name), "
                + "(SELECT cc.column_name FROM user_constraints k JOIN user_cons_columns cc ON cc.constraint_name = k.constraint_name "
                + "  WHERE k.table_name = ci.idx_table AND k.constraint_type = 'P' AND ROWNUM = 1), "
                + "(SELECT COUNT(*) FROM user_tab_columns x WHERE x.table_name = ci.idx_table AND x.data_type = 'NUMBER' "
                + "  AND (x.column_name LIKE '%KAT%' OR x.column_name LIKE '%CAT%' OR x.column_name LIKE '%SOLL%')) "
                + "+ (SELECT COUNT(*) FROM user_tables t WHERE t.table_name LIKE ci.idx_table || '\\_%KAT%' ESCAPE '\\' "
                + "  OR t.table_name LIKE ci.idx_table || '\\_%CAT%' ESCAPE '\\') "
                + "FROM ctx_user_indexes ci JOIN user_indexes ui ON ui.index_name = ci.idx_name "
                + "WHERE ci.idx_type = 'CONTEXT' AND ci.idx_name " + CtxSentimentDao.NOT_CLASSIFIER_INDEX + " ORDER BY ci.idx_name",
                rs -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7)})) {
            Source s = new Source();
            s.labeled = r[6] != null && !"0".equals(r[6]);
            s.index = r[0];
            s.table = r[1];
            s.key = r[2] != null ? r[2] : r[5];
            s.text = r[3];
            s.textType = r[4];
            s.datastore = ds.get(r[0]);
            if (s.key != null) {
                s.keyType = Jdbc.single(c, "SELECT data_type FROM user_tab_columns WHERE table_name = ? AND column_name = ?",
                        rs -> rs.getString(1), s.table, s.key);
            }
            out.add(s);
        }
        return out;
    }

    /** Paare von Clustering-Ergebnistabellen, erkannt an ihren Spalten; gepaart über den längsten gemeinsamen Präfix. */
    public List<String[]> clusterResults() throws SQLException {
        List<String> docTabs = Jdbc.query(c, "SELECT table_name FROM user_tab_columns WHERE column_name IN ('DOCID', 'CLUSTERID', 'SCORE') "
                + "AND table_name NOT LIKE 'DR$%' GROUP BY table_name HAVING COUNT(*) = 3 ORDER BY 1", rs -> rs.getString(1));
        List<String> grpTabs = Jdbc.query(c, "SELECT table_name FROM user_tab_columns WHERE column_name IN ('CLUSTERID', 'DESCRIPT', 'LABEL', 'SZE', "
                + "'QUALITY_SCORE', 'PARENT') AND table_name NOT LIKE 'DR$%' GROUP BY table_name HAVING COUNT(*) = 6 ORDER BY 1", rs -> rs.getString(1));
        List<String[]> out = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (String d : docTabs) {
            String best = null;
            int bestLen = -1;
            for (String g : grpTabs) {
                if (used.contains(g)) continue;
                int l = 0;
                while (l < Math.min(d.length(), g.length()) && d.charAt(l) == g.charAt(l)) l++;
                if (l > bestLen) { bestLen = l; best = g; }
            }
            if (best != null) {
                used.add(best);
                out.add(new String[]{d, best});
            }
        }
        return out;
    }

    /** Classifier-Preferences eines Objekts (RULE_CLASSIFIER, SVM_CLASSIFIER, SENTIMENT_CLASSIFIER). */
    public List<String> classifierPrefs(String object) throws SQLException {
        return Jdbc.query(c, "SELECT pre_name FROM ctx_user_preferences WHERE pre_class = 'CLASSIFIER' AND pre_object = ? ORDER BY pre_name",
                rs -> rs.getString(1), object);
    }

    /** Attribute eines Classifier-Objekts: {Name, Standard, Beschreibung}. */
    public List<String[]> objectAttributes(String object) throws SQLException {
        return Jdbc.query(c, "SELECT oat_attribute, oat_default, oat_description FROM ctx_object_attributes WHERE oat_class = 'CLASSIFIER' "
                + "AND oat_object = ? ORDER BY oat_attribute", rs -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3)}, object);
    }

    public boolean preferenceExists(String name) throws SQLException {
        return Jdbc.count(c, "SELECT COUNT(*) FROM ctx_user_preferences WHERE pre_name = ?", name) > 0;
    }

    public List<String> tables() throws SQLException {
        return Jdbc.query(c, "SELECT table_name FROM user_tables WHERE table_name NOT LIKE 'DR$%' AND table_name NOT LIKE 'BIN$%' "
                + "AND table_name NOT LIKE 'DM$%' ORDER BY 1", rs -> rs.getString(1));
    }

    /** {Spaltenname, Typ} einer Tabelle. */
    public List<String[]> columns(String table) throws SQLException {
        return Jdbc.query(c, "SELECT column_name, data_type FROM user_tab_columns WHERE table_name = ? ORDER BY column_id",
                rs -> new String[]{rs.getString(1), rs.getString(2)}, table);
    }

    public boolean tableExists(String t) throws SQLException {
        return Jdbc.count(c, "SELECT COUNT(*) FROM user_objects WHERE object_name = ? AND object_type IN ('TABLE', 'VIEW')", t) > 0;
    }

    public boolean indexExists(String t) throws SQLException {
        return Jdbc.count(c, "SELECT COUNT(*) FROM user_indexes WHERE index_name = ?", t) > 0;
    }

    /**
     * Vorschlag für eine Namenstabelle der Kategorien: Tabelle mit Zahlenspalte (ID oder *_ID) und Textspalte
     * (NAME, BEZEICHNUNG, LABEL, TITEL), die nach {@link #categoryRank} am besten passt. {Tabelle, ID-Spalte, Namensspalte} oder null.
     */
    public String[] suggestCategoryTable(RuleIndex ri, Collection<Long> ids) throws SQLException {
        if (ids.isEmpty()) return null;
        List<String[]> cand = Jdbc.query(c, "SELECT a.table_name, a.column_name, b.column_name FROM user_tab_columns a "
                + "JOIN user_tab_columns b ON b.table_name = a.table_name "
                + "WHERE a.data_type = 'NUMBER' AND (a.column_name = 'ID' OR a.column_name LIKE '%\\_ID' ESCAPE '\\') "
                + "AND b.data_type LIKE '%CHAR%' AND b.column_name IN ('NAME', 'BEZEICHNUNG', 'LABEL', 'TITEL', 'KATEGORIE', 'KLASSE') "
                + "AND a.table_name NOT LIKE 'DR$%' ORDER BY a.table_name",
                rs -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3)});
        String[] best = null;
        int bestRank = 0;
        long bestHits = 0, bestRows = 0;
        StringBuilder in = new StringBuilder();
        for (Long id : ids) { if (in.length() > 0) in.append(','); in.append(id); }
        for (String[] k : cand) {
            if (!validName(k[0]) || !validName(k[1])) continue;
            long[] n;
            try {
                n = Jdbc.single(c, "SELECT COUNT(DISTINCT CASE WHEN " + k[1] + " IN (" + in + ") THEN " + k[1] + " END), COUNT(*) FROM " + k[0],
                        rs -> new long[]{rs.getLong(1), rs.getLong(2)});
            } catch (SQLException e) {
                continue;
            }
            int rank = categoryRank(ri, k[0], k[1], ids.size(), n[0], n[1]);
            if (rank == 0 || rank < bestRank) continue;
            if (rank > bestRank || n[0] > bestHits || (n[0] == bestHits && n[1] < bestRows)) {
                best = k;
                bestRank = rank;
                bestHits = n[0];
                bestRows = n[1];
            }
        }
        return best;
    }

    /**
     * Wie gut eine Tabelle als Namensliste passt (0 = gar nicht). Dass die Nummern vorkommen, reicht nicht: IDs ab 1 hat fast jede Tabelle.
     * 4 = die Regeltabelle selbst, 3 = die Kategoriespalte heißt nach der Tabelle (KATEGORIE_ID → KATEGORIE),
     * 2 = der Name klingt nach Kategorien, 1 = genau so viele Zeilen wie Kategorien.
     */
    static int categoryRank(RuleIndex ri, String table, String idColumn, int wanted, long hits, long rows) {
        if (hits == 0) return 0;
        if (table.equals(ri.table)) return idColumn.equals(ri.catColumn) ? 4 : 0;
        if (ri.catColumn != null && ri.catColumn.equals(table + "_ID") && hits * 2 >= wanted) return 3;
        if (hits < wanted) return 0;
        for (String s : new String[]{"KATEG", "CATEG", "KLASS", "CLASS", "LABEL"}) if (table.contains(s)) return 2;
        return rows == wanted ? 1 : 0;
    }

    /** Kategorien, die in einer Regeltabelle vorkommen (negative IDs wie die SVM-Modellzeile -1 ausgenommen). */
    public List<Long> categoryIds(RuleIndex ri) throws SQLException {
        if (ri.catColumn == null) return new ArrayList<>();
        return Jdbc.query(c, "SELECT DISTINCT " + need(ri.catColumn) + " FROM " + need(ri.table) + " WHERE " + ri.catColumn + " >= 0 ORDER BY 1",
                rs -> rs.getLong(1));
    }

    public Map<Long, String> categoryNames(String table, String idCol, String nameCol) throws SQLException {
        Map<Long, String> m = new TreeMap<>();
        if (!validName(table) || !validName(idCol) || !validName(nameCol)) return m;
        for (Object[] r : Jdbc.query(c, "SELECT " + idCol + ", " + nameCol + " FROM " + table, rs -> new Object[]{rs.getLong(1), rs.getString(2)})) {
            m.put((Long) r[0], (String) r[1]);
        }
        return m;
    }

    // ================================================================== Regeln

    /** Eine ausstehende Änderung an der Regeltabelle. */
    public static final class RuleEdit {
        public enum Kind { INSERT, UPDATE, DELETE }
        public final Kind kind;
        public final String rowid;
        public final Map<String, Object> values;

        public RuleEdit(Kind kind, String rowid, Map<String, Object> values) {
            this.kind = kind;
            this.rowid = rowid;
            this.values = values == null ? new LinkedHashMap<>() : values;
        }
    }

    /** Zeilen der Regeltabelle: {ROWID, Werte der lesbaren Spalten …} (LOBs als Länge). */
    public List<Object[]> rules(RuleIndex ri) throws SQLException {
        StringBuilder sel = new StringBuilder("SELECT ROWIDTOCHAR(ROWID)");
        for (RuleIndex.Column col : ri.columns) {
            if (col.editable()) sel.append(", ").append(col.name);
            else if ("BLOB".equals(col.type) || "CLOB".equals(col.type)) sel.append(", DBMS_LOB.GETLENGTH(").append(col.name).append(')');
            else sel.append(", TO_CHAR(").append(col.name).append(')');
        }
        sel.append(" FROM ").append(need(ri.table)).append(" ORDER BY ");
        if (ri.catColumn != null) sel.append(ri.catColumn).append(", ");
        if (ri.confColumn != null) sel.append(ri.confColumn).append(" DESC, ");
        sel.append("ROWID");
        int n = ri.columns.size();
        return Jdbc.query(c, sel.toString(), rs -> {
            Object[] row = new Object[n + 1];
            row[0] = rs.getString(1);
            for (int i = 0; i < n; i++) {
                Object v = rs.getObject(i + 2);
                row[i + 1] = v instanceof BigDecimal ? normalize((BigDecimal) v) : v;
            }
            return row;
        });
    }

    private static Object normalize(BigDecimal b) {
        try {
            return b.scale() <= 0 || b.stripTrailingZeros().scale() <= 0 ? (Object) b.longValueExact() : b;
        } catch (ArithmeticException e) {
            return b;
        }
    }

    /** Indexfehler je Zeile: ROWID → Fehlertext. */
    public Map<String, String> ruleErrors(String index) throws SQLException {
        Map<String, String> m = new HashMap<>();
        for (String[] r : Jdbc.query(c, "SELECT err_textkey, err_text FROM ctx_user_index_errors WHERE err_index_name = ? ORDER BY err_timestamp",
                rs -> new String[]{rs.getString(1), rs.getString(2)}, index)) m.put(r[0], r[1]);
        return m;
    }

    /** Lesbares SQL einer Änderung. */
    public static String dml(RuleIndex ri, RuleEdit e) {
        switch (e.kind) {
            case INSERT: {
                StringBuilder cols = new StringBuilder(), vals = new StringBuilder();
                for (Map.Entry<String, Object> v : e.values.entrySet()) {
                    if (cols.length() > 0) { cols.append(", "); vals.append(", "); }
                    cols.append(v.getKey());
                    vals.append(literal(v.getValue()));
                }
                return "INSERT INTO " + ri.table + " (" + cols + ") VALUES (" + vals + ")";
            }
            case UPDATE: {
                StringBuilder set = new StringBuilder();
                for (Map.Entry<String, Object> v : e.values.entrySet()) {
                    if (set.length() > 0) set.append(", ");
                    set.append(v.getKey()).append(" = ").append(literal(v.getValue()));
                }
                return "UPDATE " + ri.table + " SET " + set + " WHERE ROWID = CHARTOROWID(" + Jdbc.lit(e.rowid) + ")";
            }
            default:
                return "DELETE FROM " + ri.table + " WHERE ROWID = CHARTOROWID(" + Jdbc.lit(e.rowid) + ")";
        }
    }

    private static String literal(Object v) {
        if (v == null) return "NULL";
        if (v instanceof Number) return v.toString();
        return Jdbc.lit(v.toString());
    }

    /** Änderungen in einer Transaktion ausführen, festschreiben und den CTXRULE-Index synchronisieren. */
    public void applyRules(RuleIndex ri, List<RuleEdit> edits) throws SQLException {
        need(ri.table);
        boolean auto = c.getAutoCommit();
        c.setAutoCommit(false);
        try {
            for (RuleEdit e : edits) {
                List<Object> params = new ArrayList<>();
                String sql;
                switch (e.kind) {
                    case INSERT: {
                        StringBuilder cols = new StringBuilder(), q = new StringBuilder();
                        for (Map.Entry<String, Object> v : e.values.entrySet()) {
                            if (cols.length() > 0) { cols.append(", "); q.append(", "); }
                            cols.append(need(v.getKey()));
                            q.append('?');
                            params.add(v.getValue());
                        }
                        sql = "INSERT INTO " + ri.table + " (" + cols + ") VALUES (" + q + ")";
                        break;
                    }
                    case UPDATE: {
                        StringBuilder set = new StringBuilder();
                        for (Map.Entry<String, Object> v : e.values.entrySet()) {
                            if (set.length() > 0) set.append(", ");
                            set.append(need(v.getKey())).append(" = ?");
                            params.add(v.getValue());
                        }
                        sql = "UPDATE " + ri.table + " SET " + set + " WHERE ROWID = CHARTOROWID(?)";
                        params.add(e.rowid);
                        break;
                    }
                    default:
                        sql = "DELETE FROM " + ri.table + " WHERE ROWID = CHARTOROWID(?)";
                        params.add(e.rowid);
                }
                SqlLog.sql(dml(ri, e));
                try (PreparedStatement ps = c.prepareStatement(sql)) {
                    for (int i = 0; i < params.size(); i++) {
                        if (params.get(i) == null) ps.setNull(i + 1, Types.VARCHAR); else ps.setObject(i + 1, params.get(i));
                    }
                    ps.executeUpdate();
                }
            }
            c.commit();
            SqlLog.sql("COMMIT");
        } catch (SQLException e) {
            c.rollback();
            SqlLog.sql("ROLLBACK");
            throw e;
        } finally {
            c.setAutoCommit(auto);
        }
        sync(ri.index);
    }

    public void sync(String index) throws SQLException {
        Jdbc.plsql(c, "BEGIN ctx_ddl.sync_index(" + Jdbc.lit(index) + "); END;");
    }

    // ================================================================== MATCHES

    /** Greifende Regeln: {Kategorie, Regeltext (SVM: null), Konfidenz bzw. MATCH_SCORE, ROWID}. */
    public List<Object[]> matches(RuleIndex ri, String text) throws SQLException {
        String cat = ri.catColumn == null ? "NULL" : ri.catColumn;
        String sql;
        if (ri.isSvm()) {
            sql = "SELECT " + cat + ", NULL, MATCH_SCORE(1), ROWIDTOCHAR(ROWID) FROM " + need(ri.table)
                    + " WHERE MATCHES(" + ri.ruleColumn + ", ?, 1) > 0 ORDER BY 3 DESC";
        } else {
            sql = "SELECT " + cat + ", " + ri.ruleColumn + ", " + (ri.confColumn == null ? "NULL" : ri.confColumn) + ", ROWIDTOCHAR(ROWID) FROM "
                    + need(ri.table) + " WHERE MATCHES(" + ri.ruleColumn + ", ?) > 0 ORDER BY 1, 3 DESC";
        }
        return Jdbc.query(c, sql, rs -> new Object[]{rs.getObject(1) == null ? null : rs.getLong(1), rs.getString(2),
                rs.getObject(3) == null ? null : rs.getDouble(3), rs.getString(4)}, text);
    }

    public static String matchesScript(RuleIndex ri) {
        if (ri.isSvm()) return "SELECT " + ri.catColumn + ", MATCH_SCORE(1)\n  FROM " + ri.table + "\n WHERE MATCHES(" + ri.ruleColumn
                + ", :text, 1) > 0\n ORDER BY 2 DESC;";
        return "SELECT " + ri.catColumn + ", " + ri.ruleColumn + (ri.confColumn == null ? "" : ", " + ri.confColumn) + "\n  FROM " + ri.table
                + "\n WHERE MATCHES(" + ri.ruleColumn + ", :text) > 0;";
    }

    /**
     * Markiert, welche Wörter eine Regel im Text treffen: CTX_DOC.POLICY_MARKUP mit der Regel als Abfrage und einem
     * CONTEXT-Index als Policy. Treffer zwischen \u0001 und \u0002.
     */
    public String markup(String policyIndex, String text, String query) throws SQLException {
        String block = "DECLARE r CLOB; BEGIN ctx_doc.policy_markup(policy_name => ?, document => ?, text_query => ?, restab => r, "
                + "plaintext => TRUE, starttag => CHR(1), endtag => CHR(2)); ? := r; END;";
        SqlLog.query("ctx_doc.policy_markup(" + Jdbc.lit(policyIndex) + ", :text, " + Jdbc.lit(query) + ", :res, plaintext => TRUE)");
        try (CallableStatement cs = c.prepareCall(block)) {
            cs.setString(1, policyIndex);
            cs.setString(2, text);
            cs.setString(3, query);
            cs.registerOutParameter(4, Types.CLOB);
            cs.execute();
            return Jdbc.clobToString(cs.getClob(4));
        }
    }

    /** Text eines Dokuments aus der Basistabelle (nur bei Text direkt in der Spalte). */
    public String docText(Source s, String key) throws SQLException {
        if (!s.directText()) return null;
        String expr = "CLOB".equals(s.textType) ? s.text : "TO_CLOB(" + s.text + ")";
        return Jdbc.clobQuery(c, "SELECT " + expr + " FROM " + need(s.table) + " WHERE " + need(s.key) + " = ?", key);
    }

    public String rowidOf(Source s, String key) throws SQLException {
        return Jdbc.single(c, "SELECT ROWIDTOCHAR(ROWID) FROM " + need(s.table) + " WHERE " + need(s.key) + " = ?", rs -> rs.getString(1), key);
    }

    /** Erste Dokumente einer Quelle für die Auswahl: {Schlüssel, Vorschau}. */
    public List<String[]> sampleDocs(Source s, String filter, int max) throws SQLException {
        String sql = "SELECT TO_CHAR(d." + need(s.key) + "), " + s.previewExpr("d", 120) + " FROM " + need(s.table) + " d"
                + (filter == null || filter.trim().isEmpty() ? "" : " WHERE " + filter) + " ORDER BY d." + s.key + " FETCH FIRST " + max + " ROWS ONLY";
        return Jdbc.query(c, sql, rs -> new String[]{rs.getString(1), rs.getString(2)});
    }

    // ================================================================== Auswertung

    public static String predictionSql(RuleIndex ri, EvalSpec s) {
        Source src = s.source;
        String where = s.filter == null || s.filter.trim().isEmpty() ? "" : "\n   AND (" + s.filter.trim() + ")";
        if (ri.isSvm()) {
            return "SELECT TO_CHAR(d." + src.key + ") k, r." + ri.catColumn + " cat, MATCH_SCORE(1) score\n  FROM " + src.table + " d, " + ri.table + " r"
                    + "\n WHERE MATCHES(r." + ri.ruleColumn + ", d." + src.text + ", 1) > 0" + where;
        }
        return "SELECT TO_CHAR(d." + src.key + ") k, r." + ri.catColumn + " cat, " + (ri.confColumn == null ? "1" : "NVL(r." + ri.confColumn + ", 1)")
                + " score\n  FROM " + src.table + " d, " + ri.table + " r\n WHERE MATCHES(r." + ri.ruleColumn + ", d." + src.text + ") > 0" + where;
    }

    public static String actualSql(EvalSpec s) {
        Source src = s.source;
        String where = s.filter == null || s.filter.trim().isEmpty() ? "" : " AND (" + s.filter.trim() + ")";
        if (s.fromColumn) {
            return "SELECT TO_CHAR(d." + src.key + ") k, d." + s.actualColumn + " cat, " + src.previewExpr("d", 160) + " txt\n  FROM "
                    + src.table + " d\n WHERE d." + s.actualColumn + " IS NOT NULL" + where;
        }
        return "SELECT TO_CHAR(d." + src.key + ") k, m." + s.mapCat + " cat, " + src.previewExpr("d", 160) + " txt\n  FROM " + src.table + " d\n  JOIN "
                + s.mapTable + " m ON m." + s.mapDoc + " = d." + src.key + "\n WHERE 1 = 1" + where;
    }

    public EvalReport evaluate(RuleIndex ri, EvalSpec s) throws SQLException {
        if (ri.catColumn == null) throw new SQLException("Die Regeltabelle " + ri.table + " hat keine Kategoriespalte (Zahl).");
        if (!s.source.directText()) throw new SQLException("Der Index " + s.source.index + " liest seinen Text nicht direkt aus der Spalte "
                + "(Datastore " + s.source.datastore + ") – MATCHES braucht den Text selbst.");
        need(s.source.table);
        need(s.source.key);
        if (s.fromColumn) need(s.actualColumn); else { need(s.mapTable); need(s.mapDoc); need(s.mapCat); }
        long t0 = System.currentTimeMillis();
        EvalReport r = new EvalReport();
        Map<String, EvalReport.DocResult> byKey = new LinkedHashMap<>();
        for (Object[] row : Jdbc.query(c, actualSql(s), rs -> new Object[]{rs.getString(1), rs.getLong(2), rs.getString(3)})) {
            EvalReport.DocResult d = byKey.computeIfAbsent((String) row[0], EvalReport.DocResult::new);
            d.actual.add((Long) row[1]);
            d.preview = (String) row[2];
        }
        for (Object[] row : Jdbc.query(c, predictionSql(ri, s), rs -> new Object[]{rs.getString(1), rs.getLong(2), rs.getDouble(3)})) {
            EvalReport.DocResult d = byKey.get((String) row[0]);
            if (d == null) continue;
            Long cat = (Long) row[1];
            double sc = (Double) row[2];
            if (ri.isSvm()) d.scores.merge(cat, sc, Math::max); else d.scores.merge(cat, sc, Double::sum);
        }
        r.docs.addAll(byKey.values());
        r.compute();
        r.millis = System.currentTimeMillis() - t0;
        return r;
    }

    // ================================================================== NLS und Modelle

    interface SqlWork { void run() throws SQLException; }

    /** CTX_CLS mit Punkt als Dezimalzeichen (KMEAN scheitert sonst unter deutschem NLS). */
    void withDotDecimal(SqlWork w) throws SQLException {
        String nls = Jdbc.single(c, "SELECT value FROM nls_session_parameters WHERE parameter = 'NLS_NUMERIC_CHARACTERS'", rs -> rs.getString(1));
        boolean change = nls != null && !".,".equals(nls);
        if (change) Jdbc.execute(c, "ALTER SESSION SET NLS_NUMERIC_CHARACTERS = '.,'");
        try {
            w.run();
        } finally {
            if (change) Jdbc.execute(c, "ALTER SESSION SET NLS_NUMERIC_CHARACTERS = " + Jdbc.lit(nls));
        }
    }

    public Set<String> models() throws SQLException {
        return new HashSet<>(Jdbc.query(c, "SELECT model_name FROM user_mining_models", rs -> rs.getString(1)));
    }

    private void dropNewModels(Set<String> before, String prefix) {
        try {
            for (String m : models()) {
                if (before.contains(m) || !m.startsWith(prefix)) continue;
                Jdbc.plsql(c, "BEGIN dbms_data_mining.drop_model(" + Jdbc.lit(m) + "); END;");
                SqlLog.info("Liegengebliebenes Mining-Modell " + m + " entfernt.");
            }
        } catch (SQLException e) {
            SqlLog.warn("Mining-Modelle ließen sich nicht aufräumen: " + e.getMessage());
        }
    }

    // ================================================================== Training

    public static String trainScript(TrainSpec s) {
        StringBuilder sb = new StringBuilder();
        String t = s.buildTable(), ix = s.buildIndex();
        sb.append("-- Klassifikator trainieren: ").append(s.svm ? "SVM_CLASSIFIER" : "RULE_CLASSIFIER")
                .append(s.replace != null ? " (ersetzt " + s.replace.index + ")" : "").append('\n');
        sb.append("-- CTX_CLS läuft mit NLS_NUMERIC_CHARACTERS = '.,' (deutsches Dezimalkomma stört KMEAN/ODM)\n\n");
        if (s.newPrefAttributes != null && s.pref != null) {
            sb.append("BEGIN\n  ctx_ddl.create_preference(").append(Jdbc.lit(s.pref)).append(", ").append(Jdbc.lit(s.svm ? "SVM_CLASSIFIER" : "RULE_CLASSIFIER")).append(");\n");
            for (Map.Entry<String, String> a : s.newPrefAttributes.entrySet()) {
                sb.append("  ctx_ddl.set_attribute(").append(Jdbc.lit(s.pref)).append(", ").append(Jdbc.lit(a.getKey())).append(", ").append(Jdbc.lit(a.getValue())).append(");\n");
            }
            sb.append("END;\n/\n\n");
        }
        sb.append(s.svm ? "CREATE TABLE " + t + " (cat_id NUMBER, type NUMBER, rule BLOB);\n"
                : "CREATE TABLE " + t + " (cat_id NUMBER, query VARCHAR2(4000), conf NUMBER);\n");
        if (s.holdout > 0) {
            sb.append("\n-- Holdout: ").append(s.holdout).append(" % der Dokumente bleiben für die Auswertung zurück\n");
            sb.append("CREATE VIEW ").append(TEMP_VIEW).append(" AS\n  SELECT ").append(s.catDoc).append(", ").append(s.catCat).append(" FROM ")
                    .append(s.catTable).append("\n   WHERE MOD(ORA_HASH(").append(s.catDoc).append("), 100) >= ").append(s.holdout).append(";\n");
        }
        sb.append("\nBEGIN\n  ctx_cls.train(").append(Jdbc.lit(s.source.index)).append(", ").append(Jdbc.lit(s.source.key)).append(", ")
                .append(Jdbc.lit(s.trainTable())).append(", ").append(Jdbc.lit(s.catDoc)).append(", ").append(Jdbc.lit(s.catCat)).append(",\n                ")
                .append(Jdbc.lit(t));
        if (s.svm) sb.append(", ").append(Jdbc.lit(s.pref));
        else {
            sb.append(", 'CAT_ID', 'QUERY', 'CONF'");
            if (s.pref != null) sb.append(", ").append(Jdbc.lit(s.pref));
        }
        sb.append(");\nEND;\n/\n");
        if (s.holdout > 0) sb.append("DROP VIEW ").append(TEMP_VIEW).append(";\n");
        if (s.createIndex) {
            sb.append("\nCREATE INDEX ").append(ix).append(" ON ").append(t).append(s.svm ? " (rule)" : " (query)")
                    .append("\n  INDEXTYPE IS ctxsys.ctxrule");
            if (s.pref != null) sb.append("\n  PARAMETERS ('CLASSIFIER ").append(s.pref).append("')");
            sb.append(";\n");
        }
        if (s.replace != null) {
            sb.append("\n-- Original ersetzen\nDROP INDEX ").append(s.replace.index).append(";\nDROP TABLE ").append(s.replace.table).append(" PURGE;\n");
            if (s.replace.isSvm()) sb.append("-- das Mining-Modell des alten SVM-Klassifikators löscht Oracle mit dem Index\n");
            sb.append("ALTER TABLE ").append(t).append(" RENAME TO ").append(s.resultTable).append(";\n");
            if (s.createIndex) sb.append("ALTER INDEX ").append(ix).append(" RENAME TO ").append(s.indexName).append(";\n");
        }
        return sb.toString();
    }

    /**
     * Training wie im Skript. Neue Objekte werden bei einem Fehler wieder entfernt; ein Original wird erst nach
     * erfolgreichem Aufbau unter temporärem Namen gelöscht und ersetzt.
     */
    public TrainResult train(TrainSpec s, Consumer<String> step) throws SQLException {
        need(s.source.index);
        need(s.source.key);
        need(s.catTable);
        need(s.catDoc);
        need(s.catCat);
        need(s.resultTable);
        if (s.createIndex) need(s.indexName);
        if (s.svm && s.pref == null) throw new SQLException("Für das SVM-Training ist eine Classifier-Preference (SVM_CLASSIFIER) nötig.");
        String t = s.buildTable(), ix = s.buildIndex();
        if (s.replace == null) {
            if (tableExists(t)) throw new SQLException("Die Tabelle " + t + " gibt es schon.");
            if (s.createIndex && indexExists(ix)) throw new SQLException("Den Index " + ix + " gibt es schon.");
        } else {
            if (tableExists(TEMP_TABLE)) Jdbc.execute(c, "DROP TABLE " + TEMP_TABLE + " PURGE");
        }
        if (tableExists(TEMP_VIEW)) Jdbc.execute(c, "DROP VIEW " + TEMP_VIEW);
        long t0 = System.currentTimeMillis();
        Set<String> before = models();
        TrainResult res = new TrainResult();
        boolean created = false, prefCreated = false;
        try {
            if (s.newPrefAttributes != null) {
                need(s.pref);
                step.accept("Preference " + s.pref);
                StringBuilder b = new StringBuilder("BEGIN ctx_ddl.create_preference(").append(Jdbc.lit(s.pref)).append(", ")
                        .append(Jdbc.lit(s.svm ? "SVM_CLASSIFIER" : "RULE_CLASSIFIER")).append(");");
                for (Map.Entry<String, String> a : s.newPrefAttributes.entrySet()) {
                    b.append(" ctx_ddl.set_attribute(").append(Jdbc.lit(s.pref)).append(", ").append(Jdbc.lit(a.getKey())).append(", ")
                            .append(Jdbc.lit(a.getValue())).append(");");
                }
                Jdbc.plsql(c, b.append(" END;").toString());
                prefCreated = true;
            }
            step.accept("Ergebnistabelle " + t);
            Jdbc.execute(c, s.svm ? "CREATE TABLE " + t + " (cat_id NUMBER, type NUMBER, rule BLOB)"
                    : "CREATE TABLE " + t + " (cat_id NUMBER, query VARCHAR2(4000), conf NUMBER)");
            created = true;
            if (s.holdout > 0) {
                Jdbc.execute(c, "CREATE VIEW " + TEMP_VIEW + " AS SELECT " + s.catDoc + ", " + s.catCat + " FROM " + s.catTable
                        + " WHERE MOD(ORA_HASH(" + s.catDoc + "), 100) >= " + s.holdout);
            }
            step.accept("CTX_CLS.TRAIN");
            withDotDecimal(() -> {
                StringBuilder b = new StringBuilder("BEGIN ctx_cls.train(");
                b.append(Jdbc.lit(s.source.index)).append(", ").append(Jdbc.lit(s.source.key)).append(", ").append(Jdbc.lit(s.trainTable())).append(", ")
                        .append(Jdbc.lit(s.catDoc)).append(", ").append(Jdbc.lit(s.catCat)).append(", ").append(Jdbc.lit(t));
                if (s.svm) b.append(", ").append(Jdbc.lit(s.pref));
                else {
                    b.append(", 'CAT_ID', 'QUERY', 'CONF'");
                    if (s.pref != null) b.append(", ").append(Jdbc.lit(s.pref));
                }
                b.append("); END;");
                Jdbc.plsql(c, b.toString());
            });
            if (s.holdout > 0) Jdbc.execute(c, "DROP VIEW " + TEMP_VIEW);
            res.rows = Jdbc.count(c, "SELECT COUNT(*) FROM " + t);
            if (res.rows == 0) throw new SQLException("Das Training lieferte keine Regeln – zu wenige Dokumente je Kategorie?");
            if (s.createIndex) {
                step.accept("CTXRULE-Index " + ix);
                Jdbc.execute(c, "CREATE INDEX " + ix + " ON " + t + (s.svm ? " (rule)" : " (query)") + " INDEXTYPE IS ctxsys.ctxrule"
                        + (s.pref != null ? " PARAMETERS ('CLASSIFIER " + s.pref + "')" : ""));
            }
            for (String m : models()) if (!before.contains(m) && m.startsWith("DRM$")) res.model = m;
        } catch (SQLException e) {
            try {
                if (tableExists(TEMP_VIEW)) Jdbc.execute(c, "DROP VIEW " + TEMP_VIEW);
                if (s.createIndex && indexExists(ix)) Jdbc.execute(c, "DROP INDEX " + ix);
                if (created) Jdbc.execute(c, "DROP TABLE " + t + " PURGE");
                if (prefCreated) Jdbc.plsql(c, "BEGIN ctx_ddl.drop_preference(" + Jdbc.lit(s.pref) + "); END;");
            } catch (SQLException ignore) {
                SqlLog.warn("Aufräumen nach dem Fehler unvollständig: " + ignore.getMessage());
            }
            dropNewModels(before, "DRM$");
            throw e;
        }
        if (s.replace != null) {
            step.accept("Original ersetzen");
            Jdbc.execute(c, "DROP INDEX " + need(s.replace.index));
            Jdbc.execute(c, "DROP TABLE " + need(s.replace.table) + " PURGE");
            // Das SVM-Modell gehört zum CTXRULE-Index: Oracle löscht es mit DROP INDEX. Nur ein verwaistes Modell
            // (Training ohne Index) bleibt übrig und wird hier entfernt.
            dropModelIfExists(s.replaceModel);
            Jdbc.execute(c, "ALTER TABLE " + t + " RENAME TO " + s.resultTable);
            if (s.createIndex) Jdbc.execute(c, "ALTER INDEX " + ix + " RENAME TO " + s.indexName);
        }
        res.table = s.resultTable;
        res.index = s.createIndex ? s.indexName : null;
        res.millis = System.currentTimeMillis() - t0;
        return res;
    }

    /**
     * Klassifikator löschen: CTXRULE-Index und auf Wunsch die Regeltabelle. Das Mining-Modell eines SVM-Klassifikators
     * löscht Oracle selbst mit dem Index (geprüft); ein bekanntes, noch vorhandenes Modell wird sicherheitshalber entfernt.
     */
    public void dropClassifier(RuleIndex ri, boolean dropTable, String svmModel) throws SQLException {
        Jdbc.execute(c, "DROP INDEX " + need(ri.index));
        if (dropTable) Jdbc.execute(c, "DROP TABLE " + need(ri.table) + " PURGE");
        if (dropTable) dropModelIfExists(svmModel);
    }

    public boolean modelExists(String name) throws SQLException {
        return name != null && Jdbc.count(c, "SELECT COUNT(*) FROM user_mining_models WHERE model_name = ?", name) > 0;
    }

    private void dropModelIfExists(String name) {
        try {
            if (modelExists(name)) Jdbc.plsql(c, "BEGIN dbms_data_mining.drop_model(" + Jdbc.lit(name) + "); END;");
        } catch (SQLException e) {
            SqlLog.warn("Mining-Modell " + name + " ließ sich nicht löschen: " + e.getMessage());
        }
    }

    /** Tabellen löschen (gespeicherte Cluster-Ergebnisse). */
    public void dropTables(String... tables) throws SQLException {
        for (String t : tables) Jdbc.execute(c, "DROP TABLE " + need(t) + " PURGE");
    }

    // ================================================================== Clustering

    public static String clusterScript(ClusterSpec s) {
        StringBuilder sb = new StringBuilder();
        sb.append("-- Clustering im Speicher (nichts wird angelegt außer der temporären Preference)\n");
        sb.append("ALTER SESSION SET NLS_NUMERIC_CHARACTERS = '.,';\n\n");
        sb.append("DECLARE\n  d ctx_cls.docid_tab;\n  dt ctx_cls.doc_tab;\n  ct ctx_cls.cluster_tab;\nBEGIN\n");
        sb.append("  ctx_ddl.create_preference(").append(Jdbc.lit(TEMP_PREF)).append(", ").append(s.textk ? "'TEXTK_CLUSTERING'" : "'KMEAN_CLUSTERING'").append(");\n");
        for (Map.Entry<String, String> a : s.attributes.entrySet()) {
            sb.append("  ctx_ddl.set_attribute(").append(Jdbc.lit(TEMP_PREF)).append(", ").append(Jdbc.lit(a.getKey())).append(", ")
                    .append(Jdbc.lit(a.getValue())).append(");\n");
        }
        sb.append("  SELECT ").append(s.source.key).append(" BULK COLLECT INTO d FROM ").append(s.source.table);
        if (s.query != null && !s.query.trim().isEmpty()) sb.append("\n   WHERE CONTAINS(").append(s.source.text).append(", ").append(Jdbc.lit(s.query.trim())).append(") > 0");
        sb.append(";\n  ctx_cls.clustering(").append(Jdbc.lit(s.source.index)).append(", ").append(Jdbc.lit(s.source.key))
                .append(", d, dt, ct, ").append(Jdbc.lit(TEMP_PREF)).append(");\n");
        sb.append("  ctx_ddl.drop_preference(").append(Jdbc.lit(TEMP_PREF)).append(");\nEND;\n/\n");
        return sb.toString();
    }

    public ClusterSet cluster(ClusterSpec s) throws SQLException {
        need(s.source.index);
        need(s.source.table);
        need(s.source.key);
        if (!s.source.numericKey()) throw new SQLException("Clustering braucht eine numerische Schlüsselspalte – " + s.source.table + "."
                + s.source.key + " ist " + s.source.keyType + ".");
        boolean filtered = s.query != null && !s.query.trim().isEmpty();
        StringBuilder b = new StringBuilder();
        // Ausgabe zeilenweise per DBMS_LOB.WRITEAPPEND: „o := o || …“ scheitert jenseits von 32 KB mit ORA-06502
        b.append("DECLARE d ctx_cls.docid_tab; dt ctx_cls.doc_tab; ct ctx_cls.cluster_tab; o CLOB; l VARCHAR2(32767); i PLS_INTEGER;"
                + " q VARCHAR2(4000) := ?;\n");
        b.append("BEGIN\n  dbms_lob.createtemporary(o, TRUE);\n");
        b.append("  BEGIN ctx_ddl.drop_preference(").append(Jdbc.lit(TEMP_PREF)).append("); EXCEPTION WHEN OTHERS THEN NULL; END;\n");
        b.append("  ctx_ddl.create_preference(").append(Jdbc.lit(TEMP_PREF)).append(", ").append(s.textk ? "'TEXTK_CLUSTERING'" : "'KMEAN_CLUSTERING'").append(");\n");
        for (Map.Entry<String, String> a : s.attributes.entrySet()) {
            b.append("  ctx_ddl.set_attribute(").append(Jdbc.lit(TEMP_PREF)).append(", ").append(Jdbc.lit(a.getKey())).append(", ").append(Jdbc.lit(a.getValue())).append(");\n");
        }
        b.append("  SELECT ").append(s.source.key).append(" BULK COLLECT INTO d FROM ").append(s.source.table);
        if (filtered) b.append(" WHERE CONTAINS(").append(need(s.source.text)).append(", q) > 0");
        b.append(";\n  IF d.COUNT < 2 THEN raise_application_error(-20001, 'Zu wenige Dokumente: ' || d.COUNT); END IF;\n");
        b.append("  ctx_cls.clustering(").append(Jdbc.lit(s.source.index)).append(", ").append(Jdbc.lit(s.source.key)).append(", d, dt, ct, ")
                .append(Jdbc.lit(TEMP_PREF)).append(");\n");
        b.append("  i := ct.FIRST; WHILE i IS NOT NULL LOOP l := 'C' || CHR(9) || ct(i).clusterid || CHR(9) || ct(i).parent || CHR(9) || ct(i).sze || CHR(9)"
                + " || ct(i).quality_score || CHR(9) || REPLACE(ct(i).label, CHR(9), ' ') || CHR(9) || REPLACE(ct(i).descript, CHR(9), ' ') || CHR(10);"
                + " dbms_lob.writeappend(o, LENGTH(l), l); i := ct.NEXT(i); END LOOP;\n");
        b.append("  i := dt.FIRST; WHILE i IS NOT NULL LOOP l := 'D' || CHR(9) || dt(i).docid || CHR(9) || dt(i).clusterid || CHR(9) || dt(i).score || CHR(10);"
                + " dbms_lob.writeappend(o, LENGTH(l), l); i := dt.NEXT(i); END LOOP;\n");
        b.append("  ctx_ddl.drop_preference(").append(Jdbc.lit(TEMP_PREF)).append(");\n  ? := o;\n");
        b.append("EXCEPTION WHEN OTHERS THEN\n  BEGIN ctx_ddl.drop_preference(").append(Jdbc.lit(TEMP_PREF)).append("); EXCEPTION WHEN OTHERS THEN NULL; END;\n  RAISE;\nEND;");
        Set<String> before = models();
        String[] out = new String[1];
        SqlLog.sql(clusterScript(s));
        try {
            withDotDecimal(() -> {
                try (CallableStatement cs = c.prepareCall(b.toString())) {
                    cs.setString(1, filtered ? s.query.trim() : null);
                    cs.registerOutParameter(2, Types.CLOB);
                    cs.execute();
                    out[0] = Jdbc.clobToString(cs.getClob(2));
                }
            });
        } catch (SQLException e) {
            dropNewModels(before, "DRCL");
            throw e;
        }
        ClusterSet cs = parseClusters(out[0]);
        cs.origin = "Speicher";
        cs.sourceIndex = s.source.index;
        return cs;
    }

    static ClusterSet parseClusters(String text) {
        ClusterSet cs = new ClusterSet();
        if (text == null) return cs;
        for (String line : text.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length >= 7 && "C".equals(f[0])) {
                long id = num(f[1]).longValue();
                cs.clusters.put(id, new ClusterSet.Cluster(id, num(f[2]).longValue(), num(f[3]).longValue(), num(f[4]).doubleValue(), f[5], f[6]));
            } else if (f.length >= 4 && "D".equals(f[0])) {
                cs.docs.add(new ClusterSet.Doc(num(f[1]).longValue(), num(f[2]).longValue(), num(f[3]).doubleValue()));
            }
        }
        cs.link();
        return cs;
    }

    private static BigDecimal num(String s) {
        if (s == null || s.trim().isEmpty()) return BigDecimal.ZERO;
        String t = s.trim().replace(',', '.');
        if (t.startsWith(".")) t = "0" + t;
        if (t.startsWith("-.")) t = "-0" + t.substring(1);
        return new BigDecimal(t);
    }

    public ClusterSet loadClusters(String docTable, String groupTable) throws SQLException {
        ClusterSet cs = new ClusterSet();
        for (Object[] r : Jdbc.query(c, "SELECT clusterid, parent, sze, quality_score, label, descript FROM " + need(groupTable) + " ORDER BY clusterid",
                rs -> new Object[]{rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getDouble(4), rs.getString(5), rs.getString(6)})) {
            long id = (Long) r[0];
            cs.clusters.put(id, new ClusterSet.Cluster(id, (Long) r[1], (Long) r[2], (Double) r[3], (String) r[4], (String) r[5]));
        }
        for (Object[] r : Jdbc.query(c, "SELECT docid, clusterid, score FROM " + need(docTable),
                rs -> new Object[]{rs.getLong(1), rs.getLong(2), rs.getDouble(3)})) {
            cs.docs.add(new ClusterSet.Doc((Long) r[0], (Long) r[1], (Double) r[2]));
        }
        cs.link();
        cs.origin = docTable + " / " + groupTable;
        return cs;
    }

    public static String saveScript(String docTable, String groupTable) {
        return "CREATE TABLE " + docTable + " (docid NUMBER, clusterid NUMBER, score NUMBER);\n"
                + "CREATE TABLE " + groupTable + " (clusterid NUMBER, descript VARCHAR2(4000), label VARCHAR2(200), sze NUMBER,\n"
                + "  quality_score NUMBER, parent NUMBER);\n-- danach die Zeilen des Ergebnisses per INSERT\n";
    }

    /** Ergebnis im Speicher als zwei Tabellen mit der Struktur von CTX_CLS.CLUSTERING ablegen. */
    public void saveClusters(ClusterSet cs, String docTable, String groupTable) throws SQLException {
        need(docTable);
        need(groupTable);
        if (tableExists(docTable)) throw new SQLException("Die Tabelle " + docTable + " gibt es schon.");
        if (tableExists(groupTable)) throw new SQLException("Die Tabelle " + groupTable + " gibt es schon.");
        Jdbc.execute(c, "CREATE TABLE " + docTable + " (docid NUMBER, clusterid NUMBER, score NUMBER)");
        try {
            Jdbc.execute(c, "CREATE TABLE " + groupTable + " (clusterid NUMBER, descript VARCHAR2(4000), label VARCHAR2(200), sze NUMBER, quality_score NUMBER, parent NUMBER)");
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                SqlLog.sql("INSERT INTO " + docTable + " … (" + cs.docs.size() + " Zeilen)");
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO " + docTable + " VALUES (?, ?, ?)")) {
                    for (ClusterSet.Doc d : cs.docs) {
                        ps.setLong(1, d.docid);
                        ps.setLong(2, d.clusterId);
                        ps.setDouble(3, d.score);
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                SqlLog.sql("INSERT INTO " + groupTable + " … (" + cs.clusters.size() + " Zeilen)");
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO " + groupTable + " VALUES (?, ?, ?, ?, ?, ?)")) {
                    for (ClusterSet.Cluster k : cs.clusters.values()) {
                        ps.setLong(1, k.id);
                        ps.setString(2, k.descript.length() > 4000 ? k.descript.substring(0, 4000) : k.descript);
                        ps.setString(3, k.label.length() > 200 ? k.label.substring(0, 200) : k.label);
                        ps.setLong(4, k.size);
                        ps.setDouble(5, k.quality);
                        ps.setLong(6, k.parent);
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        } catch (SQLException e) {
            try { Jdbc.execute(c, "DROP TABLE " + docTable + " PURGE"); } catch (SQLException ignore) { }
            try { if (tableExists(groupTable)) Jdbc.execute(c, "DROP TABLE " + groupTable + " PURGE"); } catch (SQLException ignore) { }
            throw e;
        }
    }

    /** Vorschau-Texte für Dokumente: Schlüssel → Text (gekürzt). */
    public Map<Long, String> previews(Source s, Collection<Long> keys) throws SQLException {
        Map<Long, String> m = new HashMap<>();
        if (s == null || !s.numericKey() || !s.directText() || keys.isEmpty()) return m;
        List<Long> all = new ArrayList<>(keys);
        for (int from = 0; from < all.size(); from += 900) {
            StringBuilder in = new StringBuilder();
            for (Long k : all.subList(from, Math.min(all.size(), from + 900))) { if (in.length() > 0) in.append(','); in.append(k); }
            for (Object[] r : Jdbc.query(c, "SELECT d." + need(s.key) + ", " + s.previewExpr("d", 160) + " FROM " + need(s.table) + " d WHERE d."
                    + s.key + " IN (" + in + ")", rs -> new Object[]{rs.getLong(1), rs.getString(2)})) {
                m.put((Long) r[0], (String) r[1]);
            }
        }
        return m;
    }
}
