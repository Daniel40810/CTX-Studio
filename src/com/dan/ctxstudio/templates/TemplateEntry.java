package com.dan.ctxstudio.templates;

import com.dan.ctxstudio.model.*;
import com.dan.ctxstudio.model.SectionEntry.Kind;
import java.util.*;

/**
 * Ein Eintrag einer Vorlage: eine Preference, Stoplist, Section Group oder ein MULTI_LEXER samt Inhalt.
 * Der Name enthält den Platzhalter {@value #PREFIX} für das Präfix, das beim Anwenden eingesetzt wird –
 * auch in Sub-Lexer-Verweisen, damit ein MULTI_LEXER auf Lexer desselben Bündels zeigen kann.
 */
public final class TemplateEntry {

    public static final String PREFIX = "{P}";

    public String name;
    public String prefClass;
    public String object;
    /** Attribut-Preferences (DATASTORE, FILTER, LEXER, WORDLIST, STORAGE …). */
    public final Map<String, String> attributes = new LinkedHashMap<>();
    /** Stoplists. */
    public final List<StopEntry> stopwords = new ArrayList<>();
    /** Section Groups. */
    public final List<SectionEntry> sections = new ArrayList<>();
    /** Section Groups: nur schreibbare Gruppen-Attribute (z. B. JSON_ENABLE) – gibt es nur in Vorlagen. */
    public final Map<String, String> groupAttributes = new LinkedHashMap<>();
    /** Section Groups: nur schreibbare Section-Attribute {Section, Attribut, Wert} (z. B. OPTIMIZED_FOR). */
    public final List<String[]> sectionAttributes = new ArrayList<>();
    /** MULTI_LEXER. */
    public final List<SubLexerEntry> subLexers = new ArrayList<>();

    public boolean isStoplist() { return "STOPLIST".equals(prefClass); }

    public boolean isSectionGroup() { return "SECTION_GROUP".equals(prefClass); }

    public boolean isMultiLexer() { return "LEXER".equals(prefClass) && MultiLexerSpec.OBJECT.equals(object); }

    /** Name mit eingesetztem Präfix, in Großschrift. */
    public String resolve(String prefix) {
        return resolve(name, prefix);
    }

    static String resolve(String n, String prefix) {
        return n == null ? null : n.replace(PREFIX, prefix == null ? "" : prefix).trim().toUpperCase(Locale.ROOT);
    }

    /** Kurzbeschreibung des Inhalts für Listen. */
    public String summary() {
        if (isStoplist()) {
            int w = 0, c = 0, t = 0;
            for (StopEntry e : stopwords) {
                if (e.type == StopEntry.Type.CLASS) c++; else if (e.type == StopEntry.Type.THEME) t++; else w++;
            }
            return w + " Wörter" + (c > 0 ? ", " + c + " Klassen" : "") + (t > 0 ? ", " + t + " Themen" : "");
        }
        if (isSectionGroup()) {
            String s = sections.size() + " Sections";
            if (!groupAttributes.isEmpty()) s += ", Gruppen-Attribute " + String.join(", ", groupAttributes.keySet());
            if (!sectionAttributes.isEmpty()) s += ", " + sectionAttributes.size() + " Section-Attribute";
            return s;
        }
        if (isMultiLexer()) {
            List<String> l = new ArrayList<>();
            for (SubLexerEntry e : MultiLexerSpec.sorted(subLexers)) l.add(e.language + " → " + e.subLexer);
            return String.join(", ", l);
        }
        return attributes.size() + " Attribute" + (attributes.isEmpty() ? "" : ": " + String.join(", ", attributes.keySet()));
    }

    /** Anlage-Skript (BEGIN … END;) mit eingesetztem Präfix. */
    public String createScript(String prefix) {
        String n = resolve(prefix);
        if (isStoplist()) return StoplistSpec.createScript(n, object, stopwords);
        if (isMultiLexer()) {
            List<SubLexerEntry> subs = new ArrayList<>();
            for (SubLexerEntry e : subLexers) {
                subs.add(new SubLexerEntry(e.language, e.altValue, resolve(e.subLexer, prefix), e.languageDependent));
            }
            return MultiLexerSpec.createScript(n, subs);
        }
        if (isSectionGroup()) {
            String s = SectionGroupSpec.createScript(n, object, sections);
            StringBuilder extra = new StringBuilder();
            for (Map.Entry<String, String> a : groupAttributes.entrySet()) {
                extra.append("  ctx_ddl.set_sec_grp_attr(").append(lit(n)).append(", ").append(lit(a.getKey())).append(", ")
                        .append(lit(a.getValue())).append(");\n");
            }
            for (String[] a : sectionAttributes) {
                extra.append("  ctx_ddl.set_section_attribute(").append(lit(n)).append(", ").append(lit(a[0])).append(", ")
                        .append(lit(a[1])).append(", ").append(lit(a[2])).append(");\n");
            }
            if (extra.length() == 0) return s;
            int end = s.lastIndexOf("END;");
            return s.substring(0, end) + extra + s.substring(end);
        }
        return PreferenceSpec.createScript(n, object, attributes);
    }

    public String dropScript(String prefix) {
        String n = resolve(prefix);
        if (isStoplist()) return StoplistSpec.dropScript(n);
        if (isSectionGroup()) return SectionGroupSpec.dropScript(n);
        return PreferenceSpec.dropScript(n);
    }

    /** Namensraum für die Konfliktprüfung: Preferences, Stoplists und Section Groups dürfen gleich heißen. */
    public String namespace() {
        return isStoplist() ? "STOPLIST" : isSectionGroup() ? "SECTION_GROUP" : "PREF";
    }

    private static String lit(String s) {
        return s == null ? "NULL" : "'" + s.replace("'", "''") + "'";
    }

    // ------------------------------------------------------------------ JSON

    Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("class", prefClass);
        m.put("object", object);
        if (isStoplist()) {
            List<Object> l = new ArrayList<>();
            for (StopEntry e : stopwords) {
                Map<String, Object> x = new LinkedHashMap<>();
                x.put("type", e.type.name());
                x.put("text", e.text);
                if (e.language != null) x.put("language", e.language);
                if (e.pattern != null) x.put("pattern", e.pattern);
                l.add(x);
            }
            m.put("stopwords", l);
        } else if (isSectionGroup()) {
            List<Object> l = new ArrayList<>();
            for (SectionEntry e : sections) {
                Map<String, Object> x = new LinkedHashMap<>();
                x.put("kind", e.kind.name());
                if (e.name != null) x.put("name", e.name);
                if (e.tag != null) x.put("tag", e.tag);
                if (e.kind == Kind.FIELD) x.put("visible", e.visible);
                if (e.datatype != null) x.put("datatype", e.datatype);
                l.add(x);
            }
            m.put("sections", l);
            if (!groupAttributes.isEmpty()) m.put("groupAttributes", new LinkedHashMap<>(groupAttributes));
            if (!sectionAttributes.isEmpty()) {
                List<Object> sa = new ArrayList<>();
                for (String[] a : sectionAttributes) {
                    Map<String, Object> x = new LinkedHashMap<>();
                    x.put("section", a[0]);
                    x.put("attribute", a[1]);
                    x.put("value", a[2]);
                    sa.add(x);
                }
                m.put("sectionAttributes", sa);
            }
        } else if (isMultiLexer()) {
            List<Object> l = new ArrayList<>();
            for (SubLexerEntry e : MultiLexerSpec.sorted(subLexers)) {
                Map<String, Object> x = new LinkedHashMap<>();
                x.put("language", e.language);
                x.put("lexer", e.subLexer);
                if (e.altValue != null) x.put("altValue", e.altValue);
                if (!e.languageDependent) x.put("languageDependent", false);
                l.add(x);
            }
            m.put("subLexers", l);
        } else {
            m.put("attributes", new LinkedHashMap<>(attributes));
        }
        return m;
    }

    @SuppressWarnings("unchecked")
    static TemplateEntry fromJson(Object o) {
        if (!(o instanceof Map)) throw new IllegalArgumentException("Eintrag ist kein Objekt");
        Map<String, Object> m = (Map<String, Object>) o;
        TemplateEntry e = new TemplateEntry();
        e.name = str(m.get("name"));
        e.prefClass = upper(m.get("class"));
        e.object = upper(m.get("object"));
        if (e.name == null || e.name.isEmpty()) throw new IllegalArgumentException("Eintrag ohne Namen");
        if (e.prefClass == null || e.object == null) throw new IllegalArgumentException(e.name + ": class und object fehlen");
        if (m.get("attributes") instanceof Map) {
            for (Map.Entry<String, Object> a : ((Map<String, Object>) m.get("attributes")).entrySet()) {
                e.attributes.put(a.getKey().toUpperCase(Locale.ROOT), str(a.getValue()));
            }
        }
        for (Object x : list(m.get("stopwords"))) {
            Map<String, Object> w = (Map<String, Object>) x;
            e.stopwords.add(new StopEntry(StopEntry.Type.parse(str(w.get("type"))), str(w.get("text")), str(w.get("language")), str(w.get("pattern"))));
        }
        for (Object x : list(m.get("sections"))) {
            Map<String, Object> w = (Map<String, Object>) x;
            Kind k = Kind.valueOf(upper(w.get("kind")));
            e.sections.add(SectionEntry.of(k, str(w.get("name")), str(w.get("tag")), Boolean.TRUE.equals(w.get("visible")), str(w.get("datatype"))));
        }
        if (m.get("groupAttributes") instanceof Map) {
            for (Map.Entry<String, Object> a : ((Map<String, Object>) m.get("groupAttributes")).entrySet()) {
                e.groupAttributes.put(a.getKey().toUpperCase(Locale.ROOT), str(a.getValue()));
            }
        }
        for (Object x : list(m.get("sectionAttributes"))) {
            Map<String, Object> w = (Map<String, Object>) x;
            e.sectionAttributes.add(new String[]{upper(w.get("section")), upper(w.get("attribute")), str(w.get("value"))});
        }
        for (Object x : list(m.get("subLexers"))) {
            Map<String, Object> w = (Map<String, Object>) x;
            e.subLexers.add(new SubLexerEntry(str(w.get("language")), str(w.get("altValue")), str(w.get("lexer")),
                    !Boolean.FALSE.equals(w.get("languageDependent"))));
        }
        return e;
    }

    private static List<Object> list(Object o) {
        @SuppressWarnings("unchecked") List<Object> l = o instanceof List ? (List<Object>) o : Collections.emptyList();
        return l;
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String upper(Object o) {
        return o == null ? null : String.valueOf(o).trim().toUpperCase(Locale.ROOT);
    }
}
