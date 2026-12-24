package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxAnalysisDao;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.EntityHit;
import com.dan.ctxstudio.model.EntityRule;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Test-Werkbank: eigener Text oder ein Dokument einer Quelle durch CTX_ENTITY.EXTRACT – mit dem gespeicherten
 * Stand der Policy oder dem Entwurf (temporäre Policy). Entitäten farbig im Text, als Tabelle und als Zähler je Typ.
 */
final class EntityTestTab extends EntityTab {

    private static final Color[] COLORS = {new Color(0x00B5AD), new Color(0xCC0066), new Color(0xF0A030), new Color(0xB294FF),
        new Color(0x4AA8FF), new Color(0x2ECC8F), new Color(0xE8D44D), new Color(0xFF7F50)};

    private static final class DocItem {
        final String key, preview;

        DocItem(String key, String preview) {
            this.key = key;
            this.preview = preview;
        }

        @Override public String toString() {
            String p = preview == null ? "" : preview.replaceAll("\\s+", " ");
            return key + "  ·  " + (p.length() > 70 ? p.substring(0, 70) + " …" : p);
        }
    }

    private final FComboBox<CtxClassifyDao.Source> source = new FComboBox<>();
    private final FComboBox<DocItem> docs = new FComboBox<>();
    private final FButton loadBtn = new FButton("Laden", FGlyph.DOCUMENT, FButtonVariant.GHOST);
    private final JTextArea text = new JTextArea(3, 40);
    private final FComboBox<String> language = new FComboBox<>(new String[]{"english", "german"});
    private final FTextField types = new FTextField("", 12);
    private final FRadioButton saved = new FRadioButton("Gespeichert");
    private final FRadioButton draft = new FRadioButton("Entwurf");
    private final FButton runBtn = new FButton("Extrahieren", FGlyph.PLAY, FButtonVariant.PRIMARY);
    private final JTextPane colored = new JTextPane();
    private final FRowTableModel model = new FRowTableModel("Typ", "Text", "Position", "Herkunft").types(String.class, String.class, Integer.class, String.class);
    private final FTable table = new FTable(model);
    private final JLabel summary = FLabel.dim(" ");
    private final Map<String, Color> typeColors = new LinkedHashMap<>();
    private List<EntityHit> hits = new ArrayList<>();
    private String shownText = "";
    private boolean adjusting;
    private int seq;

    EntityTestTab(Host host) {
        super(host);
        source.addActionListener(e -> { if (!adjusting) loadDocList(); });
        loadBtn.setToolTipText("Text des gewählten Dokuments ins Textfeld laden");
        loadBtn.addActionListener(e -> loadDoc());
        language.setEditable(true);
        language.setToolTipText("Sprache für EXTRACT – Oracles eigene Regeln und Wörterbuch gibt es nur für english; "
                + "Regeln mit language=\"…\" greifen nur bei passender Sprache");
        types.setPlaceholder("Typen, z. B. ort,datum");
        types.setToolTipText("entity_type_list: nur diese Typen (leer = alle)");
        ButtonGroup g = new ButtonGroup();
        g.add(saved);
        g.add(draft);
        saved.setSelected(true);
        saved.setOpaque(false);
        draft.setOpaque(false);
        saved.setToolTipText("Mit der Policy, wie sie in Oracle gespeichert und kompiliert ist");
        draft.setToolTipText("Mit Regeln, Stopp-Entitäten und Wörterbuch des Entwurfs – in einer temporären Policy, die danach wieder verschwindet");
        saved.addActionListener(e -> host.scriptChanged(this));
        draft.addActionListener(e -> host.scriptChanged(this));
        runBtn.addActionListener(e -> run());

        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        // Quelle und Dokument in einer Zeile – die Höhe braucht der Test für Text und Ergebnis
        source.setToolTipText("Quelle: Tabelle bzw. Index, aus dem ein Dokument geladen wird");
        docs.setToolTipText("Dokument der Quelle – „Laden“ übernimmt seinen Text ins Textfeld");
        JPanel r2 = new JPanel(new BorderLayout(8, 0));
        r2.setOpaque(false);
        r2.add(width(source, 170), BorderLayout.WEST);
        r2.add(docs, BorderLayout.CENTER);
        r2.add(loadBtn, BorderLayout.EAST);
        for (JComponent c : new JComponent[]{r2}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
            form.add(c);
            form.add(Box.createVerticalStrut(6));
        }
        add(form, BorderLayout.NORTH);

        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setFont(FTheme.FONT);
        text.setForeground(FTheme.TEXT);
        text.setBackground(FTheme.PANEL);
        text.setCaretColor(FTheme.TEAL_LIGHT);
        text.setBorder(new EmptyBorder(6, 8, 6, 8));
        text.setText("Der Kutter Hanna fährt 12 Seemeilen nach Husum, vorbei an Westerhever und Amrum. Leuchtturm Kampen meldet am 12.05.2025 Nebel.");
        JPanel textCard = new JPanel(new BorderLayout(0, 6));
        textCard.setOpaque(false);
        textCard.add(new FScrollPane(text), BorderLayout.CENTER);
        JPanel opts = new JPanel(new BorderLayout(8, 4));
        opts.setOpaque(false);
        opts.add(row(FLabel.dim("Sprache"), width(language, 96), width(types, 160)), BorderLayout.NORTH);
        opts.add(row(FLabel.dim("Stand"), saved, draft), BorderLayout.CENTER);
        opts.add(runBtn, BorderLayout.EAST);
        textCard.add(opts, BorderLayout.SOUTH);

        colored.setEditable(false);
        colored.setBackground(FTheme.PANEL);
        colored.setForeground(FTheme.TEXT);
        colored.setFont(FTheme.FONT.deriveFont(13.5f));
        colored.setBorder(new EmptyBorder(8, 10, 8, 10));
        JPanel coloredCard = new JPanel(new BorderLayout(0, 4));
        coloredCard.setOpaque(false);
        summary.setVerticalAlignment(SwingConstants.TOP);
        coloredCard.add(summary, BorderLayout.NORTH);
        coloredCard.add(new FScrollPane(colored), BorderLayout.CENTER);

        table.getColumnModel().getColumn(0).setPreferredWidth(120);
        table.getColumnModel().getColumn(1).setPreferredWidth(220);
        table.getColumnModel().getColumn(2).setPreferredWidth(70);
        table.getColumnModel().getColumn(3).setPreferredWidth(120);
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int m = table.getSelectedModelRow();
                if (m >= 0 && m < hits.size()) {
                    EntityHit h = hits.get(m);
                    int a = Math.min(h.offset, colored.getDocument().getLength()), b = Math.min(h.end(), colored.getDocument().getLength());
                    colored.requestFocusInWindow();
                    colored.select(a, b);
                }
            }
        });

        FSplitPane lower = new FSplitPane(JSplitPane.VERTICAL_SPLIT, coloredCard, table.wrap());
        lower.setResizeWeight(0.5);
        lower.setInitialRatio(0.5);
        // Eingabe oben: so hoch wie bevorzugt (3 Zeilen + Optionen), nie kleiner – sonst klappt das Textfeld auf 0 zusammen
        int textHeight = textCard.getPreferredSize().height;
        textCard.setMinimumSize(new Dimension(100, textHeight));
        lower.setMinimumSize(new Dimension(100, 120));
        FSplitPane split = new FSplitPane(JSplitPane.VERTICAL_SPLIT, textCard, lower);
        split.setResizeWeight(0.0);
        split.setInitialLocation(textHeight);
        add(split, BorderLayout.CENTER);
        clear("Text eingeben oder ein Dokument laden, dann „Extrahieren“.");
    }

    @Override
    void sourcesChanged() {
        adjusting = true;
        Object keep = source.getSelectedItem();
        source.removeAllItems();
        CtxClassifyDao.Source pick = null;
        for (CtxClassifyDao.Source s : host.sources()) {
            source.addItem(s);
            if (keep != null && s.index.equals(keep.toString())) pick = s;
        }
        if (pick == null) for (CtxClassifyDao.Source s : host.sources()) if (s.directText() && s.key != null) { pick = s; break; }
        if (pick != null) source.setSelectedItem(pick);
        adjusting = false;
        loadDocList();
    }

    @Override
    void policyChanged() {
        Set<String> langs = new TreeSet<>();
        for (EntityRule r : host.draft().finalRules()) if (!"all".equals(r.lang())) langs.add(r.lang());
        Object keep = language.getEditor().getItem();
        language.removeAllItems();
        language.addItem("english");
        language.addItem("german");
        for (String l : langs) if (!"english".equals(l) && !"german".equals(l)) language.addItem(l);
        language.getEditor().setItem(keep == null || keep.toString().isEmpty() ? "english" : keep);
        clear(host.current() == null ? "Keine Policy gewählt." : "Text eingeben oder ein Dokument laden, dann „Extrahieren“.");
        runBtn.setEnabled(host.current() != null);
        host.scriptChanged(this);
    }

    @Override
    void draftReset() {
        if (draft.isSelected()) host.scriptChanged(this);
    }

    private void loadDocList() {
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        docs.removeAllItems();
        boolean ok = s != null && s.key != null && s.directText();
        loadBtn.setEnabled(ok);
        if (!ok) return;
        StudioContext.get().run("Dokumente von " + s.table, () -> new CtxClassifyDao(StudioContext.get().getSession()).sampleDocs(s, null, 500), l -> {
            if (source.getSelectedItem() != s) return;
            for (String[] d : l) docs.addItem(new DocItem(d[0], d[1]));
        });
    }

    private void loadDoc() {
        CtxClassifyDao.Source s = (CtxClassifyDao.Source) source.getSelectedItem();
        DocItem d = (DocItem) docs.getSelectedItem();
        if (s == null || d == null) return;
        StudioContext.get().run("Dokument " + d.key + " laden", () -> new CtxClassifyDao(StudioContext.get().getSession()).docText(s, d.key), t -> {
            text.setText(t == null ? "" : t);
            text.setCaretPosition(0);
            if (host.current() != null) run();
        });
    }

    private String lang() {
        Object l = language.getEditor().getItem();
        return l == null || l.toString().trim().isEmpty() ? "english" : l.toString().trim().toLowerCase(Locale.ROOT);
    }

    private void run() {
        if (host.current() == null) return;
        String t = text.getText();
        if (t.trim().isEmpty()) return;
        String pol = host.current().name, la = lang(), ty = types.getText().trim();
        boolean useDraft = draft.isSelected();
        int my = ++seq;
        summary.setText(useDraft ? "Entwurf wird in einer temporären Policy aufgebaut …" : "lädt …");
        runBtn.setEnabled(false);
        StudioContext.get().run("EXTRACT mit " + (useDraft ? "Entwurf von " : "") + pol, () -> useDraft
                ? host.dao().extractDraft(host.current(), host.draft(), host.dictionary(), t, la, ty, s -> { })
                : host.dao().extract(pol, t, la, ty), xml -> {
            runBtn.setEnabled(true);
            if (my != seq) return;
            try {
                show(t, EntityHit.parse(xml), useDraft);
            } catch (Exception ex) {
                clear("Ergebnis-XML nicht lesbar: " + ex.getMessage());
            }
        }, err -> {
            runBtn.setEnabled(true);
            Integer bad = com.dan.ctxstudio.dal.CtxEntityDao.brokenRule(err.getMessage());
            clear("<html><font color='#E04058'>EXTRACT gescheitert</font>" + (bad != null ? " – Regel " + bad + " lässt sich nicht laden (DRG-13735)" : "")
                    + ": " + esc(err.getMessage()) + "</html>");
        });
    }

    private void clear(String msg) {
        hits = new ArrayList<>();
        model.clear();
        colored.setText("");
        summary.setText(msg);
    }

    private void show(String t, List<EntityHit> l, boolean fromDraft) {
        hits = l;
        shownText = t;
        Map<String, Integer> counts = new TreeMap<>();
        for (EntityHit h : l) counts.merge(h.type, 1, Integer::sum);
        for (String ty : counts.keySet()) typeColors.computeIfAbsent(ty, k -> COLORS[typeColors.size() % COLORS.length]);
        // Text mit Hervorhebungen
        javax.swing.text.StyledDocument doc = colored.getStyledDocument();
        colored.setText(t.length() > 200_000 ? t.substring(0, 200_000) : t);
        // setText übernimmt die Hervorhebung vom Anfang des vorigen Textes – erst alles zurücksetzen, dann färben
        doc.setCharacterAttributes(0, doc.getLength(), javax.swing.text.SimpleAttributeSet.EMPTY, true);
        for (EntityHit h : l) {
            int a = Math.min(h.offset, doc.getLength()), b = Math.min(h.end(), doc.getLength());
            if (b <= a) continue;
            javax.swing.text.SimpleAttributeSet st = new javax.swing.text.SimpleAttributeSet();
            Color c = typeColors.get(h.type);
            javax.swing.text.StyleConstants.setBackground(st, c);
            javax.swing.text.StyleConstants.setForeground(st, c.getRed() + c.getGreen() + c.getBlue() > 380 ? new Color(0x0B0F14) : Color.WHITE);
            javax.swing.text.StyleConstants.setBold(st, true);
            doc.setCharacterAttributes(a, b - a, st, false);
        }
        colored.setCaretPosition(0);
        List<Object[]> rows = new ArrayList<>();
        for (EntityHit h : l) rows.add(new Object[]{h.type, h.text, h.offset + 1, h.sourceLabel()});
        model.setRows(rows);
        StringBuilder b = new StringBuilder("<html>");
        if (l.isEmpty()) b.append("Keine Entitäten gefunden");
        else {
            b.append(l.size()).append(l.size() == 1 ? " Entität" : " Entitäten").append(" · ");
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                Color c = typeColors.get(e.getKey());
                b.append("<span style='background:").append(String.format("#%06X", c.getRGB() & 0xFFFFFF)).append(";color:")
                        .append(c.getRed() + c.getGreen() + c.getBlue() > 380 ? "#0B0F14" : "#FFFFFF").append("'>&nbsp;").append(esc(e.getKey()))
                        .append(" ").append(e.getValue()).append("&nbsp;</span>&nbsp; ");
            }
        }
        b.append(" <font color='#8A9AAA'>· ").append(fromDraft ? "Entwurf" : "gespeicherter Stand").append(", Sprache ").append(esc(lang())).append("</font>");
        summary.setText(b.append("</html>").toString());
        host.scriptChanged(this);
    }

    @Override
    String script() {
        if (host.current() == null) return "-- Keine Policy gewählt.";
        String pol = draft.isSelected() ? com.dan.ctxstudio.dal.CtxEntityDao.TEMP_POLICY : host.current().name;
        String s = CtxAnalysisDao.extractScript(pol, CtxAnalysisDao.literalSource(text.getText()), lang(), types.getText());
        if (draft.isSelected()) {
            s = "-- Entwurf: das Studio legt " + com.dan.ctxstudio.dal.CtxEntityDao.TEMP_POLICY + " mit Regeln, Stopp-Entitäten und Wörterbuch\n"
                    + "-- des Entwurfs an, kompiliert, extrahiert und löscht die Policy wieder.\n\n" + s;
        }
        return s + "\n-- Offset im Ergebnis zählt Zeichen (0-basiert), length aber Bytes (UTF-8).\n";
    }

    @Override
    String hint() {
        return hits.isEmpty() ? "CTX_ENTITY.EXTRACT" : hits.size() + " Entitäten";
    }
}
