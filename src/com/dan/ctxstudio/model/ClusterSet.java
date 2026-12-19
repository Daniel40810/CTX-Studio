package com.dan.ctxstudio.model;

import java.util.*;

/**
 * Ergebnis von CTX_CLS.CLUSTERING – aus dem Speicher oder aus zwei Ergebnistabellen: Cluster mit Elternknoten
 * (KMEAN ist hierarchisch, innere Knoten haben Größe 0) und Zuordnungen Dokument → Cluster mit Score.
 */
public class ClusterSet {

    public static final class Cluster {
        public final long id;
        public final long parent;
        public final long size;
        public final double quality;
        public final String label;
        public final String descript;
        public final List<Cluster> children = new ArrayList<>();
        /** Layout (vom Kartenzeichner gesetzt). */
        public double x, y, r;

        public Cluster(long id, long parent, long size, double quality, String label, String descript) {
            this.id = id;
            this.parent = parent;
            this.size = size;
            this.quality = quality;
            this.label = label == null ? "" : label;
            this.descript = descript == null ? "" : descript;
        }

        public boolean isLeaf() { return children.isEmpty(); }

        /** Größe einschließlich aller Unterknoten. */
        public long totalSize() {
            if (children.isEmpty()) return size;
            long s = 0;
            for (Cluster c : children) s += c.totalSize();
            return s;
        }

        /** Top-Begriffe, wie Oracle sie in DESCRIPT liefert (kommagetrennt). */
        public List<String> terms(int max) {
            List<String> l = new ArrayList<>();
            for (String t : descript.split(",")) {
                if (t.trim().isEmpty()) continue;
                l.add(t.trim());
                if (l.size() >= max) break;
            }
            return l;
        }
    }

    public static final class Doc {
        public final long docid;
        public final long clusterId;
        public final double score;

        public Doc(long docid, long clusterId, double score) {
            this.docid = docid;
            this.clusterId = clusterId;
            this.score = score;
        }
    }

    /** Herkunft: "Speicher" oder "Tabellen A / B". */
    public String origin = "";
    /** CONTEXT-Index, dessen Dokumente geclustert wurden (für Vorschau und Öffnen), oder null. */
    public String sourceIndex;
    public final Map<Long, Cluster> clusters = new LinkedHashMap<>();
    public final List<Doc> docs = new ArrayList<>();
    public final List<Cluster> roots = new ArrayList<>();

    /** Baumstruktur aus PARENT aufbauen (Wurzeln: Elternknoten nicht im Ergebnis). */
    public void link() {
        roots.clear();
        for (Cluster c : clusters.values()) c.children.clear();
        for (Cluster c : clusters.values()) {
            Cluster p = clusters.get(c.parent);
            if (p != null && p != c) p.children.add(c); else roots.add(c);
        }
    }

    /** Dokumente eines Clusters samt aller Unterknoten, nach Score absteigend. */
    public List<Doc> docsOf(Cluster c) {
        Set<Long> ids = new HashSet<>();
        Deque<Cluster> q = new ArrayDeque<>();
        q.add(c);
        while (!q.isEmpty()) {
            Cluster x = q.poll();
            ids.add(x.id);
            q.addAll(x.children);
        }
        List<Doc> l = new ArrayList<>();
        for (Doc d : docs) if (ids.contains(d.clusterId)) l.add(d);
        l.sort((a, b) -> Double.compare(b.score, a.score));
        return l;
    }

    public int leafCount() {
        int n = 0;
        for (Cluster c : clusters.values()) if (c.isLeaf()) n++;
        return n;
    }

    public long distinctDocs() {
        Set<Long> s = new HashSet<>();
        for (Doc d : docs) s.add(d.docid);
        return s.size();
    }
}
