package com.dan.ctxstudio.modules.docs;

import com.dan.ctxstudio.dal.CtxDocDao;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/** Reiter „Highlight“: CTX_DOC.HIGHLIGHT – Fundstellen als Offset/Länge im Klartext, mit Textauszug. */
final class HighlightTab extends DocTab {

    private final FRowTableModel model = new FRowTableModel("Nr", "Offset", "Länge", "Fundstelle")
            .types(Integer.class, Long.class, Long.class, String.class);
    private final FTable table = new FTable(model);
    private final JLabel info = FLabel.dim("");
    private final JLabel message = FLabel.dim("");
    private final CardLayout cards = new CardLayout();
    private final JPanel center = new JPanel(cards);

    HighlightTab(DocumentsModule host) {
        super(host);
        table.getColumnModel().getColumn(0).setPreferredWidth(44);
        table.getColumnModel().getColumn(1).setPreferredWidth(70);
        table.getColumnModel().getColumn(2).setPreferredWidth(60);
        table.getColumnModel().getColumn(3).setPreferredWidth(520);
        table.setToolTipText("Doppelklick zeigt die Stelle im Reiter Text");
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() != 2) return;
                int r = table.getSelectedModelRow();
                if (r < 0) return;
                Object[] row = model.getRow(r);
                host.showInText((Long) row[1], (Long) row[2]);
            }
        });
        view.add(info, BorderLayout.NORTH);
        center.setOpaque(false);
        center.add(table.wrap(), "table");
        JPanel m = new JPanel(new BorderLayout());
        m.setOpaque(false);
        message.setVerticalAlignment(SwingConstants.TOP);
        m.add(message, BorderLayout.NORTH);
        center.add(m, "msg");
        view.add(center, BorderLayout.CENTER);
    }

    @Override String title() { return "Highlight"; }

    @Override boolean needsQuery() { return true; }

    @Override
    String script(DocRequest r) {
        return CtxDocDao.highlightScript(r.index(), r.rowid(), r.query);
    }

    @Override
    void load(DocRequest r) {
        info.setText("lädt …");
        host.run(this, r, "CTX_DOC.HIGHLIGHT", () -> {
            List<long[]> h = host.dao().highlight(r.index(), r.rowid(), r.query);
            String plain = host.cachedPlain(r);
            if (plain == null) {
                plain = host.dao().filter(r.index(), r.rowid(), true);
                host.cachePlain(r, plain);
            }
            List<Object[]> rows = new ArrayList<>();
            int n = 1;
            for (long[] x : h) rows.add(new Object[]{n++, x[0], x[1], excerpt(plain, x[0], x[1])});
            return rows;
        }, rows -> {
            model.setRows(rows);
            cards.show(center, "table");
            info.setText(rows.size() + " Fundstellen  ·  Offsets 1-basiert im Klartext (plaintext => TRUE)  ·  Doppelklick zeigt die Stelle im Reiter Text");
            if (!rows.isEmpty()) table.getSelectionModel().setSelectionInterval(0, 0);
        });
    }

    /** Auszug rund um eine Fundstelle: «Treffer» mit je 45 Zeichen Umgebung. */
    static String excerpt(String plain, long offset1, long length) {
        if (plain == null || plain.isEmpty()) return "";
        int a = (int) Math.max(0, Math.min(plain.length(), offset1 - 1));
        int b = (int) Math.max(a, Math.min(plain.length(), offset1 - 1 + length));
        int from = Math.max(0, a - 45), to = Math.min(plain.length(), b + 45);
        return (from > 0 ? "… " : "") + DocView.collapse(plain.substring(from, a)) + " «" + DocView.collapse(plain.substring(a, b)) + "» "
                + DocView.collapse(plain.substring(b, to)) + (to < plain.length() ? " …" : "");
    }

    @Override
    void showMessage(String msg) {
        model.clear();
        info.setText("");
        message.setText("<html><body style='width:520px'>" + DocView.esc(msg) + "</body></html>");
        cards.show(center, "msg");
    }
}
