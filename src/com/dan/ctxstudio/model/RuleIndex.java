package com.dan.ctxstudio.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Ein Klassifikator = CTXRULE-Index auf einer Regeltabelle. Regel-Klassifikatoren (RULE_CLASSIFIER, auch
 * handgeschriebene Regeln) haben eine lesbare Abfrage je Zeile, SVM-Klassifikatoren ein binäres Modell (BLOB).
 */
public class RuleIndex {

    /** Spalte der Regeltabelle. */
    public static final class Column {
        public final String name;
        public final String type;
        public final int length;

        public Column(String name, String type, int length) {
            this.name = name;
            this.type = type;
            this.length = length;
        }

        public boolean isNumber() { return "NUMBER".equals(type) || "FLOAT".equals(type) || "INTEGER".equals(type); }

        public boolean isText() { return type.contains("CHAR"); }

        public boolean editable() { return isNumber() || isText(); }
    }

    public String index;
    public String table;
    public String ruleColumn;
    public String ruleType;
    public String classifier;
    public String status;
    public long docCount;
    public long pending;
    public long errors;
    public final List<Column> columns = new ArrayList<>();
    /** Spalte mit der Kategorie (Zahl), erkannt am Namen, sonst die erste Zahlenspalte. */
    public String catColumn;
    /** Spalte mit der Konfidenz (nur Regel-Klassifikatoren), oder null. */
    public String confColumn;

    public boolean isSvm() {
        return "SVM_CLASSIFIER".equals(classifier) || "BLOB".equals(ruleType);
    }

    public Column column(String name) {
        for (Column c : columns) if (c.name.equals(name)) return c;
        return null;
    }

    public String kind() {
        return isSvm() ? "SVM" : "Regeln";
    }

    @Override
    public String toString() {
        return index;
    }
}
