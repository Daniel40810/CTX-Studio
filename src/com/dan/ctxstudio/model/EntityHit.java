package com.dan.ctxstudio.model;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Ein Treffer aus dem Ergebnis von CTX_ENTITY.EXTRACT. Geprüft: {@code offset} zählt Zeichen (0-basiert),
 * {@code length} aber Bytes (UTF-8) – markiert wird deshalb über die Länge des gefundenen Texts.
 */
public final class EntityHit {

    public final int offset;
    public final String text;
    public final String type;
    /** UserRule, UserDictionary, SuppliedRule, SuppliedDictionary. */
    public final String source;
    public final Integer ruleId;

    public EntityHit(int offset, String text, String type, String source, Integer ruleId) {
        this.offset = offset;
        this.text = text;
        this.type = type;
        this.source = source;
        this.ruleId = ruleId;
    }

    public int end() { return offset + text.length(); }

    public String sourceLabel() {
        switch (source == null ? "" : source) {
            case "UserRule": return ruleId == null ? "eigene Regel" : "Regel " + ruleId;
            case "UserDictionary": return "Wörterbuch";
            case "SuppliedRule": return "Oracle-Regel";
            case "SuppliedDictionary": return "Oracle-Wörterbuch";
            default: return source == null ? "" : source;
        }
    }

    public static List<EntityHit> parse(String xml) throws Exception {
        List<EntityHit> l = new ArrayList<>();
        if (xml == null || xml.trim().isEmpty()) return l;
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setExpandEntityReferences(false);
        org.w3c.dom.Document d = f.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        NodeList nl = d.getElementsByTagName("entity");
        for (int i = 0; i < nl.getLength(); i++) {
            Element e = (Element) nl.item(i);
            int off = parseInt(e.getAttribute("offset"), 0);
            String rid = e.getAttribute("ruleid");
            l.add(new EntityHit(off, child(e, "text"), child(e, "type"), e.getAttribute("source"), rid.isEmpty() ? null : parseInt(rid, 0)));
        }
        l.sort((a, b) -> a.offset != b.offset ? Integer.compare(a.offset, b.offset) : a.type.compareTo(b.type));
        return l;
    }

    private static int parseInt(String s, int dflt) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return dflt;
        }
    }

    private static String child(Element e, String tag) {
        NodeList nl = e.getElementsByTagName(tag);
        return nl.getLength() == 0 ? "" : nl.item(0).getTextContent();
    }
}
