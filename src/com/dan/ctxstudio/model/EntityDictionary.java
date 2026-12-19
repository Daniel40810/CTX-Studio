package com.dan.ctxstudio.model;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Benutzer-Wörterbuch einer Extraktions-Policy. Oracle lässt es nicht wieder auslesen, kennt nur eins je Policy
 * und ersetzt es nur über Löschen und neu Importieren – das Studio hält deshalb eine Kopie
 * ({@code ~/.ctxstudio/woerterbuch/SCHEMA.POLICY.xml}). Mehrere Typen für denselben Begriff stehen als eigene
 * Einträge.
 * <p>
 * Import-Falle (an der DB vermessen, 21.3): IMPORT_DICTIONARY liest den CLOB in Stücken zu {@value #IMPORT_PIECE}
 * Zeichen und rückt danach um die Byte-Länge des Stücks plus eins vor. Hinter jedem Stück fällt also mindestens ein
 * Zeichen weg (bei Umlauten eins mehr je Zusatzbyte) – trifft das einen Eintrag, kommt DRG-13710 oder ein
 * verstümmelter Begriff/Typ. {@link #importParts()} baut deshalb reines ASCII (alles andere als {@code &#nnn;}) und
 * legt an jede Bruchstelle Leerzeichen.
 */
public final class EntityDictionary {

    public static final class Entry {
        public String value;
        public String type;

        public Entry(String value, String type) {
            this.value = value;
            this.type = type;
        }
    }

    /** Stückgröße, in der IMPORT_DICTIONARY den CLOB liest; danach wird ein Zeichen übersprungen. */
    public static final int IMPORT_PIECE = 270;

    public final List<Entry> entries = new ArrayList<>();
    /** Zeitpunkt des letzten Imports nach Oracle (aus der Kopie), oder null. */
    public String importedAt;

    public EntityDictionary copy() {
        EntityDictionary d = new EntityDictionary();
        for (Entry e : entries) d.entries.add(new Entry(e.value, e.type));
        d.importedAt = importedAt;
        return d;
    }

    public boolean sameEntries(EntityDictionary o) {
        if (o == null || o.entries.size() != entries.size()) return false;
        for (int i = 0; i < entries.size(); i++) {
            Entry a = entries.get(i), b = o.entries.get(i);
            if (!Objects.equals(a.value, b.value) || !Objects.equals(a.type, b.type)) return false;
        }
        return true;
    }

    /** XML im Format von IMPORT_DICTIONARY (ohne language-Attribut, je Typ ein Eintrag). */
    public String toXml() {
        StringBuilder b = new StringBuilder("<dictionary>\n  <entities>\n");
        for (Entry e : entries) {
            b.append("    <entity><value>").append(EntityRule.esc(e.value.trim())).append("</value><type>").append(EntityRule.esc(e.type.trim()))
                    .append("</type></entity>\n");
        }
        return b.append("  </entities>\n</dictionary>\n").toString();
    }

    /** Ein Eintrag als Import-XML in reinem ASCII. */
    public static String entityXml(Entry e) {
        return "<entity><value>" + escAscii(e.value == null ? "" : e.value.trim()) + "</value><type>" + escAscii(e.type == null ? "" : e.type.trim())
                + "</type></entity>";
    }

    /** XML-Text in reinem ASCII: &amp; &lt; &gt; benannt, alles außerhalb von 32–126 als {@code &#nnn;}. */
    public static String escAscii(String s) {
        StringBuilder b = new StringBuilder(s.length() + 8);
        s.codePoints().forEach(cp -> {
            if (cp == '&') b.append("&amp;");
            else if (cp == '<') b.append("&lt;");
            else if (cp == '>') b.append("&gt;");
            else if (cp < 32 || cp > 126) b.append("&#").append(cp).append(';');
            else b.append((char) cp);
        });
        return b.toString();
    }

    /**
     * Bausteine des Import-CLOBs in Reihenfolge; reine Leerzeichen-Bausteine sind Füllungen bis zur nächsten
     * Bruchstelle samt dem Zeichen, das Oracle dort überliest. Kein anderer Baustein überquert eine Bruchstelle.
     */
    public List<String> importParts() {
        List<String> tokens = new ArrayList<>();
        tokens.add("<dictionary><entities>");
        for (Entry e : entries) tokens.add(entityXml(e));
        tokens.add("</entities></dictionary>");
        List<String> parts = new ArrayList<>();
        int len = 0, pieceStart = 0;
        for (String t : tokens) {
            if (t.length() > IMPORT_PIECE) throw new IllegalStateException("Eintrag länger als " + IMPORT_PIECE + " Zeichen: " + t);
            if (len + t.length() > pieceStart + IMPORT_PIECE) {
                int pad = pieceStart + IMPORT_PIECE - len + 1;
                parts.add(spaces(pad));
                len += pad;
                pieceStart = len;
            }
            parts.add(t);
            len += t.length();
        }
        return parts;
    }

    /** Der CLOB für IMPORT_DICTIONARY (siehe {@link #importParts()}). */
    public String toImportXml() {
        StringBuilder b = new StringBuilder();
        for (String p : importParts()) b.append(p);
        return b.toString();
    }

    private static String spaces(int n) {
        char[] c = new char[n];
        Arrays.fill(c, ' ');
        return new String(c);
    }

    public Set<String> types() {
        Set<String> s = new TreeSet<>();
        for (Entry e : entries) if (e.type != null && !e.type.trim().isEmpty()) s.add(e.type.trim().toLowerCase(Locale.ROOT));
        return s;
    }

    public List<String> problems() {
        List<String> p = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int n = 0;
        for (Entry e : entries) {
            n++;
            if (e.value == null || e.value.trim().isEmpty()) p.add("Eintrag " + n + ": Begriff fehlt");
            if (e.type == null || e.type.trim().isEmpty()) p.add("Eintrag " + n + ": Typ fehlt");
            else if (!e.type.trim().matches("[\\p{L}0-9_]+")) p.add("Eintrag " + n + ": Typ nur aus Buchstaben, Ziffern und _");
            else if (e.type.trim().getBytes(StandardCharsets.UTF_8).length > 30) p.add("Eintrag " + n + ": Typ länger als 30 Byte");
            if (e.value != null && e.value.trim().getBytes(StandardCharsets.UTF_8).length > 512) p.add("Eintrag " + n + ": Begriff länger als 512 Byte");
            else if (e.value != null && e.type != null && entityXml(e).length() > IMPORT_PIECE) {
                p.add("Eintrag " + n + ": zu lang für den Import (" + entityXml(e).length() + " Zeichen XML, höchstens " + IMPORT_PIECE + ")");
            }
            if (e.value != null && e.type != null && !seen.add(e.value.trim() + "\u0001" + e.type.trim().toLowerCase(Locale.ROOT))) {
                p.add("Eintrag " + n + ": „" + e.value.trim() + " → " + e.type.trim() + "“ steht doppelt");
            }
        }
        return p;
    }

    // -------------------------------------------------------------- Einlesen

    /**
     * Liest Oracle-XML (auch mit mehreren {@code <type>} je Eintrag – wird aufgeteilt) oder Textzeilen
     * „Begriff;Typ“, „Begriff→Typ“ bzw. tab-getrennt. Leere Zeilen und # Kommentare werden übergangen.
     */
    public static EntityDictionary parse(String text, List<String> warnings) throws Exception {
        String t = text == null ? "" : text.trim();
        if (t.startsWith("\uFEFF")) t = t.substring(1);
        EntityDictionary d = new EntityDictionary();
        if (t.startsWith("<")) {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setExpandEntityReferences(false);
            org.w3c.dom.Document doc = f.newDocumentBuilder().parse(new InputSource(new StringReader(t)));
            NodeList nl = doc.getElementsByTagName("entity");
            for (int i = 0; i < nl.getLength(); i++) {
                Element e = (Element) nl.item(i);
                NodeList v = e.getElementsByTagName("value");
                NodeList ty = e.getElementsByTagName("type");
                String value = v.getLength() == 0 ? "" : v.item(0).getTextContent().trim();
                if (ty.getLength() == 0) warnings.add("Eintrag „" + value + "“ ohne Typ übergangen");
                for (int k = 0; k < ty.getLength(); k++) d.entries.add(new Entry(value, ty.item(k).getTextContent().trim()));
            }
            Matcher m = Pattern.compile("ctxstudio: importiert (.+?) -->").matcher(t);
            if (m.find()) d.importedAt = m.group(1).trim();
            return d;
        }
        int n = 0;
        for (String line : t.split("\\r?\\n")) {
            n++;
            String l = line.trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            String[] f = l.contains("\t") ? l.split("\t", 2) : l.contains(";") ? l.split(";", 2) : l.contains("→") ? l.split("→", 2) : l.split("->", 2);
            if (f.length < 2 || f[0].trim().isEmpty() || f[1].trim().isEmpty()) {
                warnings.add("Zeile " + n + " übergangen (erwartet „Begriff;Typ“): " + l);
                continue;
            }
            d.entries.add(new Entry(f[0].trim(), f[1].trim()));
        }
        return d;
    }

    // -------------------------------------------------------------- Kopie im Studio

    public static File file(String schema, String policy) {
        return new File(System.getProperty("user.home"), ".ctxstudio/woerterbuch/" + (schema == null ? "" : schema.toUpperCase(Locale.ROOT) + ".")
                + policy + ".xml");
    }

    /** Kopie lesen, oder null, wenn das Studio keine hat. */
    public static EntityDictionary load(File f) throws Exception {
        if (!f.isFile()) return null;
        byte[] b = java.nio.file.Files.readAllBytes(f.toPath());
        return parse(new String(b, StandardCharsets.UTF_8), new ArrayList<>());
    }

    public void save(File f) throws IOException {
        File dir = f.getAbsoluteFile().getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Ordner " + dir + " lässt sich nicht anlegen");
        String xml = toXml();
        if (importedAt != null) xml = "<!-- ctxstudio: importiert " + importedAt + " -->\n" + xml;
        try (Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
            w.write(xml);
        }
    }
}
