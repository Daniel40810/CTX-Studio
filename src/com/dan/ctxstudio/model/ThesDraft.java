package com.dan.ctxstudio.model;

import java.util.*;

/**
 * Entwurf eines Thesaurus: der geladene Stand plus eine Liste ausstehender CTX_THES-Aufrufe.
 * Eine Änderung, die eine ausstehende Gegenänderung aufhebt (anlegen ↔ entfernen derselben Beziehung),
 * lässt beide verschwinden; neue Begriffe, die wieder gelöscht werden, nehmen ihre Änderungen mit.
 */
public final class ThesDraft {

    private static final List<String> CODE_ORDER = Arrays.asList("PT", "SYN", "BT", "BTG", "BTP", "BTI", "NT", "NTG", "NTP", "NTI", "RT", "TR");

    private final ThesModel original;
    private final List<ThesOp> ops = new ArrayList<>();
    private ThesModel current;

    public ThesDraft(ThesModel original) {
        this.original = original;
        this.current = original;
    }

    public ThesModel original() { return original; }

    public ThesModel current() { return current; }

    public List<ThesOp> ops() { return Collections.unmodifiableList(ops); }

    public boolean isDirty() { return !ops.isEmpty(); }

    public int size() { return ops.size(); }

    public void add(ThesOp op) {
        String id = op.identity();
        if (id != null) {
            for (int i = ops.size() - 1; i >= 0; i--) {
                ThesOp o = ops.get(i);
                if (!id.equals(o.identity())) continue;
                if (o.isInverseOf(op)) {
                    ops.remove(i);
                    recompute();
                    return;
                }
                break;
            }
        }
        if (op.kind == ThesOp.Kind.SET_SN) {
            ops.removeIf(o -> o.kind == ThesOp.Kind.SET_SN && o.phrase.equals(op.phrase));
            ThesModel.Term t = original.term(op.phrase);
            if (t != null && Objects.equals(t.scopeNote, op.text)) {
                recompute();
                return;
            }
        }
        ops.add(op);
        recompute();
    }

    /** Begriff löschen. Ein im Entwurf neuer Begriff verschwindet samt allen Änderungen, die ihn betreffen. */
    public void dropTerm(String key) {
        ops.removeIf(o -> o.references(key));
        if (original.has(key)) ops.add(ThesOp.dropPhrase(key));
        recompute();
    }

    public void clear() {
        ops.clear();
        current = original;
    }

    private void recompute() {
        if (ops.isEmpty()) {
            current = original;
            return;
        }
        ThesModel m = original.copy();
        for (ThesOp o : ops) o.applyTo(m);
        current = m;
    }

    public boolean isNew(String key) {
        return current.has(key) && !original.has(key);
    }

    public boolean scopeNoteChanged(String key) {
        ThesModel.Term a = original.term(key), b = current.term(key);
        if (b == null) return false;
        return a == null ? b.scopeNote != null : !Objects.equals(a.scopeNote, b.scopeNote);
    }

    /** Zeilen der Begriffskarte mit Status: "" (unverändert), "neu" oder "entfernt". */
    public List<Object[]> rows(String key) {
        List<ThesModel.Row> now = current.rows(key);
        List<ThesModel.Row> before = original.rows(key);
        Set<ThesModel.Row> beforeSet = new HashSet<>(before), nowSet = new HashSet<>(now);
        List<Object[]> l = new ArrayList<>();
        for (ThesModel.Row r : now) l.add(new Object[]{r, beforeSet.contains(r) ? "" : "neu"});
        for (ThesModel.Row r : before) if (!nowSet.contains(r)) l.add(new Object[]{r, "entfernt"});
        Comparator<String> order = ThesModel.order();
        l.sort((x, y) -> {
            ThesModel.Row a = (ThesModel.Row) x[0], b = (ThesModel.Row) y[0];
            int c = Integer.compare(CODE_ORDER.indexOf(a.code), CODE_ORDER.indexOf(b.code));
            if (c != 0) return c;
            c = String.valueOf(a.language).compareTo(String.valueOf(b.language));
            return c != 0 ? c : order.compare(a.target, b.target);
        });
        return l;
    }

    /** Live-DDL der ausstehenden Änderungen; jeder Aufruf wird beim Speichern einzeln ausgeführt. */
    public String script() {
        StringBuilder sb = new StringBuilder();
        sb.append("-- Thesaurus ").append(original.name).append(": ").append(ops.size())
                .append(ops.size() == 1 ? " ausstehende Änderung" : " ausstehende Änderungen").append('\n');
        sb.append("-- „Speichern“ führt die Aufrufe einzeln aus und hält beim ersten Fehler an.\n");
        sb.append("BEGIN\n");
        for (ThesOp o : ops) sb.append("  ").append(o.call(original.name)).append(";\n");
        sb.append("END;\n/\n");
        return sb.toString();
    }
}
