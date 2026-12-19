package com.dan.ctxstudio.modules.docs;

import com.dan.ctxstudio.ui.FTheme;
import java.awt.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Gemeinsame Bausteine der Dokument-Ansichten: dunkle Text- und HTML-Flächen, HTML-Gerüst, Escaping. */
final class DocView {

    static final Color BG = new Color(0x0B0F14);
    /** Größere Dokumente werden für die Anzeige gekürzt (Swing-Textkomponenten werden sonst zäh). */
    static final int MAX_CHARS = 2_000_000;
    /** HTML wird nur bis zu dieser Größe gerendert, darüber als Quelltext. */
    static final int MAX_RENDER = 600_000;

    private DocView() { }

    static JTextArea textArea(boolean mono) {
        JTextArea a = new JTextArea();
        a.setEditable(false);
        a.setLineWrap(true);
        a.setWrapStyleWord(true);
        a.setBackground(BG);
        a.setForeground(FTheme.TEXT);
        a.setCaretColor(FTheme.TEAL_LIGHT);
        a.setSelectionColor(FTheme.alpha(FTheme.MAGENTA, 170));
        a.setSelectedTextColor(Color.WHITE);
        a.setFont(mono ? FTheme.FONT_MONO : FTheme.FONT.deriveFont(13.5f));
        a.setBorder(new EmptyBorder(10, 12, 10, 12));
        return a;
    }

    static JEditorPane htmlPane() {
        JEditorPane p = new JEditorPane();
        p.setContentType("text/html");
        p.setEditable(false);
        p.setBackground(BG);
        p.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        return p;
    }

    static String html(String body) {
        return "<html><head><style>"
                + "body{font-family:Segoe UI,sans-serif;font-size:12px;color:#E6EEF5;background:#0B0F14;margin:10px}"
                + ".hit{background:#00B5AD;color:#0B0F14;font-weight:bold}"
                + ".dim{color:#8A9AAA}.err{color:#E04058}.ok{color:#2ECC8F}.warn{color:#F0A030}.mag{color:#FF6FAE}"
                + "td{padding:2px 8px 2px 0;vertical-align:top;font-size:11px}"
                + "td.k{color:#8A9AAA;white-space:nowrap}"
                + "div.k{color:#8A9AAA;font-size:9px;margin-top:6px}div.v{font-size:11px}div.v2{font-size:11px;margin-top:1px}"
                + "h3{font-size:12px;color:#4FE0D8;margin:10px 0 4px 0}"
                + "code{font-family:Consolas,monospace;font-size:11px;color:#F0C674}"
                + "</style></head><body>" + body + "</body></html>";
    }

    /** Fremdes HTML (Filter-Ausgabe) auf weißem „Papier“, damit dessen eigene Farben lesbar bleiben. */
    static String paper(String html) {
        return "<html><head><style>body{font-family:Segoe UI,sans-serif;font-size:12px;color:#1A1A1A;background:#FFFFFF;margin:14px}"
                + "</style></head><body>" + bodyOf(html) + "</body></html>";
    }

    /**
     * Nur der Inhalt von {@code <body>} – den Kopf (XHTML-Doctype, Meta, CSS mit position:absolute)
     * der Filter-Ausgabe kann der Swing-HTML-Leser nicht darstellen.
     */
    static String bodyOf(String s) {
        String lower = s.toLowerCase();
        int b = lower.indexOf("<body");
        if (b < 0) return s;
        String body = s.substring(lower.indexOf('>', b) + 1);
        int end = body.toLowerCase().lastIndexOf("</body");
        return end > 0 ? body.substring(0, end) : body;
    }

    /** FlowLayout, das bei schmaler Breite in die nächste Zeile umbricht (und die Höhe dafür meldet). */
    static final class WrapLayout extends FlowLayout {
        WrapLayout(int align, int hgap, int vgap) {
            super(align, hgap, vgap);
        }

        @Override public Dimension preferredLayoutSize(Container target) { return size(target, true); }

        @Override public Dimension minimumLayoutSize(Container target) {
            Dimension d = size(target, false);
            d.width -= getHgap() + 1;
            return d;
        }

        private Dimension size(Container target, boolean preferred) {
            synchronized (target.getTreeLock()) {
                int targetWidth = target.getSize().width;
                Container c = target;
                while (c.getSize().width == 0 && c.getParent() != null) c = c.getParent();
                targetWidth = c.getSize().width;
                if (targetWidth == 0) targetWidth = Integer.MAX_VALUE;
                Insets in = target.getInsets();
                int maxWidth = targetWidth - (in.left + in.right + getHgap() * 2);
                Dimension dim = new Dimension(0, 0);
                int rowWidth = 0, rowHeight = 0;
                for (Component m : target.getComponents()) {
                    if (!m.isVisible()) continue;
                    Dimension d = preferred ? m.getPreferredSize() : m.getMinimumSize();
                    if (rowWidth + d.width > maxWidth) {
                        dim.width = Math.max(dim.width, rowWidth);
                        dim.height += rowHeight + getVgap();
                        rowWidth = 0;
                        rowHeight = 0;
                    }
                    if (rowWidth != 0) rowWidth += getHgap();
                    rowWidth += d.width;
                    rowHeight = Math.max(rowHeight, d.height);
                }
                dim.width = Math.max(dim.width, rowWidth);
                dim.height += rowHeight;
                dim.width += in.left + in.right + getHgap() * 2;
                dim.height += in.top + in.bottom + getVgap() * 2;
                return dim;
            }
        }
    }

    static String message(String text) {
        return html("<p class='dim'>" + esc(text) + "</p>");
    }

    static String error(String text) {
        return html("<p class='err'>" + esc(text) + "</p>");
    }

    static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    static String collapse(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }

    /** Text für die Anzeige: Zeilenenden vereinheitlichen, Steuerzeichen entfernen, ggf. kürzen. */
    static String display(String raw) {
        if (raw == null) return "";
        String t = raw.replace("\r\n", "\n").replace('\r', '\n');
        if (t.length() > MAX_CHARS) t = t.substring(0, MAX_CHARS) + "\n\n… gekürzt (" + String.format("%,d", raw.length()) + " Zeichen insgesamt)";
        return t;
    }

    /** Position im Rohtext (1-basiert, mit CRLF) → Position im Anzeigetext (0-basiert, nur LF). */
    static int displayOffset(String raw, long offset1) {
        int idx = (int) Math.max(0, Math.min(raw.length(), offset1 - 1));
        int crlf = 0;
        for (int i = raw.indexOf("\r\n"); i >= 0 && i < idx; i = raw.indexOf("\r\n", i + 2)) crlf++;
        return idx - crlf;
    }

    /** Kurze Meldung für Fehler aus Oracle Text (erste sinnvolle Zeile + DRG-Code). */
    static String shortError(Throwable t) {
        String m = t.getMessage() == null ? t.toString() : t.getMessage();
        StringBuilder b = new StringBuilder();
        for (String line : m.split("\n")) {
            String l = line.trim();
            if (l.isEmpty() || l.startsWith("ORA-06512")) continue;
            if (b.length() > 0) b.append(" · ");
            b.append(l);
            if (b.length() > 300) break;
        }
        return b.toString();
    }
}
