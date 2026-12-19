package com.dan.ctxstudio.model;

import java.util.*;

/**
 * Auswertung eines Klassifikators gegen Dokumente mit bekannter Kategorie. Je Dokument zählt die „beste“
 * Kategorie: beim SVM der höchste MATCH_SCORE, bei Regeln die höchste Summe der Konfidenzen der greifenden
 * Regeln (ohne Konfidenzspalte: die meisten Regeln). Daraus Treffergenauigkeit, Trefferquote (Precision) und
 * Vollständigkeit (Recall) je Kategorie und die Verwechslungsmatrix (Spalte „keine“ = keine Regel griff).
 */
public class EvalReport {

    /** Ein ausgewertetes Dokument. */
    public static final class DocResult {
        public final String key;
        public final Set<Long> actual = new TreeSet<>();
        /** Kategorie → Score (SVM) bzw. Summe der Konfidenzen / Zahl der Regeln. */
        public final Map<Long, Double> scores = new TreeMap<>();
        public String preview;
        public Long best;

        public DocResult(String key) { this.key = key; }

        public boolean correct() { return best != null && actual.contains(best); }
    }

    public final List<DocResult> docs = new ArrayList<>();
    public final List<Long> categories = new ArrayList<>();
    public int correct;
    public int covered;
    public final Map<Long, int[]> perCategory = new TreeMap<>();
    /** actual → (predicted | null für „keine“) → Anzahl. */
    public final Map<Long, Map<Long, Integer>> confusion = new TreeMap<>();
    public long millis;

    /** Aus den Rohdaten rechnen; docs müssen actual und scores gefüllt haben. */
    public void compute() {
        Set<Long> cats = new TreeSet<>();
        correct = 0;
        covered = 0;
        perCategory.clear();
        confusion.clear();
        for (DocResult d : docs) {
            d.best = null;
            double top = Double.NEGATIVE_INFINITY;
            for (Map.Entry<Long, Double> e : d.scores.entrySet()) {
                if (e.getValue() > top) { top = e.getValue(); d.best = e.getKey(); }
            }
            if (!d.scores.isEmpty()) covered++;
            if (d.correct()) correct++;
            cats.addAll(d.actual);
            if (d.best != null) cats.add(d.best);
        }
        categories.clear();
        categories.addAll(cats);
        for (Long c : cats) perCategory.put(c, new int[3]); // tp, fp, fn
        for (DocResult d : docs) {
            for (Long a : d.actual) {
                Map<Long, Integer> row = confusion.computeIfAbsent(a, x -> new LinkedHashMap<>());
                row.merge(d.best, 1, Integer::sum);
                if (!a.equals(d.best)) perCategory.get(a)[2]++;
            }
            if (d.best != null) {
                if (d.actual.contains(d.best)) perCategory.get(d.best)[0]++;
                else perCategory.get(d.best)[1]++;
            }
        }
    }

    public double accuracy() { return docs.isEmpty() ? 0 : (double) correct / docs.size(); }

    public double coverage() { return docs.isEmpty() ? 0 : (double) covered / docs.size(); }

    public static double precision(int[] c) { return c[0] + c[1] == 0 ? Double.NaN : (double) c[0] / (c[0] + c[1]); }

    public static double recall(int[] c) { return c[0] + c[2] == 0 ? Double.NaN : (double) c[0] / (c[0] + c[2]); }

    public static double f1(int[] c) {
        double p = precision(c), r = recall(c);
        return Double.isNaN(p) || Double.isNaN(r) || p + r == 0 ? Double.NaN : 2 * p * r / (p + r);
    }

    public int count(Long actual, Long predicted) {
        Map<Long, Integer> row = confusion.get(actual);
        if (row == null) return 0;
        Integer n = row.get(predicted);
        return n == null ? 0 : n;
    }
}
