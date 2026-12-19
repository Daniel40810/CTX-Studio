package com.dan.ctxstudio.model;

import java.util.*;

/**
 * Entwurf für Regeln und Stopp-Entitäten einer Extraktions-Policy. CTX_ENTITY kennt kein Ändern: eine geänderte
 * Regel wird entfernt und neu angelegt. Dieselbe ID lässt sich erst nach einem COMPILE wieder vergeben
 * (sonst ORA-00001) – deshalb steht zwischen Entfernen und Anlegen ein COMPILE, wenn eine ID oder ein
 * Stopp-Schlüssel wiederkehrt.
 */
public final class EntityDraft {

    public static final class Item<T> {
        public final T orig;
        public T cur;
        public boolean deleted;

        Item(T orig, T cur) {
            this.orig = orig;
            this.cur = cur;
        }

        public boolean isNew() { return orig == null; }
    }

    /** Ein Aufruf mit lesbarer Beschreibung. */
    public static final class Call {
        public final String plsql;
        public final String label;
        public final boolean compile;

        Call(String plsql, String label, boolean compile) {
            this.plsql = plsql;
            this.label = label;
            this.compile = compile;
        }
    }

    public final List<Item<EntityRule>> rules = new ArrayList<>();
    public final List<Item<StopEntity>> stops = new ArrayList<>();

    public void load(List<EntityRule> r, List<StopEntity> s) {
        rules.clear();
        stops.clear();
        for (EntityRule x : r) rules.add(new Item<>(x, x.copy()));
        for (StopEntity x : s) stops.add(new Item<>(x, x.copy()));
    }

    public void discard() {
        rules.removeIf(Item::isNew);
        stops.removeIf(Item::isNew);
        for (Item<EntityRule> i : rules) {
            i.deleted = false;
            i.cur = i.orig.copy();
        }
        for (Item<StopEntity> i : stops) {
            i.deleted = false;
            i.cur = i.orig.copy();
        }
    }

    public Item<EntityRule> addRule(EntityRule r) {
        Item<EntityRule> i = new Item<>(null, r);
        rules.add(i);
        return i;
    }

    public Item<StopEntity> addStop(StopEntity s) {
        Item<StopEntity> i = new Item<>(null, s);
        stops.add(i);
        return i;
    }

    public int nextRuleId() {
        int m = 0;
        for (Item<EntityRule> i : rules) {
            m = Math.max(m, i.cur.id);
            if (i.orig != null) m = Math.max(m, i.orig.id);
        }
        return m + 1;
    }

    public static boolean changed(Item<EntityRule> i) {
        return !i.isNew() && !i.deleted && !i.cur.sameContent(i.orig);
    }

    public static boolean stopChanged(Item<StopEntity> i) {
        return !i.isNew() && !i.deleted && !i.cur.sameContent(i.orig);
    }

    public boolean dirty() {
        return pending() > 0;
    }

    public int pending() {
        int n = 0;
        for (Item<EntityRule> i : rules) if (i.isNew() ? !i.deleted : (i.deleted || changed(i))) n++;
        for (Item<StopEntity> i : stops) if (i.isNew() ? !i.deleted : (i.deleted || stopChanged(i))) n++;
        return n;
    }

    /** Regeln, wie sie nach dem Speichern aussähen (für die Prüfung in einer temporären Policy). */
    public List<EntityRule> finalRules() {
        List<EntityRule> l = new ArrayList<>();
        for (Item<EntityRule> i : rules) if (!i.deleted) l.add(i.cur);
        return l;
    }

    public List<StopEntity> finalStops() {
        List<StopEntity> l = new ArrayList<>();
        for (Item<StopEntity> i : stops) if (!i.deleted) l.add(i.cur);
        return l;
    }

    /** Fehler, mit denen nicht gespeichert werden kann. */
    public List<String> problems() {
        List<String> p = new ArrayList<>();
        Set<Integer> ids = new HashSet<>();
        for (Item<EntityRule> i : rules) {
            if (i.deleted) continue;
            if (!ids.add(i.cur.id)) p.add("Regel-ID " + i.cur.id + " kommt doppelt vor.");
            if (i.isNew() || changed(i)) for (String s : i.cur.problems()) p.add("Regel " + i.cur.id + ": " + s);
        }
        Set<String> keys = new HashSet<>();
        for (Item<StopEntity> i : stops) {
            if (i.deleted) continue;
            String pr = i.cur.problem();
            if (pr != null && (i.isNew() || stopChanged(i))) p.add("Stopp-Entität " + label(i.cur) + ": " + pr);
            if (pr == null && !keys.add(i.cur.key())) p.add("Stopp-Entität " + label(i.cur) + " steht doppelt.");
        }
        return p;
    }

    public static String label(StopEntity s) {
        return (s.name == null ? "(alle)" : "„" + s.name + "“") + (s.type == null ? "" : " / " + s.type);
    }

    /** Aufrufe in der richtigen Reihenfolge: Entfernen, ggf. COMPILE, Anlegen, COMPILE. */
    public List<Call> calls(String policy) {
        List<Call> l = new ArrayList<>();
        Set<Integer> removedIds = new HashSet<>();
        Set<String> removedKeys = new HashSet<>();
        for (Item<EntityRule> i : rules) {
            if (!i.isNew() && (i.deleted || changed(i))) {
                l.add(new Call("BEGIN ctx_entity.remove_extract_rule(" + lit(policy) + ", " + i.orig.id + "); END;",
                        "Regel " + i.orig.id + " entfernen", false));
                removedIds.add(i.orig.id);
            }
        }
        for (Item<StopEntity> i : stops) {
            if (!i.isNew() && (i.deleted || stopChanged(i))) {
                l.add(new Call("BEGIN ctx_entity.remove_stop_entity(" + lit(policy) + ", " + lit(i.orig.name) + ", " + lit(i.orig.type) + "); END;",
                        "Stopp-Entität " + label(i.orig) + " entfernen", false));
                removedKeys.add(i.orig.key());
            }
        }
        List<Call> adds = new ArrayList<>();
        boolean reuse = false;
        for (Item<EntityRule> i : rules) {
            if (i.deleted || !(i.isNew() || changed(i))) continue;
            if (removedIds.contains(i.cur.id)) reuse = true;
            adds.add(new Call("BEGIN ctx_entity.add_extract_rule(" + lit(policy) + ", " + i.cur.id + ", " + lit(i.cur.toXml()) + "); END;",
                    "Regel " + i.cur.id + " anlegen", false));
        }
        for (Item<StopEntity> i : stops) {
            if (i.deleted || !(i.isNew() || stopChanged(i))) continue;
            if (removedKeys.contains(i.cur.key())) reuse = true;
            adds.add(new Call("BEGIN ctx_entity.add_stop_entity(" + lit(policy) + ", " + lit(i.cur.name) + ", " + lit(i.cur.type) + ", "
                    + lit(i.cur.comments) + "); END;", "Stopp-Entität " + label(i.cur) + " anlegen", false));
        }
        if (reuse) l.add(compile(policy, "COMPILE (gibt IDs frei)"));
        l.addAll(adds);
        if (!l.isEmpty()) l.add(compile(policy, "COMPILE"));
        return l;
    }

    public static Call compile(String policy, String label) {
        return new Call("BEGIN ctx_entity.compile(" + lit(policy) + "); END;", label, true);
    }

    public static String lit(String s) {
        return s == null ? "NULL" : "'" + s.replace("'", "''") + "'";
    }

    /** Lesbares Skript. */
    public static String script(List<Call> calls) {
        StringBuilder b = new StringBuilder();
        for (Call c : calls) {
            String s = c.plsql.replaceFirst("^BEGIN ", "BEGIN\n  ").replaceFirst(" END;$", "\nEND;");
            b.append("-- ").append(c.label).append('\n').append(s).append("\n/\n");
        }
        return b.toString();
    }
}
