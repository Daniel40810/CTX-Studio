package com.dan.ctxstudio.templates;

import java.io.File;
import java.util.*;

/**
 * Vorlage: ein Bündel aus einem oder mehreren Katalog-Einträgen (Rezept). Eine Datei je Vorlage,
 * Format „ctxstudio-template/1“. Beim Anwenden wird {@value TemplateEntry#PREFIX} durch ein Präfix ersetzt.
 */
public final class Template {

    public static final String FORMAT = "ctxstudio-template/1";

    public String name;
    public String description = "";
    /** Mitgelieferte Werksvorlage (wird bei „Werksvorlagen wiederherstellen“ neu geschrieben). */
    public boolean builtin;
    public String created;
    public final List<TemplateEntry> entries = new ArrayList<>();
    /** Datei, aus der die Vorlage gelesen wurde (null = noch nicht gespeichert). */
    public transient File file;

    /**
     * Reihenfolge fürs Anlegen: zuerst alles außer MULTI_LEXER, dann die MULTI_LEXER –
     * deren Sub-Lexer müssen schon existieren.
     */
    public List<TemplateEntry> creationOrder() {
        List<TemplateEntry> l = new ArrayList<>();
        for (TemplateEntry e : entries) if (!e.isMultiLexer()) l.add(e);
        for (TemplateEntry e : entries) if (e.isMultiLexer()) l.add(e);
        return l;
    }

    /** Vollständiges Skript für die Vorschau. */
    public String script(String prefix) {
        StringBuilder b = new StringBuilder();
        b.append("-- Vorlage „").append(name).append("“ mit Präfix ").append(prefix == null || prefix.isEmpty() ? "(keins)" : prefix).append('\n');
        if (description != null && !description.isEmpty()) b.append("-- ").append(description.replace("\n", "\n-- ")).append('\n');
        for (TemplateEntry e : creationOrder()) {
            b.append("\n-- ").append(e.resolve(prefix)).append("  (").append(e.prefClass).append(" · ").append(e.object).append(")\n");
            b.append(e.createScript(prefix)).append("\n/\n");
        }
        return b.toString();
    }

    /**
     * Wählt für den Index-Wizard je Klasse einen Eintrag aus: bei mehreren Lexern den MULTI_LEXER,
     * sonst den einzigen der Klasse.
     */
    public Map<String, String> wizardSelection(String prefix, String owner) {
        Map<String, List<TemplateEntry>> byClass = new LinkedHashMap<>();
        for (TemplateEntry e : entries) byClass.computeIfAbsent(e.prefClass, k -> new ArrayList<>()).add(e);
        Map<String, String> m = new LinkedHashMap<>();
        for (Map.Entry<String, List<TemplateEntry>> c : byClass.entrySet()) {
            TemplateEntry pick = null;
            if (c.getValue().size() == 1) pick = c.getValue().get(0);
            else for (TemplateEntry e : c.getValue()) if (e.isMultiLexer()) pick = e;
            if (pick != null) m.put(c.getKey(), (owner == null ? "" : owner + ".") + pick.resolve(prefix));
        }
        return m;
    }

    public Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("format", FORMAT);
        m.put("name", name);
        m.put("description", description == null ? "" : description);
        if (builtin) m.put("builtin", true);
        if (created != null) m.put("created", created);
        List<Object> l = new ArrayList<>();
        for (TemplateEntry e : entries) l.add(e.toJson());
        m.put("entries", l);
        return m;
    }

    @SuppressWarnings("unchecked")
    public static Template fromJson(String text) {
        Object o = Json.parse(text);
        if (!(o instanceof Map)) throw new IllegalArgumentException("Vorlage ist kein JSON-Objekt");
        Map<String, Object> m = (Map<String, Object>) o;
        Object fmt = m.get("format");
        if (fmt != null && !FORMAT.equals(fmt)) throw new IllegalArgumentException("Unbekanntes Format " + fmt);
        Template t = new Template();
        t.name = m.get("name") == null ? null : String.valueOf(m.get("name"));
        if (t.name == null || t.name.trim().isEmpty()) throw new IllegalArgumentException("Vorlage ohne Namen");
        t.description = m.get("description") == null ? "" : String.valueOf(m.get("description"));
        t.builtin = Boolean.TRUE.equals(m.get("builtin"));
        t.created = m.get("created") == null ? null : String.valueOf(m.get("created"));
        Object es = m.get("entries");
        if (!(es instanceof List) || ((List<Object>) es).isEmpty()) throw new IllegalArgumentException("Vorlage ohne Einträge");
        for (Object e : (List<Object>) es) t.entries.add(TemplateEntry.fromJson(e));
        return t;
    }

    @Override
    public String toString() {
        return name;
    }
}
