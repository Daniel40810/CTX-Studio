package com.dan.ctxstudio.modules.docs;

import com.dan.ctxstudio.dal.CtxDocDao;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import javax.swing.*;

/** Reiter „Snippet“: CTX_DOC.SNIPPET mit einstellbaren Tags, Trenner, Radius und Länge. */
final class SnippetTab extends DocTab {

    private final FTextField startTag = new FTextField("<b>", 6);
    private final FTextField endTag = new FTextField("</b>", 6);
    private final FTextField separator = new FTextField("<b>...</b>", 9);
    private final FTextField radius = new FTextField("", 4);
    private final FTextField maxLength = new FTextField("", 5);
    private final FCheckBox entities = new FCheckBox("Entity-Übersetzung");
    private final JEditorPane rendered = DocView.htmlPane();
    private final JTextArea raw = DocView.textArea(true);
    private final JLabel info = FLabel.dim("");

    SnippetTab(DocumentsModule host) {
        super(host);
        radius.setPlaceholder("Std.");
        maxLength.setPlaceholder("Std.");
        radius.setToolTipText("radius: Zeichen rund um jeden Treffer (leer = Standard)");
        maxLength.setToolTipText("max_length: Gesamtlänge des Snippets (leer = Standard)");
        separator.setToolTipText("separator: steht zwischen den Abschnitten");
        entities.setSelected(true);
        entities.setOpaque(false);
        entities.setToolTipText("entity_translation: <, > und & im Text als HTML-Entitäten ausgeben");
        FButton apply = new FButton("Erzeugen", com.dan.ctxstudio.icons.FGlyph.PLAY, FButtonVariant.PRIMARY);
        apply.addActionListener(e -> host.refreshTab(this));
        JPanel form = new JPanel(new DocView.WrapLayout(FlowLayout.LEFT, 6, 6));
        form.setOpaque(false);
        form.add(pair("Start-Tag", startTag));
        form.add(pair("End-Tag", endTag));
        form.add(pair("Trenner", separator));
        form.add(pair("Radius", radius));
        form.add(pair("Max. Länge", maxLength));
        form.add(entities);
        form.add(apply);
        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);
        top.add(form, BorderLayout.NORTH);
        top.add(info, BorderLayout.SOUTH);
        view.add(top, BorderLayout.NORTH);
        JPanel rawWrap = new JPanel(new BorderLayout(0, 4));
        rawWrap.setOpaque(false);
        rawWrap.add(FLabel.caption("Rückgabewert"), BorderLayout.NORTH);
        rawWrap.add(new FScrollPane(raw), BorderLayout.CENTER);
        FSplitPane split = new FSplitPane(JSplitPane.VERTICAL_SPLIT, new FScrollPane(rendered), rawWrap);
        split.setResizeWeight(0.6);
        split.setInitialRatio(0.6);
        view.add(split, BorderLayout.CENTER);
    }

    private static JPanel pair(String label, JComponent field) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        p.setOpaque(false);
        p.add(FLabel.caption(label));
        p.add(field);
        return p;
    }

    @Override String title() { return "Snippet"; }

    @Override boolean needsQuery() { return true; }

    @Override String loadKey(DocRequest r) {
        CtxDocDao.SnippetOptions o = options();
        return r.key() + "|" + o.startTag + "|" + o.endTag + "|" + o.separator + "|" + o.radius + "|" + o.maxLength + "|" + o.entityTranslation;
    }

    private CtxDocDao.SnippetOptions options() {
        CtxDocDao.SnippetOptions o = new CtxDocDao.SnippetOptions();
        o.startTag = startTag.getText();
        o.endTag = endTag.getText();
        o.separator = separator.getText();
        o.radius = number(radius.getText());
        o.maxLength = number(maxLength.getText());
        o.entityTranslation = entities.isSelected();
        return o;
    }

    private static Integer number(String s) {
        try {
            int v = Integer.parseInt(s.trim());
            return v > 0 ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    String script(DocRequest r) {
        return CtxDocDao.snippetScript(r.index(), r.rowid(), r.query, options());
    }

    @Override
    void load(DocRequest r) {
        final CtxDocDao.SnippetOptions o = options();
        info.setText("lädt …");
        host.run(this, r, "CTX_DOC.SNIPPET", () -> host.dao().snippet(r.index(), r.rowid(), r.query, o), s -> {
            String v = s == null ? "" : s;
            raw.setText(v.isEmpty() ? "(leer – keine Treffer in diesem Dokument)" : v);
            raw.setCaretPosition(0);
            String body = v.isEmpty() ? "<p class='dim'>Kein Snippet – die Abfrage trifft dieses Dokument nicht.</p>"
                    : (o.separator.isEmpty() ? v : v.replace(o.separator, "\u0003"))
                       .replace(o.startTag.isEmpty() ? "\u0000" : o.startTag, "<span class=\"hit\">")
                       .replace(o.endTag.isEmpty() ? "\u0000" : o.endTag, "</span>")
                       .replace("\u0003", "<span class='dim'> … </span>");
            try {
                rendered.setText(DocView.html("<div style='font-size:13px'>" + body + "</div>"));
            } catch (RuntimeException ex) {
                rendered.setText(DocView.message("Nicht darstellbar – siehe Rückgabewert."));
            }
            rendered.setCaretPosition(0);
            info.setText(String.format("%,d Zeichen", v.length()) + "  ·  Tags werden in der Vorschau als Hervorhebung gezeigt");
        });
    }

    @Override
    void showMessage(String msg) {
        info.setText("");
        rendered.setText(DocView.message(msg));
        raw.setText("");
    }
}
