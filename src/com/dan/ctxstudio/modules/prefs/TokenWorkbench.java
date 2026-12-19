package com.dan.ctxstudio.modules.prefs;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxPreferenceDao;
import com.dan.ctxstudio.dal.SqlLog;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.MultiLexerSpec;
import com.dan.ctxstudio.model.PreferenceSpec;
import com.dan.ctxstudio.model.StopEntry;
import com.dan.ctxstudio.model.StoplistSpec;
import com.dan.ctxstudio.model.SubLexerEntry;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.Supplier;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.text.*;

/**
 * Test-Werkbank: zerlegt einen Beispieltext mit CTX_DOC.POLICY_TOKENS – ohne Index.
 * Nutzt eine temporäre Policy (CTXS_TEST_POLICY), die sofort wieder entfernt wird.
 * Ein ungespeicherter Lexer-Entwurf aus dem Editor kann direkt getestet werden – auch ein MULTI_LEXER.
 * „Alle Sprachen“ zerlegt denselben Text mit jeder Sprache eines MULTI_LEXER und stellt die Ergebnisse nebeneinander.
 */
class TokenWorkbench extends JPanel {

    static final String DRAFT = "‹Entwurf im Editor›";
    static final String DEFAULT = "(Standard)";

    /**
     * Liefert den aktuellen Entwurf oder null: Lexer {Objekt, Werte-Map} bzw. bei MULTI_LEXER {"MULTI_LEXER", Sub-Lexer-Liste};
     * Stoplist {Typ, Einträge}.
     */
    interface DraftSource extends Supplier<Object[]> { }

    private static final String SAMPLE = "Der Leuchtturmwärter von Westerhever beobachtet bei Sturmflut die Schifffahrt "
            + "auf der Nordsee. Die Häfen in Kiel und Lübeck melden Windstärke 9 aus Nordwest; "
            + "die Fähre nach Helgoland fällt aus.";

    private final DraftSource draftSource;
    private final DraftSource stopDraftSource;
    private final FComboBox<String> lexer = new FComboBox<>();
    private final FComboBox<String> stoplist = new FComboBox<>();
    private final FComboBox<String> language = new FComboBox<>();
    private final FButton compare = new FButton("Alle Sprachen", FGlyph.REFRESH, FButtonVariant.GHOST);
    private final List<String[]> languages = new ArrayList<>();
    private final FRowTableModel compareModel = new FRowTableModel("Sprache", "Sub-Lexer", "Tokens", "Verschieden", "Nur in dieser Sprache")
            .types(String.class, String.class, Integer.class, Integer.class, String.class);
    private final FTable compareTable = new FTable(compareModel);
    private final JPanel resultCards = new JPanel(new CardLayout());
    private final JLabel resultTitle = FLabel.caption("Tokens (POLICY_TOKENS)");
    private FSplitPane results;
    private final JTextArea input = new JTextArea(SAMPLE);
    private final JTextPane marked = new JTextPane();
    private final FRowTableModel tokenModel = new FRowTableModel("Nr", "Token", "Offset", "Länge").types(Integer.class, String.class, Long.class, Long.class);
    private final FTable tokenTable = new FTable(tokenModel);
    private final JLabel info = FLabel.dim("Text eingeben und „Zerlegen“ klicken.");

    /**
     * @param draftSource     Lexer-Entwurf {Objekt, Werte} oder null
     * @param stopDraftSource Stoplist-Entwurf {Typ, Einträge} oder null
     */
    TokenWorkbench(DraftSource draftSource, DraftSource stopDraftSource) {
        super(new BorderLayout(0, 10));
        this.draftSource = draftSource;
        this.stopDraftSource = stopDraftSource;
        setOpaque(false);
        setBorder(new EmptyBorder(10, 4, 4, 4));

        language.setEditable(true);
        language.addItem("");
        language.setPreferredSize(new Dimension(130, 36));
        language.setToolTipText("<html>Sprache für CTX_DOC.POLICY_TOKENS (nur bei MULTI_LEXER bzw. AUTO_LEXER relevant).<br>"
                + "Leer = Sitzungssprache; DEFAULT oder eine nicht zugeordnete Sprache = DEFAULT-Sub-Lexer; "
                + "Alternativwerte wie „da“ gehen auch.</html>");
        compare.setToolTipText("Denselben Text mit jeder Sprache des MULTI_LEXER zerlegen und vergleichen");
        compare.setEnabled(false);
        compare.addActionListener(e -> runAll());
        FButton run = new FButton("Zerlegen", FGlyph.PLAY, FButtonVariant.PRIMARY);
        run.addActionListener(e -> run());
        // zwei Zeilen, damit alles auch in einer schmalen Mittelspalte sichtbar bleibt
        JPanel params = new JPanel(new GridBagLayout());
        params.setOpaque(false);
        lexer.setPreferredSize(new Dimension(160, 36));
        stoplist.setPreferredSize(new Dimension(140, 36));
        GridBagConstraints g = new GridBagConstraints();
        g.gridy = 0; g.anchor = GridBagConstraints.WEST; g.insets = new Insets(0, 0, 6, 8);
        g.gridx = 0; params.add(FLabel.caption("Lexer"), g);
        g.gridx = 1; g.fill = GridBagConstraints.HORIZONTAL; g.weightx = 0.55; params.add(lexer, g);
        g.gridx = 2; g.fill = GridBagConstraints.NONE; g.weightx = 0; params.add(FLabel.caption("Stoplist"), g);
        g.gridx = 3; g.fill = GridBagConstraints.HORIZONTAL; g.weightx = 0.45; g.insets = new Insets(0, 0, 6, 0); params.add(stoplist, g);
        g.gridy = 1; g.insets = new Insets(0, 0, 0, 8);
        g.gridx = 0; g.fill = GridBagConstraints.NONE; g.weightx = 0; params.add(FLabel.caption("Sprache"), g);
        g.gridx = 1; g.fill = GridBagConstraints.NONE; params.add(language, g);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setOpaque(false);
        buttons.add(compare);
        buttons.add(run);
        g.gridx = 2; g.gridwidth = 2; g.anchor = GridBagConstraints.EAST; g.insets = new Insets(0, 0, 0, 0); params.add(buttons, g);
        add(params, BorderLayout.NORTH);

        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        input.setFont(FTheme.FONT.deriveFont(14f));
        input.setBackground(new Color(0x0B0F14));
        input.setForeground(FTheme.TEXT);
        input.setCaretColor(FTheme.TEAL);
        input.setMargin(new Insets(8, 10, 8, 10));
        FScrollPane inputScroll = new FScrollPane(input);

        marked.setEditable(false);
        marked.setBackground(new Color(0x0B0F14));
        marked.setFont(FTheme.FONT.deriveFont(14f));
        marked.setMargin(new Insets(8, 10, 8, 10));
        tokenTable.getColumnModel().getColumn(0).setPreferredWidth(50);
        tokenTable.getColumnModel().getColumn(1).setPreferredWidth(220);
        tokenTable.getColumnModel().getColumn(2).setPreferredWidth(70);
        tokenTable.getColumnModel().getColumn(3).setPreferredWidth(70);
        tokenTable.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) focusToken(); });

        compareTable.getColumnModel().getColumn(4).setPreferredWidth(240);
        resultCards.setOpaque(false);
        resultCards.add(tokenTable.wrap(), "tokens");
        resultCards.add(compareTable.wrap(), "compare");
        JPanel right = new JPanel(new BorderLayout(0, 4));
        right.setOpaque(false);
        right.add(resultTitle, BorderLayout.NORTH);
        right.add(resultCards, BorderLayout.CENTER);
        results = new FSplitPane(JSplitPane.HORIZONTAL_SPLIT, titled("Text mit Tokens", new FScrollPane(marked)), right);
        results.setResizeWeight(0.55);
        results.setInitialRatio(0.55);
        FSplitPane vertical = new FSplitPane(JSplitPane.VERTICAL_SPLIT, titled("Beispieltext", inputScroll), results);
        vertical.setResizeWeight(0.3);
        vertical.setInitialRatio(0.3);
        add(vertical, BorderLayout.CENTER);

        info.setBorder(new EmptyBorder(2, 2, 0, 0));
        add(info, BorderLayout.SOUTH);
        showMarked(Collections.emptyList());
    }

    private static JComponent titled(String title, JComponent c) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        p.add(FLabel.caption(title), BorderLayout.NORTH);
        p.add(c, BorderLayout.CENTER);
        return p;
    }

    /** Füllt die Auswahllisten. Behält die bisherige Auswahl, wenn möglich. */
    void setChoices(List<String> lexers, List<String> stoplists, boolean draftAvailable, boolean stopDraftAvailable) {
        Object keepLexer = lexer.getSelectedItem();
        Object keepStop = stoplist.getSelectedItem();
        lexer.removeAllItems();
        if (draftAvailable) lexer.addItem(DRAFT);
        lexer.addItem(DEFAULT);
        for (String s : lexers) lexer.addItem(s);
        stoplist.removeAllItems();
        if (stopDraftAvailable) stoplist.addItem(DRAFT);
        stoplist.addItem(DEFAULT);
        for (String s : stoplists) stoplist.addItem(s);
        if (keepLexer != null && (!DRAFT.equals(keepLexer) || draftAvailable)) lexer.setSelectedItem(keepLexer);
        else if (DRAFT.equals(keepLexer)) lexer.setSelectedItem(DEFAULT);
        if (keepStop != null && (!DRAFT.equals(keepStop) || stopDraftAvailable)) stoplist.setSelectedItem(keepStop);
        else if (DRAFT.equals(keepStop)) stoplist.setSelectedItem(DEFAULT);
    }

    /**
     * Sprachen des MULTI_LEXER, der gerade im Editor offen ist: {Sprache, Sub-Lexer}. Leer = kein MULTI_LEXER;
     * das Sprachfeld bleibt frei beschreibbar.
     */
    void setLanguages(List<String[]> langs) {
        Object keep = language.getEditor().getItem();
        languages.clear();
        if (langs != null) languages.addAll(langs);
        language.removeAllItems();
        language.addItem("");
        for (String[] l : languages) language.addItem(l[0]);
        if (keep != null) language.setSelectedItem(keep);
        compare.setEnabled(!languages.isEmpty());
    }

    /** Wählt einen Lexer vor (gespeicherte Preference oder den Entwurf). */
    void preselectLexer(String item) {
        if (item == null) return;
        for (int i = 0; i < lexer.getItemCount(); i++) {
            if (lexer.getItemAt(i).equalsIgnoreCase(item)) { lexer.setSelectedIndex(i); return; }
        }
    }

    /** Wählt eine Stoplist vor (gespeicherte oder den Entwurf). */
    void preselectStoplist(String item) {
        if (item == null) return;
        for (int i = 0; i < stoplist.getItemCount(); i++) {
            if (stoplist.getItemAt(i).equalsIgnoreCase(item)) { stoplist.setSelectedIndex(i); return; }
        }
    }

    private void run() {
        StudioContext ctx = StudioContext.get();
        final Request q = request();
        if (q == null) return;
        final String text = input.getText();
        Object lv = language.getEditor().getItem();
        final String lang = lv == null ? "" : lv.toString().trim();
        final long t0 = System.currentTimeMillis();
        ctx.run("Text zerlegen", () -> q.tokens(ctx, lang, text), rows -> {
            showTokens();
            List<Object[]> numbered = new ArrayList<>();
            Set<String> distinct = new HashSet<>();
            int n = 1;
            for (Object[] r : rows) {
                numbered.add(new Object[]{n++, r[0], r[1], r[2]});
                distinct.add(String.valueOf(r[0]));
            }
            tokenModel.setRows(numbered);
            showMarked(rows);
            info.setText(String.format("%d Tokens  ·  %d verschieden  ·  %d ms  ·  temporäre Policy %s wurde wieder entfernt",
                    rows.size(), distinct.size(), System.currentTimeMillis() - t0, CtxPreferenceDao.TEST_POLICY));
            SqlLog.ok("Test-Werkbank: " + rows.size() + " Tokens.");
        }, err -> {
            info.setText("Zerlegen fehlgeschlagen – Details im Protokoll.");
            SqlLog.error("Test-Werkbank: " + err.getMessage(), err);
            FDialogs.error(this, "Test-Werkbank", err);
        });
    }

    /** Lexer, Stoplist und ggf. Entwurfs-Skripte für einen Lauf; null = Hinweis wurde schon gezeigt. */
    private Request request() {
        String text = input.getText();
        if (text == null || text.trim().isEmpty()) {
            FDialogs.info(this, "Test-Werkbank", "Bitte einen Beispieltext eingeben.");
            return null;
        }
        if (text.length() > 32000) {
            FDialogs.info(this, "Test-Werkbank", "Der Beispieltext ist zu lang (höchstens 32.000 Zeichen).");
            return null;
        }
        String lx = (String) lexer.getSelectedItem();
        String sl = (String) stoplist.getSelectedItem();
        Request q = new Request();
        if (DRAFT.equals(lx)) {
            Object[] d = draftSource == null ? null : draftSource.get();
            if (d == null) {
                FDialogs.info(this, "Test-Werkbank", "Im Editor ist gerade kein Lexer geöffnet.");
                return null;
            }
            q.lexerDraftLabel = (String) d[0];
            if (MultiLexerSpec.OBJECT.equals(d[0])) {
                @SuppressWarnings("unchecked") List<SubLexerEntry> subs = (List<SubLexerEntry>) d[1];
                q.lexerDraftScript = MultiLexerSpec.createScript(CtxPreferenceDao.TEST_LEXER, subs);
            } else {
                @SuppressWarnings("unchecked") Map<String, String> v = (Map<String, String>) d[1];
                q.lexerDraftScript = PreferenceSpec.createScript(CtxPreferenceDao.TEST_LEXER, (String) d[0], v);
            }
        }
        if (DRAFT.equals(sl)) {
            Object[] d = stopDraftSource == null ? null : stopDraftSource.get();
            if (d == null) {
                FDialogs.info(this, "Test-Werkbank", "Im Editor ist gerade keine Stoplist geöffnet.");
                return null;
            }
            q.stopDraftLabel = (String) d[0];
            @SuppressWarnings("unchecked") List<StopEntry> v = (List<StopEntry>) d[1];
            q.stopDraftScript = StoplistSpec.createScript(CtxPreferenceDao.TEST_STOPLIST, (String) d[0], v);
        }
        q.lexer = DEFAULT.equals(lx) || DRAFT.equals(lx) ? null : lx;
        q.stoplist = sl == null || DEFAULT.equals(sl) || DRAFT.equals(sl) ? null : sl;
        return q;
    }

    private static final class Request {
        String lexer, lexerDraftScript, lexerDraftLabel, stoplist, stopDraftScript, stopDraftLabel;

        List<Object[]> tokens(StudioContext ctx, String language, String text) throws Exception {
            return new CtxPreferenceDao(ctx.getSession()).tokensScripted(lexer, lexerDraftScript, lexerDraftLabel,
                    stoplist, stopDraftScript, stopDraftLabel, language, text);
        }
    }

    private void showTokens() {
        resultTitle.setText("Tokens (POLICY_TOKENS)");
        ((CardLayout) resultCards.getLayout()).show(resultCards, "tokens");
        results.setDividerLocation(0.55);
    }

    /**
     * Sprachvergleich: jede Sprache des MULTI_LEXER einmal. DEFAULT wird ausdrücklich als „DEFAULT“ übergeben –
     * ohne Sprachangabe nimmt POLICY_TOKENS die Sitzungssprache, nicht den DEFAULT-Sub-Lexer.
     */
    private void runAll() {
        if (languages.isEmpty()) return;
        final Request q = request();
        if (q == null) return;
        final String text = input.getText();
        final List<String[]> langs = new ArrayList<>(languages);
        final long t0 = System.currentTimeMillis();
        StudioContext ctx = StudioContext.get();
        ctx.run("Sprachvergleich", () -> {
            Map<String, List<Object[]>> m = new LinkedHashMap<>();
            for (String[] l : langs) m.put(l[0], q.tokens(ctx, l[0], text));
            return m;
        }, m -> {
            Map<String, Set<String>> sets = new LinkedHashMap<>();
            for (Map.Entry<String, List<Object[]>> e : m.entrySet()) {
                Set<String> s = new LinkedHashSet<>();
                for (Object[] r : e.getValue()) s.add(String.valueOf(r[0]));
                sets.put(e.getKey(), s);
            }
            List<Object[]> rows = new ArrayList<>();
            for (String[] l : langs) {
                Set<String> own = new LinkedHashSet<>(sets.get(l[0]));
                for (Map.Entry<String, Set<String>> o : sets.entrySet()) if (!o.getKey().equals(l[0])) own.removeAll(o.getValue());
                List<String> sample = new ArrayList<>(own);
                String only = sample.isEmpty() ? "–" : String.join(", ", sample.subList(0, Math.min(8, sample.size())))
                        + (sample.size() > 8 ? " … (+" + (sample.size() - 8) + ")" : "");
                rows.add(new Object[]{l[0], l[1], m.get(l[0]).size(), sets.get(l[0]).size(), only});
            }
            compareModel.setRows(rows);
            resultTitle.setText("Sprachvergleich – je Sprache derselbe Text");
            ((CardLayout) resultCards.getLayout()).show(resultCards, "compare");
            results.setDividerLocation(0.22);
            showMarked(Collections.<Object[]>emptyList());
            info.setText(String.format("%d Sprachen verglichen  ·  %d ms  ·  temporäre Policy wurde wieder entfernt",
                    langs.size(), System.currentTimeMillis() - t0));
            SqlLog.ok("Test-Werkbank: Sprachvergleich über " + langs.size() + " Sprachen.");
        }, err -> {
            info.setText("Sprachvergleich fehlgeschlagen – Details im Protokoll.");
            SqlLog.error("Test-Werkbank: " + err.getMessage(), err);
            FDialogs.error(this, "Test-Werkbank", err);
        });
    }

    /** Zeigt den Text; indizierte Bereiche hervorgehoben, Rest (Stoppwörter, Satzzeichen) gedimmt. */
    private void showMarked(List<Object[]> tokens) {
        String text = input.getText();
        StyledDocument doc = new DefaultStyledDocument();
        SimpleAttributeSet base = new SimpleAttributeSet();
        StyleConstants.setForeground(base, tokens.isEmpty() ? FTheme.TEXT : FTheme.TEXT_MUTED);
        StyleConstants.setFontFamily(base, FTheme.FONT.getFamily());
        StyleConstants.setFontSize(base, 14);
        try {
            doc.insertString(0, text, base);
            SimpleAttributeSet hit = new SimpleAttributeSet();
            StyleConstants.setForeground(hit, Color.WHITE);
            StyleConstants.setBackground(hit, FTheme.alpha(FTheme.TEAL, 110));
            for (Object[] t : tokens) {
                int off = (int) ((Long) t[1] - 1);
                int len = (int) (long) (Long) t[2];
                if (off >= 0 && len > 0 && off + len <= text.length()) doc.setCharacterAttributes(off, len, hit, false);
            }
        } catch (BadLocationException ignored) {
            // Offsets passen nicht zum Text – Anzeige bleibt ungefärbt
        }
        marked.setStyledDocument(doc);
        marked.setCaretPosition(0);
    }

    private void focusToken() {
        int r = tokenTable.getSelectedModelRow();
        if (r < 0) return;
        Object[] row = tokenModel.getRow(r);
        int off = (int) ((Long) row[2] - 1);
        int len = (int) (long) (Long) row[3];
        if (off >= 0 && off + len <= marked.getDocument().getLength()) {
            marked.requestFocusInWindow();
            marked.select(off, off + len);
        }
    }
}
