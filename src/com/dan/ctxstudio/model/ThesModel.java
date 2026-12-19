package com.dan.ctxstudio.model;

import java.text.Collator;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ein Thesaurus im Speicher: Begriffe (aus CTX_USER_THES_PHRASES) und Beziehungen (aus EXPORT_THESAURUS).
 * Hierarchien (BT/NT mit G/P/I), verwandte Begriffe (RT), Synonymringe mit Vorzugsbegriff (PT),
 * Übersetzungen je Sprache und Scope Notes. Dieselbe Struktur trägt den Entwurf, auf den
 * {@link ThesOp}s angewendet werden.
 */
public final class ThesModel {

    /** Arten der Hierarchie: "" = allgemein, G = generisch, P = partitiv, I = Instanz. */
    public static final String[] KINDS = {"", "G", "P", "I"};

    private static final Pattern QUALIFIED = Pattern.compile("^(.*\\S)\\s*\\(([^()]+)\\)$");

    /** Ein Begriff. {@link #key} ist die Schreibweise wie im Export, mit Qualifier: „PRIEL (WATT)“. */
    public static final class Term {
        public final String key;
        public String phrase;
        public String qualifier;
        public String scopeNote;
        /** Sprache → Übersetzungen. */
        public final Map<String, List<String>> translations = new TreeMap<>();
        /** Zeilen dieses Begriffs aus EXPORT_THESAURUS (ctxload-Format). */
        public final List<String> dumpLines = new ArrayList<>();

        Term(String key) {
            this.key = key;
            Matcher m = QUALIFIED.matcher(key);
            if (m.matches()) {
                phrase = m.group(1);
                qualifier = m.group(2).trim();
            } else {
                phrase = key;
            }
        }

        Term copy() {
            Term t = new Term(key);
            t.phrase = phrase;
            t.qualifier = qualifier;
            t.scopeNote = scopeNote;
            for (Map.Entry<String, List<String>> e : translations.entrySet()) t.translations.put(e.getKey(), new ArrayList<>(e.getValue()));
            t.dumpLines.addAll(dumpLines);
            return t;
        }
    }

    /** Hierarchie-Kante: broader ist Oberbegriff von narrower. */
    public static final class Hier {
        public final String broader;
        public final String narrower;
        public final String kind;

        public Hier(String broader, String narrower, String kind) {
            this.broader = broader;
            this.narrower = narrower;
            this.kind = kind == null ? "" : kind;
        }

        @Override public boolean equals(Object o) {
            if (!(o instanceof Hier)) return false;
            Hier h = (Hier) o;
            return broader.equals(h.broader) && narrower.equals(h.narrower) && kind.equals(h.kind);
        }

        @Override public int hashCode() { return Objects.hash(broader, narrower, kind); }
    }

    /** Synonymring; pt ist der Vorzugsbegriff oder null. */
    public static final class Ring {
        public final LinkedHashSet<String> members = new LinkedHashSet<>();
        public String pt;
    }

    public final String name;
    /** true/false, wenn bekannt; null bei leerem Thesaurus. */
    public Boolean caseSensitive;
    private final Map<String, Term> terms = new LinkedHashMap<>();
    private final Set<Hier> hier = new LinkedHashSet<>();
    private final Set<List<String>> related = new LinkedHashSet<>();
    private final Map<String, Ring> rings = new HashMap<>();

    public ThesModel(String name) {
        this.name = name;
    }

    // ================================================================== Laden

    /**
     * Baut das Modell aus den Zeilen von CTX_USER_THES_PHRASES ({phrase, qualifier, scope note})
     * und dem Text von EXPORT_THESAURUS. Im Export stehen Beziehungen in beiden Richtungen;
     * Mengen verhindern Doppelungen.
     */
    public static ThesModel parse(String name, List<String[]> phrases, String dump) {
        return parse(name, phrases, dump, null);
    }

    /** Reservierte Wörter (Operatoren), die keine Begriffe sein dürfen. */
    private static final Set<String> RESERVED = new HashSet<>(Arrays.asList("SYN", "PT", "BT", "BTG", "BTP", "BTI", "NT", "NTG", "NTP", "NTI", "RT"));
    private static final Pattern LEVELED = Pattern.compile("^(NT|NTG|NTP|NTI)(\\d+)$");

    /**
     * Wie {@link #parse(String, List, String)}, versteht zusätzlich alles, was ctxload liest: USE/SEE/PT für den
     * Vorzugsbegriff, mehrzeilige Scope Notes (je Zeile ein SN), die gestufte Hierarchie (NT1, NT2 … unter einem
     * Top-Begriff, auch NTG/NTP/NTI) und ein vorangestelltes TT. Auffälligkeiten landen mit Zeilennummer in
     * {@code warnings} (darf null sein).
     */
    public static ThesModel parse(String name, List<String[]> phrases, String dump, List<String> warnings) {
        ThesModel m = new ThesModel(name);
        Set<String> viewNotes = new HashSet<>();
        for (String[] p : phrases) {
            String key = p[1] == null || p[1].isEmpty() ? p[0] : p[0] + " (" + p[1] + ")";
            Term t = m.ensure(key);
            t.phrase = p[0];
            t.qualifier = p[1];
            t.scopeNote = p[2];
            if (p[2] != null) viewNotes.add(key);
        }
        Map<String, String> parent = new HashMap<>();
        Map<String, String> use = new HashMap<>();
        Term cur = null;
        List<String> levels = new ArrayList<>();
        boolean skipping = false;
        int lineNo = 0;
        if (dump != null) {
            for (String raw : dump.split("\n")) {
                lineNo++;
                String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
                if (line.trim().isEmpty()) continue;
                if (!Character.isWhitespace(line.charAt(0))) {
                    String phrase = line.trim();
                    if (phrase.matches("TT\\s+.+")) phrase = phrase.substring(2).trim();
                    phrase = phrase.replaceAll("\\s+", " ");
                    checkEntry(warnings, lineNo, phrase);
                    if (RESERVED.contains(phrase.toUpperCase(Locale.ROOT))) {
                        if (warnings != null) warnings.add("Zeile " + lineNo + ": „" + phrase + "“ ist ein reserviertes Wort und kein gültiger Begriff – samt Beziehungen übersprungen");
                        cur = null;
                        skipping = true;
                        continue;
                    }
                    skipping = false;
                    cur = m.ensure(phrase);
                    cur.dumpLines.add(line);
                    levels.clear();
                    levels.add(cur.key);
                    continue;
                }
                if (cur == null) {
                    if (warnings != null && !skipping) warnings.add("Zeile " + lineNo + ": Beziehung ohne Begriff davor – übersprungen");
                    continue;
                }
                cur.dumpLines.add(line);
                String s = line.trim();
                int sp = s.indexOf(' ');
                if (sp < 0) sp = s.indexOf('\t');
                String kw = sp < 0 ? s : s.substring(0, sp);
                String val = sp < 0 ? "" : s.substring(sp).trim().replaceAll("\\s+", " ");
                if (kw.endsWith(":") && kw.length() > 1) {
                    if (!val.isEmpty()) {
                        checkEntry(warnings, lineNo, val);
                        m.addTranslation(cur.key, kw.substring(0, kw.length() - 1).toUpperCase(Locale.ROOT), val);
                    }
                    continue;
                }
                String k = kw.toUpperCase(Locale.ROOT);
                if ("SN".equals(k)) {
                    if (viewNotes.contains(cur.key) || val.isEmpty()) continue;
                    cur.scopeNote = cur.scopeNote == null ? val : cur.scopeNote + " " + val;
                    continue;
                }
                if (val.isEmpty()) {
                    if (warnings != null) warnings.add("Zeile " + lineNo + ": " + kw + " ohne Begriff – übersprungen");
                    continue;
                }
                Matcher lv = LEVELED.matcher(k);
                if (!(lv.matches() || isKeyword(k))) {
                    if (warnings != null) warnings.add("Zeile " + lineNo + ": unbekanntes Schlüsselwort „" + kw + "“ – übersprungen");
                    continue;
                }
                checkEntry(warnings, lineNo, val);
                if (val.equals(cur.key) && !lv.matches()) {
                    if (warnings != null) warnings.add("Zeile " + lineNo + ": " + cur.key + " " + k + " verweist auf sich selbst – übersprungen");
                    continue;
                }
                if (lv.matches()) {
                    // gestufte Hierarchie: NTn hängt unter dem letzten Begriff der Stufe n-1
                    int level = Integer.parseInt(lv.group(2));
                    String kind = lv.group(1).substring(2);
                    String up = level >= 1 && level - 1 < levels.size() ? levels.get(level - 1) : null;
                    if (up == null) {
                        if (warnings != null) warnings.add("Zeile " + lineNo + ": " + kw + " ohne Stufe " + (level - 1) + " davor – unter " + cur.key + " eingehängt");
                        up = cur.key;
                        level = levels.size();
                    }
                    m.ensure(val);
                    if (!val.equals(up)) m.hier.add(new Hier(up, val, kind));
                    while (levels.size() > level) levels.remove(levels.size() - 1);
                    levels.add(val);
                } else if (kindOf(k) != null) {
                    String kind = kindOf(k);
                    m.ensure(val);
                    if (k.startsWith("BT")) m.hier.add(new Hier(val, cur.key, kind));
                    else m.hier.add(new Hier(cur.key, val, kind));
                } else if ("RT".equals(k)) {
                    m.ensure(val);
                    m.related.add(pair(cur.key, val));
                } else if ("UF".equals(k) || "SYN".equals(k)) {
                    m.ensure(val);
                    union(parent, cur.key, val);
                } else {
                    // USE, SEE, PT: val ist der Vorzugsbegriff des Rings
                    m.ensure(val);
                    union(parent, cur.key, val);
                    String before = use.put(cur.key, val);
                    if (before != null && !before.equals(val) && warnings != null) {
                        warnings.add("Zeile " + lineNo + ": " + cur.key + " hat zwei Vorzugsbegriffe (" + before + ", " + val + ") – " + val + " gilt");
                    }
                }
            }
        }
        // Synonymringe aus der Union-Find-Struktur
        Map<String, Ring> byRoot = new HashMap<>();
        for (String k : new ArrayList<>(parent.keySet())) {
            String r = find(parent, k);
            Ring ring = byRoot.computeIfAbsent(r, x -> new Ring());
            ring.members.add(k);
            m.rings.put(k, ring);
        }
        for (Map.Entry<String, String> e : use.entrySet()) {
            Ring r = m.rings.get(e.getKey());
            if (r == null) continue;
            if (r.pt != null && !r.pt.equals(e.getValue()) && warnings != null) {
                warnings.add("Synonymring mit " + String.join(", ", r.members) + " hat mehrere Vorzugsbegriffe (" + r.pt + ", "
                        + e.getValue() + ") – Oracle erlaubt einen; " + e.getValue() + " gilt");
            }
            r.pt = e.getValue();
        }
        if (warnings != null) {
            for (Term t : m.terms.values()) {
                if (t.scopeNote != null && t.scopeNote.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 2000) {
                    warnings.add("Scope Note von " + t.key + " ist länger als 2000 Byte – wird gekürzt");
                }
            }
        }
        return m;
    }

    private static boolean isKeyword(String k) {
        return kindOf(k) != null || "RT".equals(k) || "UF".equals(k) || "SYN".equals(k) || "USE".equals(k) || "SEE".equals(k) || "PT".equals(k);
    }

    private static void checkEntry(List<String> warnings, int line, String entry) {
        if (warnings == null) return;
        if (entry.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 255) {
            warnings.add("Zeile " + line + ": Eintrag länger als 255 Byte");
        }
    }

    /**
     * Kopie mit Schreibweise wie in einem Thesaurus ohne Groß-/Kleinschreibung: alle Begriffe und Übersetzungen
     * in Großbuchstaben; Begriffe, die dadurch zusammenfallen, werden zusammengeführt.
     */
    /**
     * Großschreibung Zeichen für Zeichen – „ß“ bleibt „ß“ (String.toUpperCase machte „SS“ daraus, Oracle nicht).
     */
    public static String upper(String s) {
        if (s == null) return null;
        char[] c = s.toCharArray();
        for (int i = 0; i < c.length; i++) c[i] = Character.toUpperCase(c[i]);
        return new String(c);
    }

    public ThesModel upperCaseCopy() {
        ThesModel u = new ThesModel(name);
        u.caseSensitive = Boolean.FALSE;
        for (Term t : terms.values()) {
            Term n = u.ensure(upper(t.key));
            if (n.scopeNote == null) n.scopeNote = t.scopeNote;
            for (Map.Entry<String, List<String>> e : t.translations.entrySet()) {
                for (String x : e.getValue()) u.addTranslation(n.key, e.getKey(), upper(x));
            }
        }
        for (Hier h : hier) {
            String b = upper(h.broader), nn = upper(h.narrower);
            if (!b.equals(nn)) u.hier.add(new Hier(b, nn, h.kind));
        }
        for (List<String> p : related) {
            String a = upper(p.get(0)), b = upper(p.get(1));
            if (!a.equals(b)) u.related.add(pair(a, b));
        }
        for (Ring r : identityRings()) {
            List<String> mem = new ArrayList<>();
            for (String x : r.members) mem.add(upper(x));
            for (int i = 1; i < mem.size(); i++) if (!mem.get(0).equals(mem.get(i))) u.addSynonym(mem.get(0), mem.get(i));
            if (r.pt != null && u.rings.get(upper(r.pt)) != null) u.setPreferred(upper(r.pt));
        }
        return u;
    }

    private static String find(Map<String, String> parent, String k) {
        String p = parent.get(k);
        if (p == null) { parent.put(k, k); return k; }
        if (p.equals(k)) return k;
        String r = find(parent, p);
        parent.put(k, r);
        return r;
    }

    private static void union(Map<String, String> parent, String a, String b) {
        String ra = find(parent, a), rb = find(parent, b);
        if (!ra.equals(rb)) parent.put(ra, rb);
    }

    /** BT → "", BTG → "G" …; null wenn kein Hierarchie-Schlüsselwort. */
    public static String kindOf(String rel) {
        if (rel == null || rel.length() < 2) return null;
        String r = rel.toUpperCase(Locale.ROOT);
        if (!r.startsWith("BT") && !r.startsWith("NT")) return null;
        String k = r.substring(2);
        for (String x : KINDS) if (x.equals(k)) return k;
        return null;
    }

    private static List<String> pair(String a, String b) {
        return a.compareTo(b) <= 0 ? Arrays.asList(a, b) : Arrays.asList(b, a);
    }

    // ================================================================== Kopie

    public ThesModel copy() {
        ThesModel m = new ThesModel(name);
        m.caseSensitive = caseSensitive;
        for (Term t : terms.values()) m.terms.put(t.key, t.copy());
        m.hier.addAll(hier);
        m.related.addAll(related);
        Map<Ring, Ring> map = new IdentityHashMap<>();
        for (Map.Entry<String, Ring> e : rings.entrySet()) {
            Ring c = map.get(e.getValue());
            if (c == null) {
                c = new Ring();
                c.members.addAll(e.getValue().members);
                c.pt = e.getValue().pt;
                map.put(e.getValue(), c);
            }
            m.rings.put(e.getKey(), c);
        }
        return m;
    }

    // ================================================================== Abfragen

    public int size() { return terms.size(); }

    public boolean has(String key) { return key != null && terms.containsKey(key); }

    public Term term(String key) { return terms.get(key); }

    /**
     * Schreibweise, wie Oracle den Begriff speichert: ohne Groß-/Kleinschreibung in Großbuchstaben.
     * Ist die Einstellung unbekannt (leerer Thesaurus), bleibt die Eingabe unverändert.
     */
    public String normalize(String text) {
        if (text == null) return null;
        String t = text.trim().replaceAll("\\s+", " ");
        return Boolean.FALSE.equals(caseSensitive) ? upper(t) : t;
    }

    /** Sucht einen Begriff; ohne Groß-/Kleinschreibung auch über die Großschreibung. */
    public String resolve(String text) {
        if (text == null) return null;
        String t = text.trim().replaceAll("\\s+", " ");
        if (terms.containsKey(t)) return t;
        if (!Boolean.TRUE.equals(caseSensitive)) {
            String u = upper(t);
            if (terms.containsKey(u)) return u;
        }
        return null;
    }

    public List<String> sortedKeys() {
        List<String> l = new ArrayList<>(terms.keySet());
        l.sort(order());
        return l;
    }

    public static Comparator<String> order() {
        Collator c = Collator.getInstance(Locale.GERMAN);
        c.setStrength(Collator.SECONDARY);
        return (a, b) -> {
            int r = c.compare(a, b);
            return r != 0 ? r : a.compareTo(b);
        };
    }

    public List<Hier> broader(String key) {
        List<Hier> l = new ArrayList<>();
        for (Hier h : hier) if (h.narrower.equals(key)) l.add(h);
        return l;
    }

    public List<Hier> narrower(String key) {
        List<Hier> l = new ArrayList<>();
        for (Hier h : hier) if (h.broader.equals(key)) l.add(h);
        l.sort((a, b) -> order().compare(a.narrower, b.narrower));
        return l;
    }

    public List<String> related(String key) {
        List<String> l = new ArrayList<>();
        for (List<String> p : related) {
            if (p.get(0).equals(key)) l.add(p.get(1));
            else if (p.get(1).equals(key)) l.add(p.get(0));
        }
        l.sort(order());
        return l;
    }

    public Ring ring(String key) { return rings.get(key); }

    public boolean hasHier(String broader, String narrower, String kind) {
        return hier.contains(new Hier(broader, narrower, kind));
    }

    public boolean hasRelated(String a, String b) { return related.contains(pair(a, b)); }

    public boolean sameRing(String a, String b) {
        Ring r = rings.get(a);
        return r != null && r == rings.get(b);
    }

    /** Alle Hierarchie-Kanten (nur lesen). */
    public Collection<Hier> allHier() { return Collections.unmodifiableSet(hier); }

    /** Alle RT-Paare, je Paar einmal (nur lesen). */
    public Collection<List<String>> allRelated() { return Collections.unmodifiableSet(related); }

    /** Alle Synonymringe, je Ring einmal. */
    public Collection<Ring> allRings() { return identityRings(); }

    public int hierCount() { return hier.size(); }

    public int relatedCount() { return related.size(); }

    public int ringCount() { return new HashSet<>(identityRings()).size(); }

    private Collection<Ring> identityRings() {
        Set<Ring> s = Collections.newSetFromMap(new IdentityHashMap<>());
        s.addAll(rings.values());
        return s;
    }

    public int translationCount() {
        int n = 0;
        for (Term t : terms.values()) for (List<String> l : t.translations.values()) n += l.size();
        return n;
    }

    /** Begriffe ohne Oberbegriff, die Unterbegriffe haben – die Wurzeln der Hierarchie. */
    public List<String> roots() {
        Set<String> hasBroader = new HashSet<>(), hasNarrower = new HashSet<>();
        for (Hier h : hier) { hasBroader.add(h.narrower); hasNarrower.add(h.broader); }
        List<String> l = new ArrayList<>();
        for (String k : terms.keySet()) if (hasNarrower.contains(k) && !hasBroader.contains(k)) l.add(k);
        l.sort(order());
        return l;
    }

    /** Begriffe ganz ohne Ober- oder Unterbegriff. */
    public List<String> outsideHierarchy() {
        Set<String> inHier = new HashSet<>();
        for (Hier h : hier) { inHier.add(h.narrower); inHier.add(h.broader); }
        List<String> l = new ArrayList<>();
        for (String k : terms.keySet()) if (!inHier.contains(k)) l.add(k);
        l.sort(order());
        return l;
    }

    // ================================================================== Änderungen (für den Entwurf)

    public Term ensure(String key) {
        Term t = terms.get(key);
        if (t == null) {
            t = new Term(key);
            terms.put(key, t);
        }
        return t;
    }

    /** Entfernt einen Begriff samt aller Beziehungen (wie DROP_PHRASE). */
    public void dropTerm(String key) {
        terms.remove(key);
        hier.removeIf(h -> h.broader.equals(key) || h.narrower.equals(key));
        related.removeIf(p -> p.contains(key));
        leaveRing(key);
    }

    public void addHier(String broader, String narrower, String kind) {
        ensure(broader);
        ensure(narrower);
        hier.add(new Hier(broader, narrower, kind));
    }

    public void removeHier(String broader, String narrower, String kind) {
        hier.remove(new Hier(broader, narrower, kind));
    }

    public void addRelated(String a, String b) {
        ensure(a);
        ensure(b);
        related.add(pair(a, b));
    }

    public void removeRelated(String a, String b) {
        related.remove(pair(a, b));
    }

    /** Alle RT-Beziehungen eines Begriffs entfernen (DROP_RELATION ohne Zielbegriff). */
    public void removeAllRelated(String a) {
        related.removeIf(p -> p.contains(a));
    }

    /** Verbindet die Synonymringe beider Begriffe (CREATE_RELATION … SYN). */
    public void addSynonym(String a, String b) {
        ensure(a);
        ensure(b);
        Ring ra = rings.get(a), rb = rings.get(b);
        if (ra != null && ra == rb) return;
        Ring r;
        if (ra == null && rb == null) {
            r = new Ring();
        } else if (ra == null) {
            r = rb;
        } else if (rb == null) {
            r = ra;
        } else {
            r = ra;
            if (r.pt == null) r.pt = rb.pt;
            for (String m : rb.members) rings.put(m, r);
            r.members.addAll(rb.members);
        }
        r.members.add(a);
        r.members.add(b);
        rings.put(a, r);
        rings.put(b, r);
    }

    /** Begriff verlässt seinen Synonymring (DROP_RELATION … SYN); Ringe mit einem Begriff lösen sich auf. */
    public void leaveRing(String key) {
        Ring r = rings.remove(key);
        if (r == null) return;
        r.members.remove(key);
        if (key.equals(r.pt)) r.pt = null;
        if (r.members.size() < 2) {
            for (String m : r.members) rings.remove(m);
            r.members.clear();
        }
    }

    public void setPreferred(String key) {
        Ring r = rings.get(key);
        if (r != null) r.pt = key;
    }

    public void clearPreferred(String key) {
        Ring r = rings.get(key);
        if (r != null) r.pt = null;
    }

    public void addTranslation(String key, String language, String text) {
        List<String> l = ensure(key).translations.computeIfAbsent(language, x -> new ArrayList<>());
        if (!l.contains(text)) l.add(text);
    }

    public void removeTranslation(String key, String language, String text) {
        Term t = terms.get(key);
        if (t == null) return;
        List<String> l = t.translations.get(language);
        if (l == null) return;
        if (text == null) l.clear(); else l.remove(text);
        if (l.isEmpty()) t.translations.remove(language);
    }

    public void setScopeNote(String key, String text) {
        ensure(key).scopeNote = text;
    }

    // ================================================================== Begriffskarte

    /** Eine Zeile der Begriffskarte: Beziehungscode, Zielbegriff (bzw. Übersetzung), ggf. Sprache. */
    public static final class Row {
        public final String code;
        public final String target;
        public final String language;

        public Row(String code, String target, String language) {
            this.code = code;
            this.target = target;
            this.language = language;
        }

        public boolean isTranslation() { return language != null; }

        @Override public boolean equals(Object o) {
            if (!(o instanceof Row)) return false;
            Row r = (Row) o;
            return code.equals(r.code) && target.equals(r.target) && Objects.equals(language, r.language);
        }

        @Override public int hashCode() { return Objects.hash(code, target, language); }
    }

    /** Alle Beziehungen eines Begriffs in fester Reihenfolge: PT, SYN, BT*, NT*, RT, Übersetzungen. */
    public List<Row> rows(String key) {
        List<Row> l = new ArrayList<>();
        if (!terms.containsKey(key)) return l;
        Ring r = rings.get(key);
        if (r != null) {
            if (r.pt != null) l.add(new Row("PT", r.pt, null));
            List<String> syn = new ArrayList<>(r.members);
            syn.remove(key);
            syn.sort(order());
            for (String s : syn) l.add(new Row("SYN", s, null));
        }
        for (String k : KINDS) for (Hier h : broader(key)) if (h.kind.equals(k)) l.add(new Row("BT" + k, h.broader, null));
        for (String k : KINDS) for (Hier h : narrower(key)) if (h.kind.equals(k)) l.add(new Row("NT" + k, h.narrower, null));
        for (String s : related(key)) l.add(new Row("RT", s, null));
        for (Map.Entry<String, List<String>> e : terms.get(key).translations.entrySet()) {
            for (String s : e.getValue()) l.add(new Row("TR", s, e.getKey()));
        }
        return l;
    }

    /** Deutsche Bedeutung eines Beziehungscodes. */
    public static String meaning(String code) {
        switch (code) {
            case "PT": return "Vorzugsbegriff";
            case "SYN": return "Synonym";
            case "BT": return "Oberbegriff";
            case "BTG": return "Oberbegriff (generisch)";
            case "BTP": return "Oberbegriff (Ganzes zum Teil)";
            case "BTI": return "Oberbegriff (Klasse der Instanz)";
            case "NT": return "Unterbegriff";
            case "NTG": return "Unterbegriff (generisch)";
            case "NTP": return "Unterbegriff (Teil)";
            case "NTI": return "Unterbegriff (Instanz)";
            case "RT": return "Verwandter Begriff";
            case "TR": return "Übersetzung";
            default: return code;
        }
    }
}
