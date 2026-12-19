package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.SentimentClassifier;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;

/**
 * Sentiment Stufe F2b2: Labels pflegen, Klassifizierer mit CTX_CLS.SA_TRAIN_MODEL trainieren, gegen Labels auswerten.
 * <p>
 * An der DB geprüft (21.3, Prüfung 3): Labels sind NUMBER 1 = positiv, 2 = negativ, 0 = neutral; andere Zahlen →
 * DRG-50505, Text → DRG-50504; nur eine Klasse oder 1/0 ergibt ohne Fehler ein unbrauchbares Modell. Views sind als
 * cattab erlaubt. Ein vorhandener Name → ORA-00955 (der alte bleibt heil). Neutrale Dokumente verschieben die Werte
 * leicht – deshalb trainiert das Studio standardmäßig nur 1 und 2.
 */
public class CtxSentimentTrainDao {

    /** View, über die trainiert wird (Label-Filter, Holdout). */
    public static final String TRAIN_VIEW = "CTXS_TEST_SA_TRAIN_V";
    /** Testname beim Ersetzen: erst hierunter trainieren, dann das Original ersetzen. */
    public static final String TEST_NAME = "CTXS_TEST_SA_NEU";

    /** Woher die Labels kommen: Tabelle mit Dokument- und Labelspalte. */
    public static final class LabelSource {
        public String table, docCol, labelCol;

        public LabelSource() { }

        public LabelSource(String table, String docCol, String labelCol) {
            this.table = table;
            this.docCol = docCol;
            this.labelCol = labelCol;
        }

        public boolean complete() {
            return table != null && docCol != null && labelCol != null && !docCol.equals(labelCol);
        }

        @Override public String toString() { return table + "(" + docCol + ", " + labelCol + ")"; }
    }

    /** Verteilung der Labels und Typen der Spalten. */
    public static final class LabelStats {
        public long pos, neg, neu, other, nulls, orphans, total, dupes;
        public String docType, labelType;
        /** Mit Holdout: positive/negative/neutrale im Trainingsteil. */
        public long trainPos, trainNeg, trainNeu;

        public boolean numericLabels() { return "NUMBER".equals(labelType); }
    }

    /** Ein Dokument mit Label: ROWID, Schlüssel, Vorschau, Label (null = keins). */
    public static final class LabeledDoc {
        public final String rowid, key, preview;
        public final Integer label;

        LabeledDoc(String rowid, String key, String preview, Integer label) {
            this.rowid = rowid;
            this.key = key;
            this.preview = preview;
            this.label = label;
        }
    }

    public enum Show {
        ALL("alle"), UNLABELED("ohne Label"), POS("positiv"), NEG("negativ"), NEU("neutral");

        public final String label;

        Show(String label) { this.label = label; }

        @Override public String toString() { return label; }
    }

    public static final class TrainSpec {
        public CtxClassifyDao.Source source;
        public LabelSource labels;
        public String name;
        /** Trainierter Klassifizierer, der ersetzt wird (oder null). */
        public SentimentClassifier replace;
        /** Prozent für die Auswertung zurückhalten (0 = keiner). */
        public int holdout;
        public boolean neutral;
        /** SENTIMENT_CLASSIFIER-Preference oder null. */
        public String pref;

        public String target() { return replace == null ? name : replace.name; }
    }

    public static final class TrainResult {
        public String name, model;
        public long pos, neg, neu, millis;
        public String note;
    }

    /** Teil der gelabelten Dokumente für die Auswertung. */
    public enum Part {
        TEST("Holdout (nicht trainiert)"), TRAIN("Trainingsteil"), ALL("alle gelabelten");

        public final String label;

        Part(String label) { this.label = label; }

        @Override public String toString() { return label; }
    }

    public static final class EvalSpec {
        public CtxClassifyDao.Source source;
        public LabelSource labels;
        public SentimentClassifier cls;
        public Part part = Part.ALL;
        public int holdout;
        public boolean neutralLabels;
        public boolean baseline;
        public int max = 2000;
    }

    /** Ein ausgewertetes Dokument. */
    public static final class EvalRow {
        public String rowid, key, preview;
        public int label;
        public Double score, baseline;
        public String error, used;
    }

    public static final class EvalResult {
        public final List<EvalRow> rows = new ArrayList<>();
        public long millis;
        public boolean baseline;
        public String baselineNote;
    }

    private final CtxSession s;
    private final Connection c;

    public CtxSentimentTrainDao(CtxSession s) {
        this.s = s;
        this.c = s.getConnection();
    }

    private static String need(String n) throws SQLException {
        if (!CtxClassifyDao.validName(n)) throw new SQLException("Ungültiger Name: " + n);
        return n;
    }

    // ================================================================== Labels

    /** Tabellen des Schemas (ohne interne), Kandidaten für eine Label-Tabelle. */
    public List<String> tables() throws SQLException {
        return new CtxClassifyDao(s).tables();
    }

    public List<String[]> columns(String table) throws SQLException {
        return new CtxClassifyDao(s).columns(table);
    }

    public List<String> sentimentPrefs() throws SQLException {
        return Jdbc.query(c, "SELECT pre_name FROM ctx_user_preferences WHERE pre_class = 'CLASSIFIER' "
                + "AND pre_object = 'SENTIMENT_CLASSIFIER' ORDER BY pre_name", rs -> rs.getString(1));
    }

    /** Wahrscheinliche Label-Tabelle einer Quelle: TABELLE_…(LBL|LABEL|KAT|SENT|STIMM)… mit Zahlenspalte. */
    public LabelSource guessLabels(CtxClassifyDao.Source src) throws SQLException {
        if (src == null || src.table == null) return null;
        LabelSource best = null;
        int bestScore = 0;
        for (String t : tables()) {
            if (!t.startsWith(src.table + "_")) continue;
            int sc = 1;
            if (t.matches(".*(LBL|LABEL).*")) sc += 4;
            if (t.matches(".*(SENT|STIMM).*")) sc += 3;
            if (t.matches(".*(KAT|CAT).*")) sc += 2;
            if (sc <= bestScore) continue;
            LabelSource l = guessColumns(t, src);
            if (l != null) {
                best = l;
                bestScore = sc;
            }
        }
        return best;
    }

    /** Spalten einer Label-Tabelle raten: Dokument = Schlüsselname oder DOC/DOK/ID, Label = Zahlenspalte LABEL/KAT/…. */
    public LabelSource guessColumns(String table, CtxClassifyDao.Source src) throws SQLException {
        String doc = null, lbl = null;
        List<String[]> cols = columns(table);
        for (String[] col : cols) {
            String n = col[0];
            if (doc == null && src != null && src.key != null && n.equals(src.key)) doc = n;
        }
        for (String[] col : cols) {
            String n = col[0];
            if (doc == null && (n.contains("DOC") || n.contains("DOK"))) doc = n;
        }
        for (String[] col : cols) {
            String n = col[0];
            if (n.equals(doc) || !"NUMBER".equals(col[1])) continue;
            if (lbl == null && (n.contains("LABEL") || n.contains("KAT") || n.contains("CAT") || n.contains("SENT") || n.contains("STIMM"))) lbl = n;
        }
        if (doc == null) for (String[] col : cols) if (col[0].equals("ID")) doc = col[0];
        if (lbl == null) for (String[] col : cols) if ("NUMBER".equals(col[1]) && !col[0].equals(doc)) { lbl = col[0]; break; }
        return doc == null || lbl == null ? null : new LabelSource(table, doc, lbl);
    }

    public LabelStats stats(CtxClassifyDao.Source src, LabelSource l, int holdout) throws SQLException {
        need(l.table);
        need(l.docCol);
        need(l.labelCol);
        LabelStats st = new LabelStats();
        for (String[] col : columns(l.table)) {
            if (col[0].equals(l.docCol)) st.docType = col[1];
            if (col[0].equals(l.labelCol)) st.labelType = col[1];
        }
        String lb = st.numericLabels() ? l.labelCol : "NULL";
        String hp = holdout > 0 ? "MOD(ORA_HASH(" + l.docCol + "), 100) >= " + holdout : "1 = 1";
        Jdbc.single(c, "SELECT COUNT(*), COUNT(CASE WHEN " + lb + " = 1 THEN 1 END), COUNT(CASE WHEN " + lb + " = 2 THEN 1 END), "
                + "COUNT(CASE WHEN " + lb + " = 0 THEN 1 END), COUNT(CASE WHEN " + l.labelCol + " IS NULL THEN 1 END), "
                + "COUNT(CASE WHEN " + lb + " = 1 AND " + hp + " THEN 1 END), COUNT(CASE WHEN " + lb + " = 2 AND " + hp + " THEN 1 END), "
                + "COUNT(CASE WHEN " + lb + " = 0 AND " + hp + " THEN 1 END), COUNT(*) - COUNT(DISTINCT " + l.docCol + ") FROM " + l.table, rs -> {
                    st.total = rs.getLong(1);
                    st.pos = rs.getLong(2);
                    st.neg = rs.getLong(3);
                    st.neu = rs.getLong(4);
                    st.nulls = rs.getLong(5);
                    st.trainPos = rs.getLong(6);
                    st.trainNeg = rs.getLong(7);
                    st.trainNeu = rs.getLong(8);
                    st.dupes = rs.getLong(9);
                    return null;
                });
        st.other = st.total - st.pos - st.neg - st.neu - st.nulls;
        if (src != null && src.key != null && src.table != null) {
            st.orphans = Jdbc.count(c, "SELECT COUNT(*) FROM " + l.table + " l WHERE NOT EXISTS (SELECT 1 FROM " + need(src.table)
                    + " d WHERE d." + need(src.key) + " = l." + l.docCol + ")");
        }
        return st;
    }

    /** Dokumente der Quelle mit ihrem Label (Unterabfrage – Dubletten in der Label-Tabelle verdoppeln keine Zeilen). */
    public List<LabeledDoc> docs(CtxClassifyDao.Source src, LabelSource l, Show show, String filter, int max) throws SQLException {
        need(src.table);
        need(src.key);
        String lbl = l != null && l.complete()
                ? "(SELECT MAX(l." + need(l.labelCol) + ") FROM " + need(l.table) + " l WHERE l." + need(l.docCol) + " = d." + src.key + ")"
                : "NULL";
        StringBuilder w = new StringBuilder();
        switch (show) {
            case UNLABELED: w.append(lbl).append(" IS NULL"); break;
            case POS: w.append(lbl).append(" = 1"); break;
            case NEG: w.append(lbl).append(" = 2"); break;
            case NEU: w.append(lbl).append(" = 0"); break;
            default: break;
        }
        if (filter != null && !filter.trim().isEmpty()) w.append(w.length() > 0 ? " AND " : "").append("(").append(filter.trim()).append(")");
        String sql = "SELECT ROWIDTOCHAR(d.ROWID), TO_CHAR(d." + src.key + "), " + src.previewExpr("d", 160) + ", " + lbl + " FROM " + src.table + " d"
                + (w.length() > 0 ? " WHERE " + w : "") + " ORDER BY d." + src.key + " FETCH FIRST " + Math.max(1, max) + " ROWS ONLY";
        return Jdbc.query(c, sql, rs -> {
            BigDecimal b = rs.getBigDecimal(4);
            return new LabeledDoc(rs.getString(1), rs.getString(2), rs.getString(3), b == null ? null : b.intValue());
        });
    }

    /** Neue Label-Tabelle: Dokumentspalte vom Typ des Schlüssels, Label NUMBER(1) mit Prüfung auf 0/1/2. */
    public void createLabelTable(String name, CtxClassifyDao.Source src) throws SQLException {
        need(name);
        String type = keyColumnType(src);
        Jdbc.execute(c, "CREATE TABLE " + name + " (doc_id " + type + " NOT NULL PRIMARY KEY, "
                + "label NUMBER(1) NOT NULL CHECK (label IN (0, 1, 2)), geaendert DATE DEFAULT SYSDATE)");
        SqlLog.ok("Label-Tabelle " + name + " angelegt");
    }

    public static String createLabelTableScript(String name, String keyType) {
        return "CREATE TABLE " + name + " (\n  doc_id    " + keyType + " NOT NULL PRIMARY KEY,\n"
                + "  label     NUMBER(1) NOT NULL CHECK (label IN (0, 1, 2)),  -- 1 positiv, 2 negativ, 0 neutral\n"
                + "  geaendert DATE DEFAULT SYSDATE\n);";
    }

    /** Typ der Schlüsselspalte als DDL (NUMBER, VARCHAR2(n) …). */
    public String keyColumnType(CtxClassifyDao.Source src) throws SQLException {
        need(src.table);
        need(src.key);
        String t = Jdbc.single(c, "SELECT data_type || CASE WHEN data_type IN ('VARCHAR2', 'NVARCHAR2', 'CHAR', 'NCHAR', 'RAW') "
                + "THEN '(' || char_length || CASE WHEN char_used = 'C' THEN ' CHAR' END || ')' "
                + "WHEN data_type = 'NUMBER' AND data_precision IS NOT NULL THEN '(' || data_precision || ',' || NVL(data_scale, 0) || ')' END "
                + "FROM user_tab_columns WHERE table_name = ? AND column_name = ?", rs -> rs.getString(1), src.table, src.key);
        if (t == null) throw new SQLException("Schlüsselspalte " + src.key + " nicht gefunden");
        return t;
    }

    /**
     * Änderungen speichern: Schlüssel → Label (null = Label entfernen). In einer Transaktion; MERGE bzw. DELETE je
     * Dokument. Liefert die Zahl der geänderten Zeilen.
     */
    public int save(LabelSource l, Map<String, Integer> changes, boolean numericKey) throws SQLException {
        need(l.table);
        need(l.docCol);
        need(l.labelCol);
        String merge = "MERGE INTO " + l.table + " t USING (SELECT ? k, ? v FROM dual) s ON (t." + l.docCol + " = s.k) "
                + "WHEN MATCHED THEN UPDATE SET t." + l.labelCol + " = s.v "
                + "WHEN NOT MATCHED THEN INSERT (" + l.docCol + ", " + l.labelCol + ") VALUES (s.k, s.v)";
        String del = "DELETE FROM " + l.table + " WHERE " + l.docCol + " = ?";
        boolean auto = c.getAutoCommit();
        int n = 0;
        c.setAutoCommit(false);
        try (PreparedStatement pm = c.prepareStatement(merge); PreparedStatement pd = c.prepareStatement(del)) {
            for (Map.Entry<String, Integer> e : changes.entrySet()) {
                Object k = numericKey ? new BigDecimal(e.getKey()) : e.getKey();
                String kl = numericKey ? e.getKey() : Jdbc.lit(e.getKey());
                if (e.getValue() == null) {
                    SqlLog.sql("DELETE FROM " + l.table + " WHERE " + l.docCol + " = " + kl);
                    pd.setObject(1, k);
                    n += pd.executeUpdate();
                } else {
                    SqlLog.sql(merge.replaceFirst("\\?", java.util.regex.Matcher.quoteReplacement(kl))
                            .replaceFirst("\\?", String.valueOf(e.getValue())));
                    pm.setObject(1, k);
                    pm.setInt(2, e.getValue());
                    n += pm.executeUpdate();
                }
            }
            c.commit();
        } catch (SQLException e) {
            c.rollback();
            throw e;
        } finally {
            c.setAutoCommit(auto);
        }
        SqlLog.ok(n + " Labels in " + l.table + " gespeichert");
        return n;
    }

    /** Verschiedene Werte einer Spalte der Basistabelle (für „aus Spalte übernehmen“): {Wert, Anzahl}. */
    public List<String[]> distinctValues(CtxClassifyDao.Source src, String column, int max) throws SQLException {
        need(src.table);
        need(column);
        return Jdbc.query(c, "SELECT TO_CHAR(" + column + "), COUNT(*) FROM " + src.table + " WHERE " + column + " IS NOT NULL GROUP BY "
                + column + " ORDER BY 2 DESC FETCH FIRST " + max + " ROWS ONLY", rs -> new String[]{rs.getString(1), rs.getString(2)});
    }

    /** Schlüssel → Wert einer Spalte (für die Übernahme in den Entwurf). */
    public Map<String, String> columnValues(CtxClassifyDao.Source src, String column) throws SQLException {
        need(src.table);
        need(src.key);
        need(column);
        Map<String, String> m = new LinkedHashMap<>();
        for (String[] r : Jdbc.query(c, "SELECT TO_CHAR(" + src.key + "), TO_CHAR(" + column + ") FROM " + src.table + " WHERE " + column
                + " IS NOT NULL", rs -> new String[]{rs.getString(1), rs.getString(2)})) m.put(r[0], r[1]);
        return m;
    }

    // ================================================================== Training

    /** Liegt unter diesem Namen schon etwas (Tabelle, Index DR$NAME$RS)? */
    public String nameTaken(String name) throws SQLException {
        if (!CtxClassifyDao.validName(name)) return "ungültiger Name";
        String t = Jdbc.single(c, "SELECT object_type FROM user_objects WHERE object_name IN (?, ?) AND ROWNUM = 1",
                rs -> rs.getString(1), name, "DR$" + name + "$RS");
        return t == null ? null : t.toLowerCase(Locale.ROOT) + " " + name + " gibt es schon";
    }

    /** View für das Training: nur gültige Labels (1, 2, ggf. 0), ohne den Holdout-Teil. */
    static String viewSql(TrainSpec sp) {
        LabelSource l = sp.labels;
        return "CREATE OR REPLACE VIEW " + TRAIN_VIEW + " AS SELECT " + l.docCol + ", " + l.labelCol + " FROM " + l.table
                + " WHERE " + l.labelCol + " IN (1, 2" + (sp.neutral ? ", 0" : "") + ")"
                + (sp.holdout > 0 ? " AND MOD(ORA_HASH(" + l.docCol + "), 100) >= " + sp.holdout : "");
    }

    static String trainCall(String name, TrainSpec sp) {
        return "BEGIN ctx_cls.sa_train_model(clsfier_name => " + Jdbc.lit(name) + ", index_name => " + Jdbc.lit(sp.source.index)
                + ", docid => " + Jdbc.lit(sp.source.key) + ", cattab => " + Jdbc.lit(TRAIN_VIEW) + ", catdocid => " + Jdbc.lit(sp.labels.docCol)
                + ", catid => " + Jdbc.lit(sp.labels.labelCol) + (sp.pref != null ? ", pref_name => " + Jdbc.lit(sp.pref) : "") + "); END;";
    }

    /**
     * Trainieren. Neu: unter dem Namen trainieren. Ersetzen (Variante A): erst unter {@value #TEST_NAME} trainieren – gelingt
     * das, das Original löschen und unter dem endgültigen Namen neu trainieren, zuletzt den Testklassifizierer löschen.
     * Scheitert das zweite Training, bleibt der Testklassifizierer als Ersatz stehen.
     */
    public TrainResult train(TrainSpec sp, Consumer<String> step) throws SQLException {
        need(sp.source.index);
        need(sp.source.key);
        need(sp.labels.table);
        need(sp.labels.docCol);
        need(sp.labels.labelCol);
        need(sp.target());
        if (sp.pref != null) need(sp.pref);
        CtxSentimentDao sd = new CtxSentimentDao(s);
        TrainResult res = new TrainResult();
        res.name = sp.target();
        long t0 = System.currentTimeMillis();
        if (sp.replace == null && nameTaken(sp.name) != null) throw new SQLException("Name belegt: " + nameTaken(sp.name));
        step.accept("Trainings-View " + TRAIN_VIEW);
        Jdbc.execute(c, viewSql(sp));
        try {
            Jdbc.single(c, "SELECT COUNT(CASE WHEN " + sp.labels.labelCol + " = 1 THEN 1 END), COUNT(CASE WHEN " + sp.labels.labelCol
                    + " = 2 THEN 1 END), COUNT(CASE WHEN " + sp.labels.labelCol + " = 0 THEN 1 END) FROM " + TRAIN_VIEW, rs -> {
                        res.pos = rs.getLong(1);
                        res.neg = rs.getLong(2);
                        res.neu = rs.getLong(3);
                        return null;
                    });
            if (res.pos == 0 || res.neg == 0) {
                throw new SQLException("Im Trainingsteil fehlen " + (res.pos == 0 ? "positive (1)" : "negative (2)") + " Dokumente – SA_TRAIN_MODEL "
                        + "würde ohne Fehler ein unbrauchbares Modell bauen.");
            }
            if (sp.replace == null) {
                trainOne(sp.name, sp, step);
            } else {
                // Variante A: Testlauf unter Testnamen, dann ersetzen
                SentimentClassifier old = null;
                for (SentimentClassifier k : sd.classifiers()) if (k.name.equals(TEST_NAME)) old = k;
                if (old != null) {
                    step.accept("Rest " + TEST_NAME + " entfernen");
                    sd.drop(old);
                }
                trainOne(TEST_NAME, sp, step);
                step.accept("Original " + sp.replace.name + " löschen");
                sd.drop(sp.replace);
                try {
                    trainOne(sp.replace.name, sp, step);
                } catch (SQLException e) {
                    throw new SQLException("Das Original " + sp.replace.name + " ist gelöscht, das Neutraining scheiterte: " + e.getMessage()
                            + " – der gleich trainierte Klassifizierer " + TEST_NAME + " steht als Ersatz bereit.", e);
                }
                for (SentimentClassifier k : sd.classifiers()) {
                    if (k.name.equals(TEST_NAME)) {
                        step.accept("Testklassifizierer entfernen");
                        sd.drop(k);
                    }
                }
            }
        } finally {
            try {
                Jdbc.execute(c, "DROP VIEW " + TRAIN_VIEW);
            } catch (SQLException e) {
                SqlLog.warn("View " + TRAIN_VIEW + " nicht entfernt: " + e.getMessage());
            }
        }
        for (SentimentClassifier k : sd.classifiers()) if (k.name.equals(res.name)) res.model = k.model;
        res.millis = System.currentTimeMillis() - t0;
        SqlLog.ok("Sentiment-Klassifizierer " + res.name + " trainiert (" + res.pos + " positiv, " + res.neg + " negativ"
                + (res.neu > 0 ? ", " + res.neu + " neutral" : "") + ", " + res.millis + " ms)");
        return res;
    }

    /** Ein Training; scheitert es, werden angefangene Objekte des Namens entfernt. */
    private void trainOne(String name, TrainSpec sp, Consumer<String> step) throws SQLException {
        step.accept("CTX_CLS.SA_TRAIN_MODEL → " + name);
        try {
            Jdbc.plsql(c, trainCall(name, sp));
        } catch (SQLException e) {
            if (!e.getMessage().contains("ORA-00955")) {
                try {
                    Jdbc.plsql(c, "BEGIN ctx_cls.sa_drop_model(" + Jdbc.lit(name) + "); END;");
                    SqlLog.info("Angefangenes Training " + name + " entfernt.");
                } catch (SQLException ignore) {
                    // nichts angelegt
                }
            }
            throw e;
        }
    }

    public static String trainScript(TrainSpec sp) {
        StringBuilder b = new StringBuilder("-- Sentiment-Klassifizierer trainieren (CTX_CLS.SA_TRAIN_MODEL)\n")
                .append("-- Labels: 1 = positiv, 2 = negativ").append(sp.neutral ? ", 0 = neutral" : " (neutrale bleiben draußen)").append('\n');
        if (sp.holdout > 0) {
            b.append("-- Holdout: ").append(sp.holdout).append(" % der Dokumente (über ORA_HASH) bleiben für die Auswertung zurück\n");
        }
        b.append(viewSql(sp).replace(" AS SELECT ", " AS\n  SELECT ").replace(" FROM ", "\n    FROM ").replace(" WHERE ", "\n   WHERE ")
                .replace(" AND MOD", "\n     AND MOD")).append(";\n\n");
        if (sp.replace != null) {
            b.append("-- Ersetzen: erst unter Testnamen trainieren – gelingt das, das Original löschen und neu trainieren\n")
             .append(trainCall(TEST_NAME, sp).replace("BEGIN ", "BEGIN\n  ").replace("; END;", ";\nEND;")).append("\n/\n\n")
             .append("BEGIN\n  ctx_cls.sa_drop_model(").append(Jdbc.lit(sp.replace.name)).append(");\nEND;\n/\n\n");
        }
        b.append(trainCall(sp.target(), sp).replace("BEGIN ", "BEGIN\n  ").replace("; END;", ";\nEND;")).append("\n/\n\n");
        if (sp.replace != null) b.append("BEGIN\n  ctx_cls.sa_drop_model(").append(Jdbc.lit(TEST_NAME)).append(");\nEND;\n/\n\n");
        b.append("DROP VIEW ").append(TRAIN_VIEW).append(";\n");
        b.append("-- SA_DROP_MODEL löscht ohne PURGE; das Studio räumt den Papierkorb gezielt mit auf.\n");
        return b.toString();
    }

    // ================================================================== Auswertung

    /** Gelabelte Dokumente bewerten (Klassifizierer und optional Standard als Vergleich). */
    public EvalResult evaluate(EvalSpec sp, Consumer<String> progress) throws SQLException {
        need(sp.source.table);
        need(sp.source.key);
        LabelSource l = sp.labels;
        need(l.table);
        need(l.docCol);
        need(l.labelCol);
        StringBuilder w = new StringBuilder("l." + l.labelCol + " IN (1, 2" + (sp.neutralLabels ? ", 0" : "") + ")");
        if (sp.holdout > 0 && sp.part == Part.TEST) w.append(" AND MOD(ORA_HASH(l.").append(l.docCol).append("), 100) < ").append(sp.holdout);
        if (sp.holdout > 0 && sp.part == Part.TRAIN) w.append(" AND MOD(ORA_HASH(l.").append(l.docCol).append("), 100) >= ").append(sp.holdout);
        String sql = "SELECT ROWIDTOCHAR(d.ROWID), TO_CHAR(d." + sp.source.key + "), " + sp.source.previewExpr("d", 160) + ", l." + l.labelCol
                + " FROM " + sp.source.table + " d JOIN " + l.table + " l ON l." + l.docCol + " = d." + sp.source.key + " WHERE " + w
                + " ORDER BY d." + sp.source.key + " FETCH FIRST " + sp.max + " ROWS ONLY";
        EvalResult res = new EvalResult();
        List<String> rids = new ArrayList<>();
        for (Object[] r : Jdbc.query(c, sql, rs -> new Object[]{rs.getString(1), rs.getString(2), rs.getString(3), rs.getInt(4)})) {
            EvalRow e = new EvalRow();
            e.rowid = (String) r[0];
            e.key = (String) r[1];
            e.preview = (String) r[2];
            e.label = (Integer) r[3];
            res.rows.add(e);
            rids.add(e.rowid);
        }
        if (res.rows.isEmpty()) return res;
        long t0 = System.currentTimeMillis();
        CtxSentimentDao sd = new CtxSentimentDao(s);
        List<CtxSentimentDao.Scored> sc = sd.score(sp.source.index, rids, null, sp.cls, progress);
        for (int i = 0; i < sc.size(); i++) {
            res.rows.get(i).score = sc.get(i).scores[0];
            res.rows.get(i).error = sc.get(i).errors[0];
            res.rows.get(i).used = sc.get(i).used;
        }
        if (sp.baseline && sp.cls != null && !sp.cls.standard()) {
            try {
                List<CtxSentimentDao.Scored> bs = sd.score(sp.source.index, rids, null, SentimentClassifier.STANDARD, progress);
                for (int i = 0; i < bs.size(); i++) res.rows.get(i).baseline = bs.get(i).scores[0];
                res.baseline = true;
            } catch (CtxSentimentDao.LexerProblem e) {
                res.baselineNote = "Kein Vergleich: " + sp.source.index + " hat keinen AUTO_LEXER";
            }
        }
        res.millis = System.currentTimeMillis() - t0;
        return res;
    }

    public static String evalScript(EvalSpec sp) {
        LabelSource l = sp.labels;
        boolean standard = sp.cls == null || sp.cls.standard();
        StringBuilder w = new StringBuilder("l." + l.labelCol + " IN (1, 2" + (sp.neutralLabels ? ", 0" : "") + ")");
        if (sp.holdout > 0 && sp.part == Part.TEST) w.append("\n                AND MOD(ORA_HASH(l.").append(l.docCol).append("), 100) < ").append(sp.holdout);
        if (sp.holdout > 0 && sp.part == Part.TRAIN) w.append("\n                AND MOD(ORA_HASH(l.").append(l.docCol).append("), 100) >= ").append(sp.holdout);
        return "-- Auswertung: Soll-Label gegen den Wert des Klassifizierers (" + (standard ? "Standard" : sp.cls.name) + ")\n"
                + "-- Einordnung: Wert > Band → positiv (1), Wert < −Band → negativ (2), sonst neutral (0)\n"
                + (standard ? "-- Standard: das Studio legt die Sprache je Dokument fest (siehe Reiter Test) – dieses Skript nicht.\n" : "")
                + "BEGIN\n  ctx_doc.set_key_type('ROWID');\n"
                + "  FOR r IN (SELECT ROWIDTOCHAR(d.ROWID) rid, d." + sp.source.key + " schluessel, l." + l.labelCol + " soll\n"
                + "               FROM " + sp.source.table + " d JOIN " + l.table + " l ON l." + l.docCol + " = d." + sp.source.key + "\n"
                + "              WHERE " + w + ") LOOP\n"
                + "    dbms_output.put_line(r.schluessel || ' soll ' || r.soll || ' wert ' || ctx_doc.sentiment_aggregate(\n"
                + "      index_name => " + Jdbc.lit(sp.source.index) + ", textkey => r.rid"
                + (standard ? "" : ", clsfier_name => " + Jdbc.lit(sp.cls.name)) + "));\n"
                + "  END LOOP;\nEND;\n/";
    }
}
