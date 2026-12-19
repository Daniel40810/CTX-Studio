package com.dan.ctxstudio.model;

import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Baut einen Thesaurus aus einem Modell als Folge von CTX_THES-Aufrufen nach – Grundlage für Import und Kopie
 * (statt IMPORT_THESAURUS, das in 21c nach Zeilen mit Umlauten Zeichen der Folgezeile verschluckt).
 * Reihenfolge: Begriffe, Hierarchie, RT (je Paar einmal), Synonymringe als Stern mit anschließendem
 * Vorzugsbegriff, Übersetzungen, Scope Notes.
 */
public final class ThesScript {

    private ThesScript() { }

    public static List<ThesOp> ops(ThesModel m) {
        List<ThesOp> l = new ArrayList<>();
        Comparator<String> order = ThesModel.order();
        List<String> keys = m.sortedKeys();
        for (String k : keys) l.add(ThesOp.createPhrase(k));
        List<ThesModel.Hier> hier = new ArrayList<>(m.allHier());
        hier.sort((a, b) -> {
            int c = order.compare(a.broader, b.broader);
            if (c == 0) c = order.compare(a.narrower, b.narrower);
            return c != 0 ? c : a.kind.compareTo(b.kind);
        });
        for (ThesModel.Hier h : hier) l.add(ThesOp.createRelation(h.broader, "NT" + h.kind, h.narrower));
        List<List<String>> rel = new ArrayList<>(m.allRelated());
        rel.sort((a, b) -> {
            int c = order.compare(a.get(0), b.get(0));
            return c != 0 ? c : order.compare(a.get(1), b.get(1));
        });
        for (List<String> p : rel) l.add(ThesOp.createRelation(p.get(0), "RT", p.get(1)));
        List<ThesModel.Ring> rings = new ArrayList<>(m.allRings());
        rings.sort((a, b) -> order.compare(first(a), first(b)));
        for (ThesModel.Ring r : rings) {
            List<String> mem = new ArrayList<>(r.members);
            mem.sort(order);
            String hub = r.pt != null ? r.pt : mem.get(0);
            for (String x : mem) if (!x.equals(hub)) l.add(ThesOp.createRelation(hub, "SYN", x));
            if (r.pt != null) l.add(ThesOp.setPreferred(r.pt));
        }
        for (String k : keys) {
            for (Map.Entry<String, List<String>> e : m.term(k).translations.entrySet()) {
                for (String t : e.getValue()) l.add(ThesOp.createTranslation(k, e.getKey(), t));
            }
        }
        for (String k : keys) {
            String sn = m.term(k).scopeNote;
            if (sn != null && !sn.trim().isEmpty()) l.add(ThesOp.setScopeNote(k, limitBytes(sn.trim(), 2000)));
        }
        return l;
    }

    private static String first(ThesModel.Ring r) {
        List<String> mem = new ArrayList<>(r.members);
        mem.sort(ThesModel.order());
        return mem.isEmpty() ? "" : mem.get(0);
    }

    /** Kürzt auf höchstens n Byte UTF-8, ohne ein Zeichen zu zerschneiden. */
    static String limitBytes(String s, int n) {
        if (s.getBytes(StandardCharsets.UTF_8).length <= n) return s;
        StringBuilder sb = new StringBuilder();
        int bytes = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            int len = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
            if (bytes + len > n) break;
            sb.appendCodePoint(cp);
            bytes += len;
            i += Character.charCount(cp);
        }
        return sb.toString();
    }

    /** Kennzahlen für die Vorschau. */
    public static String summary(ThesModel m) {
        int pts = 0, notes = 0;
        for (ThesModel.Ring r : m.allRings()) if (r.pt != null) pts++;
        for (String k : m.sortedKeys()) if (m.term(k).scopeNote != null) notes++;
        return m.size() + " Begriffe · " + m.hierCount() + " BT/NT · " + m.relatedCount() + " RT · " + m.ringCount() + " Synonymringe ("
                + pts + " mit Vorzugsbegriff) · " + m.translationCount() + " Übersetzungen · " + notes + " Scope Notes";
    }
}
