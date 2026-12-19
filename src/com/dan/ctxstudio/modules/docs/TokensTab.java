package com.dan.ctxstudio.modules.docs;

import com.dan.ctxstudio.dal.CtxDocDao;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Reiter „Tokens“: CTX_DOC.TOKENS – die Wörter, wie der Lexer des Index sie bildet; auch nach Häufigkeit. */
final class TokensTab extends DocTab {

    private final FTextField filter = new FTextField("", 14);
    private final FCheckBox grouped = new FCheckBox("nach Häufigkeit");
    private final JLabel info = FLabel.dim("");
    private final FRowTableModel model = new FRowTableModel("Nr", "Token", "Offset", "Länge")
            .types(Integer.class, String.class, Long.class, Long.class);
    private final FTable table = new FTable(model);
    private final JLabel message = FLabel.dim("");
    private final CardLayout cards = new CardLayout();
    private final JPanel center = new JPanel(cards);
    private List<Object[]> tokens = new ArrayList<>();

    TokensTab(DocumentsModule host) {
        super(host);
        filter.setPlaceholder("Token filtern");
        filter.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { fill(); }
            @Override public void removeUpdate(DocumentEvent e) { fill(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        grouped.setOpaque(false);
        grouped.addActionListener(e -> fill());
        table.setToolTipText("Doppelklick sucht das Token und zeigt es im Reiter Markup");
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() != 2) return;
                int r = table.getSelectedModelRow();
                if (r < 0) return;
                Object t = model.getRow(r)[grouped.isSelected() ? 0 : 1];
                host.searchFor("{" + String.valueOf(t).replace("}", "\\}") + "}");
            }
        });
        FToolbar tb = new FToolbar();
        tb.add(filter);
        tb.add(grouped);
        JPanel top = new JPanel(new BorderLayout(10, 0));
        top.setOpaque(false);
        top.add(tb, BorderLayout.WEST);
        top.add(info, BorderLayout.CENTER);
        view.add(top, BorderLayout.NORTH);
        center.setOpaque(false);
        center.add(table.wrap(), "table");
        JPanel m = new JPanel(new BorderLayout());
        m.setOpaque(false);
        m.add(message, BorderLayout.NORTH);
        center.add(m, "msg");
        view.add(center, BorderLayout.CENTER);
    }

    @Override String title() { return "Tokens"; }

    @Override String loadKey(DocRequest r) { return r.index() + "|" + r.rowid(); }

    @Override
    String script(DocRequest r) {
        return CtxDocDao.tokensScript(r.index(), r.rowid());
    }

    @Override
    void load(DocRequest r) {
        info.setText("lädt …");
        host.run(this, r, "CTX_DOC.TOKENS", () -> host.dao().tokens(r.index(), r.rowid()), list -> {
            tokens = list;
            cards.show(center, "table");
            fill();
        });
    }

    private void fill() {
        String f = filter.getText().trim().toUpperCase(Locale.ROOT);
        List<Object[]> rows = new ArrayList<>();
        Set<String> distinct = new HashSet<>();
        for (Object[] t : tokens) distinct.add(String.valueOf(t[0]));
        if (grouped.isSelected()) {
            model.setColumns("Token", "Anzahl", "Erste Stelle");
            model.types(String.class, Integer.class, Long.class);
            Map<String, Object[]> m = new LinkedHashMap<>();
            for (Object[] t : tokens) {
                String k = String.valueOf(t[0]);
                if (!f.isEmpty() && !k.toUpperCase(Locale.ROOT).contains(f)) continue;
                Object[] g = m.get(k);
                if (g == null) m.put(k, new Object[]{k, 1, t[1]});
                else g[1] = (Integer) g[1] + 1;
            }
            rows.addAll(m.values());
            rows.sort((a, b) -> {
                int c = Integer.compare((Integer) b[1], (Integer) a[1]);
                return c != 0 ? c : String.valueOf(a[0]).compareTo(String.valueOf(b[0]));
            });
            table.getColumnModel().getColumn(0).setPreferredWidth(260);
            table.getColumnModel().getColumn(1).setPreferredWidth(80);
            table.getColumnModel().getColumn(2).setPreferredWidth(100);
        } else {
            model.setColumns("Nr", "Token", "Offset", "Länge");
            model.types(Integer.class, String.class, Long.class, Long.class);
            int n = 1;
            for (Object[] t : tokens) {
                int nr = n++;
                if (!f.isEmpty() && !String.valueOf(t[0]).toUpperCase(Locale.ROOT).contains(f)) continue;
                rows.add(new Object[]{nr, t[0], t[1], t[2]});
            }
            table.getColumnModel().getColumn(0).setPreferredWidth(50);
            table.getColumnModel().getColumn(1).setPreferredWidth(260);
            table.getColumnModel().getColumn(2).setPreferredWidth(80);
            table.getColumnModel().getColumn(3).setPreferredWidth(60);
        }
        model.setRows(rows);
        info.setText(String.format("%,d Tokens  ·  %,d verschieden", tokens.size(), distinct.size())
                + (f.isEmpty() ? "" : String.format("  ·  %,d angezeigt", rows.size())) + "  ·  Doppelklick sucht das Token");
    }

    @Override
    void showMessage(String msg) {
        tokens = new ArrayList<>();
        model.clear();
        info.setText("");
        message.setText("<html><body style='width:520px'>" + DocView.esc(msg) + "</body></html>");
        cards.show(center, "msg");
    }
}
