package com.dan.ctxstudio.modules.console;

import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.app.StudioModule;
import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.dal.SqlRunner;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.icons.FIcon;
import com.dan.ctxstudio.model.SqlResult;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** SQL-Konsole mit Syntax-Highlighting, Ergebnistabelle, DBMS_OUTPUT, CSV-Export und CTX-Snippets. */
public class SqlConsoleModule implements StudioModule {

    private static final String[][] SNIPPETS = {
            {"Indizes", "SELECT idx_name, idx_table, idx_text_name, idx_status, idx_docid_count, idx_sync_type\n  FROM ctx_user_indexes\n ORDER BY idx_name"},
            {"Pending", "SELECT pnd_index_name, COUNT(*) AS pending, MIN(pnd_timestamp) AS seit\n  FROM ctx_user_pending\n GROUP BY pnd_index_name"},
            {"Fehler", "SELECT err_index_name, err_timestamp, err_textkey, err_text\n  FROM ctx_user_index_errors\n ORDER BY err_timestamp DESC"},
            {"Preferences", "SELECT pre_owner, pre_name, pre_class, pre_object\n  FROM ctx_preferences\n WHERE pre_owner IN (USER, 'CTXSYS')\n ORDER BY pre_class, pre_name"},
            {"Lexer DE", "BEGIN\n  ctx_ddl.create_preference('MY_GERMAN_LEXER', 'BASIC_LEXER');\n  ctx_ddl.set_attribute('MY_GERMAN_LEXER', 'COMPOSITE', 'GERMAN');\n"
                    + "  ctx_ddl.set_attribute('MY_GERMAN_LEXER', 'ALTERNATE_SPELLING', 'GERMAN');\n  ctx_ddl.set_attribute('MY_GERMAN_LEXER', 'MIXED_CASE', 'NO');\n  ctx_ddl.set_attribute('MY_GERMAN_LEXER', 'INDEX_THEMES', 'NO');\nEND;"},
            {"Wordlist", "BEGIN\n  ctx_ddl.create_preference('MY_WORDLIST', 'BASIC_WORDLIST');\n  ctx_ddl.set_attribute('MY_WORDLIST', 'STEMMER', 'GERMAN');\n"
                    + "  ctx_ddl.set_attribute('MY_WORDLIST', 'FUZZY_MATCH', 'GERMAN');\n  ctx_ddl.set_attribute('MY_WORDLIST', 'PREFIX_INDEX', 'TRUE');\n  ctx_ddl.set_attribute('MY_WORDLIST', 'SUBSTRING_INDEX', 'TRUE');\nEND;"},
            {"Stoplist", "BEGIN\n  ctx_ddl.create_stoplist('MY_STOPLIST', 'BASIC_STOPLIST');\n  ctx_ddl.add_stopword('MY_STOPLIST', 'und');\n  ctx_ddl.add_stopword('MY_STOPLIST', 'oder');\nEND;"},
            {"Top-Tokens", "SELECT token_text, SUM(token_count) AS docs\n  FROM \"DR$MY_INDEX$I\"\n GROUP BY token_text\n ORDER BY docs DESC\n FETCH FIRST 50 ROWS ONLY"},
            {"DBMS_OUTPUT", "BEGIN\n  FOR i IN (SELECT idx_name, idx_docid_count FROM ctx_user_indexes ORDER BY idx_name) LOOP\n"
                    + "    dbms_output.put_line(i.idx_name || ': ' || i.idx_docid_count || ' Dokumente');\n  END LOOP;\nEND;"},
    };

    private final JPanel view = new JPanel(new BorderLayout());
    private final FCodeEditor editor = new FCodeEditor();
    private final FRowTableModel resultModel = new FRowTableModel("Ergebnis");
    private final FTable resultTable = new FTable(resultModel);
    private final JTextArea output = new JTextArea();
    private final JTabbedPane tabs = FTabbedPaneUI.create();
    private final JLabel info = FLabel.dim("Strg+Enter: Statement unter dem Cursor bzw. Auswahl ausführen.");
    private final FTextField maxRows = new FTextField("500", 5);
    private final FCheckBox dbmsOut = new FCheckBox("DBMS_OUTPUT");
    private SqlRunner runner;

    public SqlConsoleModule() {
        view.setOpaque(false);
        view.setBorder(new EmptyBorder(16, 18, 12, 18));
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        JPanel t = new JPanel(new BorderLayout(0, 2));
        t.setOpaque(false);
        t.add(FLabel.hero("SQL-Konsole"), BorderLayout.NORTH);
        t.add(FLabel.dim("Freies SQL & PL/SQL — mit Oracle-Text-Vorlagen"), BorderLayout.CENTER);
        head.add(t, BorderLayout.WEST);
        FToolbar tb = new FToolbar();
        FButton run = new FButton("Ausführen", FGlyph.PLAY, FButtonVariant.PRIMARY);
        run.addActionListener(e -> execute());
        FButton cancel = new FButton("Abbrechen", FGlyph.CLOSE, FButtonVariant.DANGER);
        cancel.addActionListener(e -> { if (runner != null) runner.cancel(); });
        FButton csv = new FButton("CSV", FGlyph.EXPORT, FButtonVariant.GHOST);
        csv.addActionListener(e -> exportCsv());
        tb.add(FLabel.caption("Max. Zeilen"));
        tb.add(maxRows);
        dbmsOut.setSelected(true);
        tb.add(dbmsOut);
        tb.add(run);
        tb.add(cancel);
        tb.add(csv);
        head.add(tb, BorderLayout.EAST);
        view.add(head, BorderLayout.NORTH);

        FGlassPanel edCard = new FGlassPanel("Editor", FGlyph.CONSOLE);
        editor.setText("-- Oracle Text Übersicht\nSELECT idx_name, idx_table, idx_status, idx_docid_count\n  FROM ctx_user_indexes\n ORDER BY idx_name\n");
        editor.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), "run");
        editor.getActionMap().put("run", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { execute(); }
        });
        edCard.add(editor.wrap(), BorderLayout.CENTER);
        FToolbar snip = new FToolbar();
        snip.add(FLabel.caption("Vorlagen"));
        for (String[] s : SNIPPETS) {
            FButton b = new FButton(s[0]);
            b.setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD));
            b.setMargin(new Insets(2, 10, 2, 10));
            b.addActionListener(e -> {
                String cur = editor.getText();
                editor.setText(cur + (cur.endsWith("\n\n") ? "" : cur.endsWith("\n") ? "\n" : "\n\n") + s[1] + "\n");
                editor.setCaretPosition(editor.getDocument().getLength() - 1);
                editor.requestFocusInWindow();
            });
            snip.add(b);
        }
        edCard.add(snip, BorderLayout.SOUTH);

        output.setEditable(false);
        output.setFont(FTheme.mono(12f));
        output.setBackground(new Color(0x0B0F14));
        output.setForeground(FTheme.TEXT);
        output.setMargin(new Insets(8, 10, 8, 10));
        resultTable.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        tabs.addTab("Ergebnis", resultTable.wrap());
        tabs.addTab("Ausgabe", new FScrollPane(output));
        FGlassPanel resCard = new FGlassPanel();
        resCard.add(tabs, BorderLayout.CENTER);
        info.setBorder(new EmptyBorder(6, 2, 0, 0));
        resCard.add(info, BorderLayout.SOUTH);

        FSplitPane split = new FSplitPane(JSplitPane.VERTICAL_SPLIT, edCard, resCard);
        split.setResizeWeight(0.45);
        split.setInitialRatio(0.45);
        JPanel c = new JPanel(new BorderLayout());
        c.setOpaque(false);
        c.setBorder(new EmptyBorder(12, 0, 0, 0));
        c.add(split, BorderLayout.CENTER);
        view.add(c, BorderLayout.CENTER);
    }

    private void execute() {
        final String sql = editor.getStatementAtCaret();
        if (sql.isEmpty()) return;
        if (runner == null && StudioContext.get().isConnected()) runner = new SqlRunner(StudioContext.get().getSession());
        int m;
        try { m = Math.max(1, Integer.parseInt(maxRows.getText().trim())); } catch (NumberFormatException e) { m = 500; }
        final int max = m;
        final boolean out = dbmsOut.isSelected();
        StudioContext.get().run("SQL ausführen", () -> runner.run(sql, max, out), r -> show(r), err -> {
            output.setForeground(FTheme.ERROR);
            output.setText(err.getMessage());
            tabs.setSelectedIndex(1);
            info.setText("Fehler.");
        });
    }

    private void show(SqlResult r) {
        output.setForeground(FTheme.TEXT);
        if (r.query) {
            resultModel.setColumns(r.columns.toArray(new String[0]));
            resultModel.setRows(r.rows);
            for (int i = 0; i < resultTable.getColumnCount(); i++) {
                resultTable.getColumnModel().getColumn(i).setPreferredWidth(Math.max(90, Math.min(360, r.columns.get(i).length() * 11 + 40)));
            }
            tabs.setSelectedIndex(0);
            info.setText(r.rows.size() + " Zeilen" + (r.truncated ? " (gekürzt)" : "") + "  ·  " + r.millis + " ms");
        } else {
            info.setText((r.updateCount >= 0 ? r.updateCount + " Zeilen betroffen" : "Ausgeführt") + "  ·  " + r.millis + " ms");
        }
        String o = (r.query ? "" : "Statement ausgeführt in " + r.millis + " ms.\n") + (r.dbmsOutput != null ? "\n-- DBMS_OUTPUT --\n" + r.dbmsOutput : "");
        output.setText(o);
        if (!r.query) tabs.setSelectedIndex(1);
    }

    private void exportCsv() {
        if (resultModel.getRowCount() == 0) return;
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("ergebnis.csv"));
        if (fc.showSaveDialog(view) != JFileChooser.APPROVE_OPTION) return;
        try (Writer w = new OutputStreamWriter(new FileOutputStream(fc.getSelectedFile()), StandardCharsets.UTF_8)) {
            w.write('\uFEFF');
            String[] cols = new String[resultModel.getColumnCount()];
            for (int i = 0; i < cols.length; i++) cols[i] = csv(resultModel.getColumnName(i));
            w.write(String.join(";", cols) + "\r\n");
            for (int r = 0; r < resultModel.getRowCount(); r++) {
                Object[] row = resultModel.getRow(r);
                String[] cells = Arrays.stream(row).map(o -> csv(o == null ? "" : o.toString())).toArray(String[]::new);
                w.write(String.join(";", cells) + "\r\n");
            }
        } catch (IOException ex) {
            FDialogs.error(view, "CSV-Export", ex);
        }
    }

    private static String csv(String s) {
        return s.contains(";") || s.contains("\"") || s.contains("\n") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }

    @Override public String getId() { return "console"; }
    @Override public String getTitle() { return "SQL-Konsole"; }
    @Override public FIcon getGlyph() { return FGlyph.CONSOLE; }
    @Override public JComponent getView() { return view; }

    @Override
    public void sessionChanged(CtxSession s) {
        runner = s == null ? null : new SqlRunner(s);
    }
}
