package com.dan.ctxstudio.modules.docs;

import com.dan.ctxstudio.dal.CtxDocDao;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import javax.swing.*;
import javax.swing.text.BadLocationException;

/** Reiter „Text“: CTX_DOC.FILTER – was Oracle Text nach Datastore und Filter von einem Dokument sieht. */
final class TextTab extends DocTab {

    private final FRadioButton plain = new FRadioButton("Klartext");
    private final FRadioButton htmlMode = new FRadioButton("HTML");
    private final FCheckBox rendered = new FCheckBox("gerendert");
    private final JLabel info = FLabel.dim("");
    private final JTextArea text = DocView.textArea(false);
    private final JEditorPane html = DocView.htmlPane();
    private final CardLayout cards = new CardLayout();
    private final JPanel center = new JPanel(cards);
    /** Rohtext (Klartext) des geladenen Dokuments – für Positionsangaben aus Highlight. */
    private String rawPlain;
    private long pendingOffset = -1;
    private long pendingLength;

    TextTab(DocumentsModule host) {
        super(host);
        ButtonGroup g = new ButtonGroup();
        g.add(plain);
        g.add(htmlMode);
        plain.setSelected(true);
        rendered.setSelected(true);
        rendered.setEnabled(false);
        plain.setToolTipText("plaintext => TRUE: reiner Text, wie ihn der Lexer bekommt");
        htmlMode.setToolTipText("plaintext => FALSE: HTML-Ausgabe des Filters (bei Binärformaten mit Formatierung)");
        rendered.setToolTipText("HTML darstellen statt Quelltext zeigen");
        for (AbstractButton b : new AbstractButton[]{plain, htmlMode, rendered}) {
            b.setOpaque(false);
            b.addActionListener(e -> optionsChanged());
        }
        FToolbar tb = new FToolbar();
        tb.add(plain);
        tb.add(htmlMode);
        tb.add(rendered);
        JPanel top = new JPanel(new BorderLayout(10, 0));
        top.setOpaque(false);
        top.add(tb, BorderLayout.WEST);
        top.add(info, BorderLayout.CENTER);
        view.add(top, BorderLayout.NORTH);
        center.setOpaque(false);
        center.add(new FScrollPane(text), "text");
        center.add(new FScrollPane(html), "html");
        view.add(center, BorderLayout.CENTER);
    }

    @Override String title() { return "Text"; }

    @Override String loadKey(DocRequest r) {
        return r.index() + "|" + r.rowid() + "|" + plain.isSelected() + "|" + rendered.isSelected();
    }

    private void optionsChanged() {
        rendered.setEnabled(htmlMode.isSelected());
        host.refreshTab(this);
    }

    @Override
    String script(DocRequest r) {
        return CtxDocDao.filterScript(r.index(), r.rowid(), plain.isSelected());
    }

    @Override
    void load(DocRequest r) {
        final boolean pt = plain.isSelected();
        final boolean render = rendered.isSelected();
        final String filter = r.source.filter();
        rawPlain = null;
        info.setText("lädt …");
        host.run(this, r, "CTX_DOC.FILTER", () -> {
            String cached = pt ? host.cachedPlain(r) : null;
            if (cached != null) return cached;
            String s = host.dao().filter(r.index(), r.rowid(), pt);
            if (pt) host.cachePlain(r, s);
            return s;
        }, s -> {
            String body = s == null ? "" : s;
            String what = String.format("%,d Zeichen", body.length()) + "  ·  " + filter;
            if (pt) rawPlain = body;
            if (!pt && render && body.length() <= DocView.MAX_RENDER) {
                try {
                    html.setBackground(Color.WHITE);
                    html.setText(DocView.paper(body));
                    html.setCaretPosition(0);
                    cards.show(center, "html");
                    info.setText(what);
                    return;
                } catch (RuntimeException ex) {
                    what += "  ·  nicht darstellbar, Quelltext";
                }
            } else if (!pt && render) {
                what += "  ·  zu groß zum Rendern, Quelltext";
            }
            text.setFont(pt ? FTheme.FONT.deriveFont(13.5f) : FTheme.FONT_MONO);
            text.setText(body.isEmpty() ? "(leer – der Filter liefert keinen Text)" : DocView.display(body));
            text.setCaretPosition(0);
            cards.show(center, "text");
            info.setText(what);
            if (pendingOffset > 0 && rawPlain != null) {
                final long o = pendingOffset, l = pendingLength;
                SwingUtilities.invokeLater(() -> select(o, l));
            }
        });
    }

    /**
     * Fundstelle (aus Highlight) im Klartext markieren. Ist der Klartext dieses Dokuments noch nicht geladen,
     * wird nach dem Laden markiert.
     */
    void reveal(DocRequest r, long offset1, long length) {
        if (!plain.isSelected()) {
            plain.setSelected(true);
            rendered.setEnabled(false);
        }
        pendingOffset = offset1;
        pendingLength = length;
        if (isLoaded(r) && rawPlain != null) SwingUtilities.invokeLater(() -> select(offset1, length));
    }

    @Override
    void documentChanged() {
        pendingOffset = -1;
    }

    private void select(long offset1, long length) {
        pendingOffset = -1;
        int a = DocView.displayOffset(rawPlain, offset1);
        int b = DocView.displayOffset(rawPlain, offset1 + length);
        int max = text.getDocument().getLength();
        a = Math.min(a, max);
        b = Math.min(Math.max(a, b), max);
        text.requestFocusInWindow();
        text.select(a, b);
        try {
            Rectangle rc = text.modelToView(a);
            if (rc != null) {
                rc.y = Math.max(0, rc.y - 80);
                rc.height += 160;
                text.scrollRectToVisible(rc);
            }
        } catch (BadLocationException ignored) {
            // Position außerhalb – nichts zu tun
        }
    }

    @Override
    void showMessage(String msg) {
        rawPlain = null;
        info.setText("");
        text.setFont(FTheme.FONT);
        text.setText(msg);
        cards.show(center, "text");
    }
}
