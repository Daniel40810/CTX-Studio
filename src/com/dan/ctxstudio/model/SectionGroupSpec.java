package com.dan.ctxstudio.model;

import com.dan.ctxstudio.model.SectionEntry.Kind;
import java.util.*;

/**
 * CTX_DDL-Aufrufe für Section Groups: Neuanlage, Änderungen (REMOVE_SECTION vor ADD_*_SECTION), Löschen sowie
 * ALTER INDEX … PARAMETERS ('add zone|field|attr|stop section …') zum Übertragen auf bestehende Indizes.
 */
public final class SectionGroupSpec {

    public static final String PATH = "PATH_SECTION_GROUP";

    private SectionGroupSpec() { }

    public static String createScript(String name, String type, Collection<SectionEntry> entries) {
        StringBuilder b = new StringBuilder("BEGIN\n");
        b.append("  ctx_ddl.create_section_group(").append(lit(name)).append(", ").append(lit(type)).append(");\n");
        for (SectionEntry e : sorted(entries)) b.append("  ").append(addCall(name, e)).append('\n');
        return b.append("END;").toString();
    }

    /** Erst entfernen (auch geänderte), dann hinzufügen; null, wenn nichts zu tun ist. */
    public static String updateScript(String name, Collection<SectionEntry> before, Collection<SectionEntry> after) {
        Set<String> b = signatures(before);
        Set<String> a = signatures(after);
        List<String> lines = new ArrayList<>();
        for (SectionEntry e : sorted(before)) if (!a.contains(e.signature())) lines.add("  " + removeCall(name, e));
        for (SectionEntry e : sorted(after)) if (!b.contains(e.signature())) lines.add("  " + addCall(name, e));
        if (lines.isEmpty()) return null;
        return "BEGIN\n" + String.join("\n", lines) + "\nEND;";
    }

    public static int changeCount(Collection<SectionEntry> before, Collection<SectionEntry> after) {
        Set<String> b = signatures(before);
        Set<String> a = signatures(after);
        int n = 0;
        for (String s : b) if (!a.contains(s)) n++;
        for (String s : a) if (!b.contains(s)) n++;
        return n;
    }

    public static Set<String> signatures(Collection<SectionEntry> c) {
        Set<String> s = new HashSet<>();
        for (SectionEntry e : c) s.add(e.signature());
        return s;
    }

    public static String dropScript(String name) {
        return "BEGIN\n  ctx_ddl.drop_section_group(" + lit(name) + ");\nEND;";
    }

    static String addCall(String g, SectionEntry e) {
        switch (e.kind) {
            case ZONE: return "ctx_ddl.add_zone_section(" + lit(g) + ", " + lit(e.name) + ", " + lit(e.tag) + ");";
            case FIELD: return "ctx_ddl.add_field_section(" + lit(g) + ", " + lit(e.name) + ", " + lit(e.tag) + ", " + (e.visible ? "TRUE" : "FALSE") + ");";
            case ATTR: return "ctx_ddl.add_attr_section(" + lit(g) + ", " + lit(e.name) + ", " + lit(e.tag) + ");";
            case SPECIAL: return "ctx_ddl.add_special_section(" + lit(g) + ", " + lit(e.name) + ");";
            case STOP: return "ctx_ddl.add_stop_section(" + lit(g) + ", " + lit(e.tag) + ");";
            case MDATA: return "ctx_ddl.add_mdata_section(" + lit(g) + ", " + lit(e.name) + ", " + lit(e.tag) + ");";
            case SDATA: return "ctx_ddl.add_sdata_section(" + lit(g) + ", " + lit(e.name) + ", " + lit(e.tag)
                    + (e.datatype != null ? ", " + lit(e.datatype) : "") + ");";
            case NDATA: return "ctx_ddl.add_ndata_section(" + lit(g) + ", " + lit(e.name) + ", " + lit(e.tag) + ");";
            case MVDATA: return "ctx_ddl.add_mvdata_section(" + lit(g) + ", " + lit(e.name) + ", " + lit(e.tag) + ");";
            default: return "-- " + e.rawType + " " + e.name + " lässt sich nicht anlegen";
        }
    }

    /** Über den Namen; Sections ohne Namen (z. B. Stop-Sections) über ihre ID. */
    static String removeCall(String g, SectionEntry e) {
        if (e.name != null) return "ctx_ddl.remove_section(" + lit(g) + ", " + lit(e.name) + ");";
        if (e.id != null) return "ctx_ddl.remove_section(" + lit(g) + ", " + e.id + ");";
        return "-- " + e + " hat weder Namen noch ID";
    }

    /** Eine Zeile für ALTER INDEX … PARAMETERS; null, wenn die Art so nicht übertragbar ist. */
    public static String indexParameter(SectionEntry e) {
        switch (e.kind) {
            case ZONE: return "add zone section " + e.name + " tag " + e.tag;
            case FIELD: return "add field section " + e.name + " tag " + e.tag + (e.visible ? " visible" : " invisible");
            case ATTR: return "add attr section " + e.name + " tag " + e.tag;
            case STOP: return "add stop section " + e.tag;
            default: return null;
        }
    }

    /**
     * Anweisungen, die Sections ohne Rebuild zu einem bestehenden Index hinzufügen.
     *
     * @param allowed   Arten, die der Gruppentyp des Index erlaubt
     * @param inIndex   Schlüssel ({@link SectionEntry#key()}) der Sections, die der Index schon hat
     * @return Anweisungen; Zeilen mit „--“ sind Hinweise (übersprungene Einträge) und werden nicht ausgeführt
     */
    public static List<String> addToIndexStatements(String index, Collection<SectionEntry> entries, Set<Kind> allowed, Set<String> inIndex) {
        List<String> l = new ArrayList<>();
        int present = 0, notAllowed = 0, notAddable = 0;
        for (SectionEntry e : sorted(entries)) {
            String p = indexParameter(e);
            if (p == null) { notAddable++; continue; }
            if (allowed != null && !allowed.contains(e.kind)) { notAllowed++; continue; }
            if (inIndex != null && inIndex.contains(e.key())) { present++; continue; }
            l.add("ALTER INDEX " + IndexSpec.ident(index) + " PARAMETERS (" + lit(p) + ")");
        }
        if (present > 0) l.add(0, "-- übersprungen: " + present + " schon im Index");
        if (notAllowed > 0) l.add(0, "-- übersprungen: " + notAllowed + " – Art passt nicht zur Section Group des Index");
        if (notAddable > 0) l.add(0, "-- übersprungen: " + notAddable + " – nur Zone, Feld, Attribut und Stop lassen sich ohne Rebuild hinzufügen");
        return l;
    }

    private static List<SectionEntry> sorted(Collection<SectionEntry> c) {
        List<SectionEntry> l = new ArrayList<>(c);
        l.sort(Comparator.comparing((SectionEntry e) -> e.kind.ordinal())
                .thenComparing(e -> e.id == null ? Integer.MAX_VALUE : e.id)
                .thenComparing(SectionEntry::key));
        return l;
    }

    static String lit(String s) {
        return s == null ? "NULL" : "'" + s.replace("'", "''") + "'";
    }
}
