package com.dan.ctxstudio.modules.index;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.dal.CtxCatalogDao;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.*;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionListener;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Wizard für CONTEXT/CTXCAT/CTXRULE-Indizes mit Live-DDL-Vorschau. */
public class CreateIndexWizard extends FDialog {

    private static final String DEFAULT = "(Standard)";
    private static final String NONE = "(keine)";
    /** Hinweise brechen in dieser Breite um – einzeilig machten sie das Formular breiter als seinen Bereich. */
    private static final String WRAP = "<html><div style='width:320px'>";
    /** Längster üblicher Name; längere kürzt das Feld, statt das Formular zu verbreitern. */
    private static final String WIDEST = "CTXSYS.JSONREST_GERMAN_DIN_LEXER";

    private final FTextField name = new FTextField("", 24);
    private final FComboBox<CtxIndexType> type = new FComboBox<>(CtxIndexType.values());
    private final JLabel typeInfo = FLabel.dim(" ");
    private final FComboBox<String> table = new FComboBox<>();
    private final FComboBox<String> column = new FComboBox<>();
    private final FComboBox<String> languageColumn = new FComboBox<>();
    private final FComboBox<String> formatColumn = new FComboBox<>();
    private final FComboBox<String> charsetColumn = new FComboBox<>();
    private final JLabel columnInfo = FLabel.dim(" ");
    private final Set<String> multiLexers = new HashSet<>();
    private final Map<String, FComboBox<String>> prefs = new LinkedHashMap<>();
    private final FComboBox<SyncMode> sync = new FComboBox<>(SyncMode.values());
    private final FTextField interval = new FTextField("SYSDATE+1/24");
    private final FTextField memory = new FTextField("");
    private final FTextField parallel = new FTextField("");
    private final FCheckBox transactional = new FCheckBox("TRANSACTIONAL (Abfragen sehen ungesyncte Änderungen)");
    private final FCheckBox nopopulate = new FCheckBox("NOPOPULATE (leer anlegen, später befüllen)");
    private final FCheckBox online = new FCheckBox("ONLINE anlegen");
    private final FTextField extra = new FTextField("");
    private final FCodeEditor preview = new FCodeEditor();
    private final Map<String, String> columnTypes = new HashMap<>();
    private String ddl;
    /** Zuletzt vorgeschlagener Indexname; solange er unverändert im Feld steht, folgt er der Tabelle. */
    private String suggested = "";

    public CreateIndexWizard(Window owner, List<String> tables, Map<String, List<String>> prefsByClass) {
        super(owner, "Neuer Oracle-Text-Index");
        setLogo(FGlyph.PLUS);
        for (String t : tables) table.addItem(t);
        List<String> ml = prefsByClass.get("MULTI_LEXER");
        if (ml != null) for (String s : ml) multiLexers.add(s.toUpperCase(Locale.ROOT));
        for (FComboBox<String> cb : Arrays.asList(languageColumn, formatColumn, charsetColumn)) cb.addItem(NONE);
        String[][] classes = {{"DATASTORE", "Datastore"}, {"FILTER", "Filter"}, {"LEXER", "Lexer"}, {"WORDLIST", "Wordlist"},
                {"STOPLIST", "Stoplist"}, {"SECTION_GROUP", "Section Group"}, {"STORAGE", "Storage"}};

        for (FComboBox<String> cb : Arrays.asList(table, column, languageColumn, formatColumn, charsetColumn)) cb.setPrototypeDisplayValue(WIDEST);
        name.setPlaceholder("z. B. DOCS_TXT_IDX");
        memory.setPlaceholder("z. B. 100M");
        parallel.setPlaceholder("Grad, z. B. 4");
        extra.setPlaceholder("weitere PARAMETERS, z. B. POPULATE");
        interval.setPlaceholder("SYSDATE+1/24");

        Forms f = new Forms()
                .caption("1 · Basis")
                .add("Indexname", name)
                .add("Indextyp", type)
                .full(typeInfo)
                .add("Tabelle / View", table)
                .add("Textspalte", column)
                .caption("2 · Preferences");
        for (String[] c : classes) {
            FComboBox<String> cb = new FComboBox<>();
            cb.setPrototypeDisplayValue(WIDEST);
            cb.addItem(DEFAULT);
            List<String> items = prefsByClass.get(c[0]);
            if (items != null) for (String s : items) cb.addItem(s);
            prefs.put(c[0], cb);
            f.add(c[1], cb);
        }
        f.caption("3 · Spalten je Dokument")
                .add("Sprachspalte", languageColumn)
                .add("Formatspalte", formatColumn)
                .add("Zeichensatz", charsetColumn)
                .full(columnInfo)
                .caption("4 · Synchronisation & Optionen")
                .add("Sync", sync)
                .add("Intervall", interval)
                .add("Memory", memory)
                .add("Parallel", parallel)
                .full(transactional)
                .full(nopopulate)
                .full(online)
                .add("Extra", extra);

        JPanel form = f.panel();
        FScrollPane formScroll = new FScrollPane(form);
        formScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        formScroll.setBorder(null);
        formScroll.getViewport().setBackground(FTheme.BG);
        formScroll.setPreferredSize(new Dimension(470, 600));
        form.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 12));

        FGlassPanel right = new FGlassPanel("DDL-Vorschau (live)", FGlyph.SCRIPT);
        preview.setEditable(false);
        right.add(preview.wrap(), BorderLayout.CENTER);
        right.setPreferredSize(new Dimension(520, 600));

        JPanel body = new JPanel(new BorderLayout(14, 0));
        body.setOpaque(false);
        body.add(formScroll, BorderLayout.WEST);
        body.add(right, BorderLayout.CENTER);
        getBody().add(body);

        addButton("DDL kopieren", FButtonVariant.GHOST, e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(buildSpec().toDdl() + ";"), null);
        });
        addButton("Abbrechen", FButtonVariant.GHOST, e -> close(false));
        FButton ok = addButton("Index anlegen", FButtonVariant.PRIMARY, e -> {
            if (name.getText().trim().isEmpty() || column.getSelectedItem() == null) {
                FDialogs.error(this, "Unvollständig", "Bitte Indexname, Tabelle und Spalte angeben.");
                return;
            }
            if (multiLexerChosen() && col(languageColumn) == null && type.getSelectedItem() == CtxIndexType.CONTEXT) {
                FDialogs.error(this, "Sprachspalte fehlt", "Ein MULTI_LEXER braucht eine Sprachspalte – sie sagt je Dokument, welcher Sub-Lexer greift.");
                return;
            }
            ddl = buildSpec().toDdl();
            close(true);
        });
        getRootPane().setDefaultButton(ok);

        ActionListener upd = e -> refresh();
        type.addActionListener(upd);
        sync.addActionListener(upd);
        column.addActionListener(upd);
        for (FComboBox<String> cb : prefs.values()) cb.addActionListener(upd);
        for (FComboBox<String> cb : Arrays.asList(languageColumn, formatColumn, charsetColumn)) cb.addActionListener(upd);
        prefs.get("LEXER").addActionListener(e -> suggestLanguageColumn());
        for (AbstractButton b : new AbstractButton[]{transactional, nopopulate, online}) b.addActionListener(upd);
        DocumentListener dl = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refresh(); }
            @Override public void removeUpdate(DocumentEvent e) { refresh(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        };
        for (FTextField t : new FTextField[]{name, interval, memory, parallel, extra}) t.getDocument().addDocumentListener(dl);
        table.addActionListener(e -> loadColumns());
        if (table.getItemCount() > 0) loadColumns();
        refresh();
    }

    private void loadColumns() {
        final String t = (String) table.getSelectedItem();
        if (t == null) return;
        StudioContext.get().run("Spalten von " + t, () -> new CtxCatalogDao(StudioContext.get().getSession()).columns(t), cols -> {
            column.removeAllItems();
            columnTypes.clear();
            for (FComboBox<String> cb : Arrays.asList(languageColumn, formatColumn, charsetColumn)) {
                cb.removeAllItems();
                cb.addItem(NONE);
                for (String[] c : cols) if (c[1].contains("CHAR")) cb.addItem(c[0]);
            }
            String best = null;
            for (String[] c : cols) {
                column.addItem(c[0]);
                columnTypes.put(c[0], c[1]);
                if (best == null && (c[1].contains("CLOB") || c[1].contains("BLOB") || c[1].contains("BFILE") || c[1].contains("XMLTYPE"))) best = c[0];
            }
            if (best == null) for (String[] c : cols) if (c[1].contains("CHAR")) { best = c[0]; break; }
            if (best != null) column.setSelectedItem(best);
            suggestName(t);
            suggestLanguageColumn();
            refresh();
        });
    }

    /** Schlägt einen Namen zur Tabelle vor; ein selbst eingetragener bleibt stehen. */
    private void suggestName(String t) {
        String now = name.getText().trim();
        if (!now.isEmpty() && !now.equals(suggested)) return;
        suggested = t.length() > 22 ? t.substring(0, 22) + "_IDX" : t + "_TXT_IDX";
        name.setText(suggested);
    }

    private void refresh() {
        CtxIndexType t = (CtxIndexType) type.getSelectedItem();
        typeInfo.setText(WRAP + (t == null ? "" : t.description) + "</div></html>");
        boolean ctx = t == CtxIndexType.CONTEXT;
        prefs.get("FILTER").setEnabled(ctx);
        prefs.get("SECTION_GROUP").setEnabled(t != CtxIndexType.CTXCAT);
        sync.setEnabled(ctx);
        interval.setEnabled(ctx && sync.getSelectedItem() == SyncMode.EVERY);
        transactional.setEnabled(ctx);
        nopopulate.setEnabled(ctx);
        online.setEnabled(ctx);
        for (FComboBox<String> cb : Arrays.asList(languageColumn, formatColumn, charsetColumn)) cb.setEnabled(ctx);
        boolean multi = multiLexerChosen();
        if (!ctx) columnInfo.setText("Nur für CONTEXT-Indizes.");
        else if (multi && col(languageColumn) == null) {
            columnInfo.setForeground(FTheme.ERROR);
            columnInfo.setText("MULTI_LEXER gewählt – bitte eine Sprachspalte angeben.");
        } else {
            columnInfo.setForeground(FTheme.TEXT_MUTED);
            columnInfo.setText(WRAP + (multi ? "Die Sprachspalte wählt je Dokument den Sub-Lexer; leer oder unbekannt = DEFAULT."
                    : "Optional: Sprache für MULTI_LEXER/AUTO_LEXER, Format TEXT/BINARY/IGNORE, Zeichensatz je Dokument.") + "</div></html>");
        }
        String col = (String) column.getSelectedItem();
        String ct = col == null ? null : columnTypes.get(col);
        StringBuilder sb = new StringBuilder(buildSpec().toDdl()).append(";");
        if (ct != null) sb.append("\n\n-- Spaltentyp: ").append(ct);
        if (ct != null && ct.contains("BLOB") && prefs.get("FILTER").getSelectedItem() == DEFAULT) {
            sb.append("\n-- Tipp: Für Binärdokumente FILTER CTXSYS.AUTO_FILTER wählen.");
        }
        if (multi && col(languageColumn) == null && ctx) sb.append("\n-- Achtung: MULTI_LEXER ohne Sprachspalte – Oracle verweigert das Anlegen.");
        preview.setText(sb.toString());
        preview.setCaretPosition(0); // sonst rollt die Vorschau an das Ende der letzten Zeile
    }

    private IndexSpec buildSpec() {
        IndexSpec s = new IndexSpec();
        s.name = name.getText().trim();
        s.type = (CtxIndexType) type.getSelectedItem();
        s.table = table.getSelectedItem() == null ? "" : (String) table.getSelectedItem();
        s.column = column.getSelectedItem() == null ? "" : (String) column.getSelectedItem();
        s.datastore = pref("DATASTORE");
        s.filter = pref("FILTER");
        s.lexer = pref("LEXER");
        s.wordlist = pref("WORDLIST");
        s.stoplist = pref("STOPLIST");
        s.sectionGroup = pref("SECTION_GROUP");
        s.storage = pref("STORAGE");
        s.languageColumn = col(languageColumn);
        s.formatColumn = col(formatColumn);
        s.charsetColumn = col(charsetColumn);
        s.syncMode = (SyncMode) sync.getSelectedItem();
        s.syncInterval = interval.getText();
        s.memory = memory.getText();
        try {
            s.parallel = parallel.getText().trim().isEmpty() ? 0 : Integer.parseInt(parallel.getText().trim());
        } catch (NumberFormatException e) {
            s.parallel = 0;
        }
        s.transactional = transactional.isSelected();
        s.nopopulate = nopopulate.isSelected();
        s.online = online.isSelected();
        s.extra = extra.getText();
        return s;
    }

    private String pref(String cls) {
        Object v = prefs.get(cls).getSelectedItem();
        return v == null || DEFAULT.equals(v) ? null : v.toString();
    }

    private static String col(FComboBox<String> cb) {
        Object v = cb.getSelectedItem();
        return v == null || NONE.equals(v) ? null : v.toString();
    }

    private boolean multiLexerChosen() {
        String l = pref("LEXER");
        return l != null && multiLexers.contains(l.toUpperCase(Locale.ROOT));
    }

    /** Bei MULTI_LEXER eine naheliegende Sprachspalte vorschlagen (LANG, LANGUAGE, SPRACHE …). */
    private void suggestLanguageColumn() {
        if (!multiLexerChosen() || col(languageColumn) != null) return;
        for (int i = 0; i < languageColumn.getItemCount(); i++) {
            String c = languageColumn.getItemAt(i).toUpperCase(Locale.ROOT);
            if (c.equals("LANG") || c.contains("LANGUAGE") || c.contains("SPRACHE") || c.endsWith("_LANG")) {
                languageColumn.setSelectedIndex(i);
                return;
            }
        }
    }

    public String getDdl() { return ddl; }

    /** Wählt eine Preference vor (z. B. aus dem Preferences-Baukasten), Klasse wie DATASTORE oder LEXER. */
    public void preselect(String prefClass, String qualified) {
        FComboBox<String> cb = prefs.get(prefClass);
        if (cb == null || qualified == null) return;
        for (int i = 0; i < cb.getItemCount(); i++) {
            if (qualified.equalsIgnoreCase(cb.getItemAt(i))) { cb.setSelectedIndex(i); return; }
        }
    }
}
