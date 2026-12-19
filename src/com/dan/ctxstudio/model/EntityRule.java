package com.dan.ctxstudio.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Eine Extraktionsregel von CTX_ENTITY im Format von 21c:
 * {@code <rule [language="…"]><expression>…</expression><type>…</type>[<comments>…</comments>]</rule>}.
 * Das Attribut {@code refid} gibt es seit 21c nicht mehr; der Treffer ist die erste Klammergruppe des Ausdrucks.
 * <p>
 * An der Datenbank geprüft: ADD_EXTRACT_RULE und COMPILE nehmen syntaktisch falsche Ausdrücke an; danach lässt
 * sich die Rule Engine der Policy nicht mehr laden (DRG-13735 mit der Regel-ID). Eine Regel ohne Klammergruppe
 * findet nie etwas. Muster greifen nur auf ganze Wörter und nicht über Satzgrenzen; Umlaute in Zeichenklassen
 * verschieben Treffer.
 */
public final class EntityRule {

    public int id;
    public String language = "all";
    public String expression = "";
    public String type = "";
    public String comments = "";
    /** Status aus CTX_USER_EXTRACT_RULES (compiled, not compiled, to be deleted) – null bei neuen Regeln. */
    public String status;

    public EntityRule copy() {
        EntityRule r = new EntityRule();
        r.id = id;
        r.language = language;
        r.expression = expression;
        r.type = type;
        r.comments = comments;
        r.status = status;
        return r;
    }

    public boolean sameContent(EntityRule o) {
        return o != null && id == o.id && eq(lang(), o.lang()) && eq(expression, o.expression) && eq(nz(type).toLowerCase(Locale.ROOT),
                nz(o.type).toLowerCase(Locale.ROOT)) && eq(nz(comments), nz(o.comments));
    }

    private static boolean eq(String a, String b) { return nz(a).equals(nz(b)); }

    private static String nz(String s) { return s == null ? "" : s; }

    public String lang() {
        return language == null || language.trim().isEmpty() ? "all" : language.trim().toLowerCase(Locale.ROOT);
    }

    // -------------------------------------------------------------- XML

    public String toXml() {
        StringBuilder b = new StringBuilder("<rule");
        if (!"all".equals(lang())) b.append(" language=\"").append(esc(lang())).append('"');
        b.append("><expression>").append(esc(expression)).append("</expression><type>").append(esc(nz(type).trim())).append("</type>");
        if (comments != null && !comments.trim().isEmpty()) b.append("<comments>").append(esc(comments.trim())).append("</comments>");
        return b.append("</rule>").toString();
    }

    /** Mehrzeilig für die Anzeige. */
    public String toPrettyXml() {
        StringBuilder b = new StringBuilder("<rule");
        if (!"all".equals(lang())) b.append(" language=\"").append(esc(lang())).append('"');
        b.append(">\n  <expression>").append(esc(expression)).append("</expression>\n  <type>").append(esc(nz(type).trim())).append("</type>\n");
        if (comments != null && !comments.trim().isEmpty()) b.append("  <comments>").append(esc(comments.trim())).append("</comments>\n");
        return b.append("</rule>").toString();
    }

    private static final Pattern RULE = Pattern.compile("(?s)^\\s*<rule(\\s+language\\s*=\\s*\"([^\"]*)\")?\\s*>(.*)</rule>\\s*$");

    /** Regel aus XML lesen (Rohansicht); ID bleibt unverändert. */
    public static EntityRule fromXml(String xml, int id) {
        Matcher m = RULE.matcher(xml == null ? "" : xml);
        if (!m.matches()) throw new IllegalArgumentException("Erwartet wird <rule …> … </rule>.");
        String body = m.group(3);
        EntityRule r = new EntityRule();
        r.id = id;
        r.language = m.group(2) == null ? "all" : unesc(m.group(2));
        String ex = tag(body, "expression");
        if (ex == null) throw new IllegalArgumentException("Das Tag <expression> fehlt.");
        r.expression = unesc(ex);
        String ty = tag(body, "type");
        if (ty == null) throw new IllegalArgumentException("Das Tag <type> fehlt (DRG-13727).");
        r.type = unesc(ty).trim();
        String c = tag(body, "comments");
        r.comments = c == null ? "" : unesc(c).trim();
        return r;
    }

    private static String tag(String body, String t) {
        Matcher m = Pattern.compile("(?s)<" + t + "(\\s[^>]*)?>(.*?)</" + t + ">").matcher(body);
        return m.find() ? m.group(2) : null;
    }

    public static String esc(String s) {
        return nz(s).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    static String unesc(String s) {
        return nz(s).replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&");
    }

    // -------------------------------------------------------------- Prüfung

    /** Fehler, mit denen die Regel nicht gespeichert wird. */
    public List<String> problems() {
        List<String> p = new ArrayList<>();
        if (id <= 0) p.add("Die Regel-ID muss größer als 0 sein (DRG-13701).");
        if (expression == null || expression.trim().isEmpty()) p.add("Der Ausdruck fehlt.");
        else {
            if (groups(expression) == 0) p.add("Keine Klammergruppe ( … ) – die Regel fände nie etwas.");
            String syntax = syntaxError(expression);
            if (syntax != null) p.add("Ausdruck fehlerhaft: " + syntax + " – würde die Policy lahmlegen (DRG-13735).");
        }
        if (type == null || type.trim().isEmpty()) p.add("Der Typ fehlt (DRG-13727).");
        else if (!type.trim().matches("[\\p{L}0-9_]+")) p.add("Typ nur aus Buchstaben, Ziffern und _.");
        return p;
    }

    /** Hinweise, die das Speichern nicht verhindern. */
    public List<String> warnings() {
        List<String> w = new ArrayList<>();
        if (expression != null) {
            if (Pattern.compile("\\[[^\\]]*[^\\x00-\\x7F][^\\]]*\\]").matcher(expression).find()) {
                w.add("Umlaute in [ … ] verschieben in 21c gelegentlich Treffer – (a|ä) oder ae ist sicherer.");
            }
            if (expression.contains("\\. ") || expression.contains("\\.\\s")) {
                w.add("Punkt mit Leerzeichen beendet oft den Satz – Regeln greifen nicht über Satzgrenzen.");
            }
        }
        if (type != null && !type.equals(type.toLowerCase(Locale.ROOT))) w.add("Oracle speichert Typen klein – „" + type.trim().toLowerCase(Locale.ROOT) + "“.");
        return w;
    }

    /** Zahl der Klammergruppen, die etwas einfangen (ohne \( und (?…). */
    public static int groups(String ex) {
        int n = 0;
        for (int i = 0; i < ex.length(); i++) {
            char c = ex.charAt(i);
            if (c == '\\') {
                // \c(typ): eingebetteter Typ, keine eigene Gruppe
                if (i + 2 < ex.length() && ex.charAt(i + 1) == 'c' && ex.charAt(i + 2) == '(') {
                    int close = ex.indexOf(')', i + 3);
                    if (close > 0) i = close;
                    continue;
                }
                i++;
                continue;
            }
            if (c == '[') {
                int j = i + 1;
                if (j < ex.length() && ex.charAt(j) == '^') j++;
                if (j < ex.length() && ex.charAt(j) == ']') j++;
                while (j < ex.length() && ex.charAt(j) != ']') j++;
                i = j;
                continue;
            }
            if (c == '(' && (i + 1 >= ex.length() || ex.charAt(i + 1) != '?')) n++;
        }
        return n;
    }

    /** Syntaxprüfung mit Java-Regex als Annäherung an POSIX (\c(typ) wird vorher ersetzt); null = in Ordnung. */
    public static String syntaxError(String ex) {
        String t = ex.replaceAll("\\\\c\\([^)]*\\)", "X");
        try {
            Pattern.compile(t);
            return null;
        } catch (PatternSyntaxException e) {
            return e.getDescription() + (e.getIndex() >= 0 ? " (Zeichen " + (e.getIndex() + 1) + ")" : "");
        }
    }
}
