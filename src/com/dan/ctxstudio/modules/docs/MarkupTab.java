package com.dan.ctxstudio.modules.docs;

import com.dan.ctxstudio.dal.CtxDocDao;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.text.*;
import javax.swing.text.html.HTML;

/**
 * Reiter „Markup“: CTX_DOC.MARKUP mit Sprung von Treffer zu Treffer. Die Treffer werden im gerenderten
 * Dokument über ihre {@code span.hit}-Elemente gefunden; der aktuelle wird zusätzlich hervorgehoben.
 */
final class MarkupTab extends DocTab {

    private final FButton prev = new FButton("‹", null, FButtonVariant.GHOST);
    private final FButton next = new FButton("›", null, FButtonVariant.GHOST);
    private final JLabel counter = FLabel.text("Treffer – / –");
    private final FCheckBox plain = new FCheckBox("Klartext");
    private final FCheckBox source = new FCheckBox("Quelltext");
    private final JLabel info = FLabel.dim("");
    private final JEditorPane pane = DocView.htmlPane();
    private final JTextArea raw = DocView.textArea(true);
    private final CardLayout cards = new CardLayout();
    private final JPanel center = new JPanel(cards);
    private final List<int[]> hits = new ArrayList<>();
    private final Highlighter.HighlightPainter currentPainter =
            new DefaultHighlighter.DefaultHighlightPainter(FTheme.alpha(FTheme.MAGENTA, 210));
    private Object currentTag;
    private int current = -1;

    MarkupTab(DocumentsModule host) {
        super(host);
        prev.setToolTipText("Vorheriger Treffer");
        next.setToolTipText("Nächster Treffer");
        prev.addActionListener(e -> go(current - 1));
        next.addActionListener(e -> go(current + 1));
        plain.setOpaque(false);
        source.setOpaque(false);
        plain.setToolTipText("plaintext => TRUE: Markup auf dem reinen Text statt auf der HTML-Ausgabe des Filters");
        source.setToolTipText("Ausgabe von CTX_DOC.MARKUP unverändert zeigen");
        plain.addActionListener(e -> host.refreshTab(this));
        source.addActionListener(e -> cards.show(center, source.isSelected() ? "raw" : "pane"));
        FToolbar tb = new FToolbar();
        tb.add(prev);
        tb.add(counter);
        tb.add(next);
        tb.separator();
        tb.add(plain);
        tb.add(source);
        JPanel top = new JPanel(new BorderLayout(10, 0));
        top.setOpaque(false);
        top.add(tb, BorderLayout.WEST);
        top.add(info, BorderLayout.CENTER);
        view.add(top, BorderLayout.NORTH);
        center.setOpaque(false);
        center.add(new FScrollPane(pane), "pane");
        center.add(new FScrollPane(raw), "raw");
        view.add(center, BorderLayout.CENTER);
        updateCounter();
    }

    @Override String title() { return "Markup"; }

    @Override boolean needsQuery() { return true; }

    @Override String loadKey(DocRequest r) { return r.key() + "|" + plain.isSelected(); }

    @Override
    String script(DocRequest r) {
        return CtxDocDao.markupScript(r.index(), r.rowid(), r.query, plain.isSelected());
    }

    @Override
    void load(DocRequest r) {
        final boolean pt = plain.isSelected();
        info.setText("lädt …");
        host.run(this, r, "CTX_DOC.MARKUP", () -> host.dao().markup(r.index(), r.rowid(), r.query, pt), s -> show(s == null ? "" : s, pt));
    }

    private void show(String out, boolean pt) {
        raw.setText(DocView.display(pt ? out.replace(CtxDocDao.HIT_START, "«").replace(CtxDocDao.HIT_END, "»") : out));
        raw.setCaretPosition(0);
        String body;
        if (pt) {
            body = textBody(out);
        } else {
            String stripped = out.replace(CtxDocDao.HTML_HIT_START, "").replace(CtxDocDao.HTML_HIT_END, "");
            if (looksLikeHtml(stripped)) {
                body = DocView.bodyOf(out);
            } else {
                body = textBody(out.replace(CtxDocDao.HTML_HIT_START, CtxDocDao.HIT_START).replace(CtxDocDao.HTML_HIT_END, CtxDocDao.HIT_END));
            }
        }
        boolean rendered = out.length() <= DocView.MAX_RENDER;
        try {
            pane.setText(DocView.html(rendered ? body : "<p class='dim'>Dokument zu groß zum Rendern – siehe Quelltext.</p>"));
        } catch (RuntimeException ex) {
            pane.setText(DocView.message("Das HTML lässt sich nicht darstellen – siehe Quelltext."));
            rendered = false;
        }
        pane.setCaretPosition(0);
        cards.show(center, source.isSelected() || !rendered ? "raw" : "pane");
        collectHits();
        info.setText(String.format("%,d Zeichen", out.length()) + "  ·  " + (pt ? "Klartext" : "HTML"));
        if (!hits.isEmpty()) SwingUtilities.invokeLater(() -> go(0));
    }

    /** Klartext mit Markern → HTML (escaped, Zeilenumbrüche erhalten). */
    private static String textBody(String s) {
        String e = DocView.esc(DocView.display(s))
                .replace(CtxDocDao.HIT_START, "<span class=\"hit\">").replace(CtxDocDao.HIT_END, "</span>")
                .replace("\n", "<br>");
        return "<div>" + e + "</div>";
    }

    private static boolean looksLikeHtml(String s) {
        return s.matches("(?is).*<(html|body|p|br|div|pre|table|h[1-6]|ul|ol|li|b|i|font)[\\s>/].*");
    }

    /** Alle {@code span.hit}-Abschnitte im gerenderten Dokument (benachbarte zusammengefasst). */
    private void collectHits() {
        hits.clear();
        current = -1;
        currentTag = null;
        Document d = pane.getDocument();
        ElementIterator it = new ElementIterator(d);
        Element e;
        while ((e = it.next()) != null) {
            if (!e.isLeaf()) continue;
            Object span = e.getAttributes().getAttribute(HTML.Tag.SPAN);
            if (span instanceof AttributeSet && "hit".equals(((AttributeSet) span).getAttribute(HTML.Attribute.CLASS))) {
                int a = e.getStartOffset(), b = e.getEndOffset();
                if (!hits.isEmpty() && hits.get(hits.size() - 1)[1] >= a) hits.get(hits.size() - 1)[1] = b;
                else hits.add(new int[]{a, b});
            }
        }
        updateCounter();
    }

    private void go(int i) {
        if (hits.isEmpty()) return;
        current = (i + hits.size()) % hits.size();
        int[] h = hits.get(current);
        Highlighter hl = pane.getHighlighter();
        try {
            if (currentTag != null) hl.removeHighlight(currentTag);
            currentTag = hl.addHighlight(h[0], h[1], currentPainter);
            Rectangle rc = pane.modelToView(h[0]);
            if (rc != null) {
                rc.y = Math.max(0, rc.y - 100);
                rc.height += 200;
                pane.scrollRectToVisible(rc);
            }
        } catch (BadLocationException ignored) {
            // Treffer liegt außerhalb – überspringen
        }
        updateCounter();
    }

    private void updateCounter() {
        counter.setText(hits.isEmpty() ? "Treffer – / –" : "Treffer " + (current + 1) + " / " + hits.size());
        prev.setEnabled(hits.size() > 1);
        next.setEnabled(hits.size() > 1);
    }

    @Override
    void showMessage(String msg) {
        hits.clear();
        current = -1;
        currentTag = null;
        updateCounter();
        info.setText("");
        pane.setText(DocView.message(msg));
        raw.setText(msg);
        cards.show(center, "pane");
    }
}
