package com.dan.ctxstudio.modules.thes;

import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.ThesDraft;
import com.dan.ctxstudio.model.ThesModel;
import com.dan.ctxstudio.model.ThesOp;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Begriffskarte: ein Begriff mit Vorzugsbegriff, Synonymen, Ober-/Unterbegriffen, verwandten Begriffen,
 * Übersetzungen und Scope Note. Änderungen gehen in den Entwurf (Live-DDL, „Speichern“);
 * nur das Umbenennen wirkt sofort.
 */
class TermCard extends JPanel {

    /** Rückrufe ins Modul. */
    interface Host {
        ThesDraft draft();
        void navigate(String key);
        void changed();
        void renameTerm(String key);
        List<String> languages();
    }

    private final Host host;
    private final JLabel title = FLabel.title("Kein Begriff gewählt");
    private final JLabel sub = FLabel.dim(" ");
    private final JLabel snText = FLabel.text(" ");
    private final FButton snBtn = new FButton("Ändern …", FGlyph.GEAR, FButtonVariant.GHOST);
    private final FButton renameBtn = new FButton("Umbenennen …", FGlyph.SCRIPT, FButtonVariant.GHOST);
    private final FButton deleteBtn = new FButton("Begriff löschen", FGlyph.TRASH, FButtonVariant.DANGER);
    private final FButton addBtn = new FButton("Beziehung …", FGlyph.PLUS, FButtonVariant.PRIMARY);
    private final FButton removeBtn = new FButton("Entfernen", FGlyph.TRASH, FButtonVariant.GHOST);
    private final FButton ptBtn = new FButton("Vorzugsbegriff", FGlyph.CHECK, FButtonVariant.GHOST);
    private final FButton gotoBtn = new FButton("", FGlyph.SEARCH, FButtonVariant.GHOST);
    private final FRowTableModel model = new FRowTableModel("Beziehung", "Bedeutung", "Begriff", "Status");
    private final FTable table = new FTable(model);
    private final JLabel hint = FLabel.dim(" ");
    private final List<Object[]> shown = new ArrayList<>();
    private String key;

    TermCard(Host host) {
        super(new BorderLayout(0, 8));
        this.host = host;
        setOpaque(false);
        setBorder(new EmptyBorder(10, 4, 4, 4));

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        JPanel titleRow = new JPanel(new BorderLayout(10, 0));
        titleRow.setOpaque(false);
        titleRow.add(title, BorderLayout.CENTER);
        FToolbar tt = new FToolbar();
        tt.add(renameBtn);
        tt.add(deleteBtn);
        titleRow.add(tt, BorderLayout.EAST);
        JPanel snRow = new JPanel(new BorderLayout(8, 0));
        snRow.setOpaque(false);
        JLabel snLabel = FLabel.dim("Scope Note");
        snLabel.setPreferredSize(new Dimension(74, snLabel.getPreferredSize().height));
        snRow.add(snLabel, BorderLayout.WEST);
        snRow.add(snText, BorderLayout.CENTER);
        snRow.add(snBtn, BorderLayout.EAST);
        for (JComponent c : new JComponent[]{titleRow, sub, snRow}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            head.add(c);
            head.add(Box.createVerticalStrut(4));
        }
        add(head, BorderLayout.NORTH);

        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setAutoCreateRowSorter(false);
        table.setDefaultRenderer(Object.class, new StatusRenderer());
        table.getColumnModel().getColumn(0).setPreferredWidth(80);
        table.getColumnModel().getColumn(1).setPreferredWidth(190);
        table.getColumnModel().getColumn(2).setPreferredWidth(200);
        table.getColumnModel().getColumn(3).setPreferredWidth(70);
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) gotoSelected();
            }
        });
        add(table.wrap(), BorderLayout.CENTER);

        FToolbar tb = new FToolbar();
        tb.add(addBtn);
        tb.add(removeBtn);
        tb.add(ptBtn);
        tb.separator();
        tb.add(gotoBtn);
        JPanel south = new JPanel(new BorderLayout(0, 4));
        south.setOpaque(false);
        south.add(tb, BorderLayout.NORTH);
        south.add(hint, BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);

        renameBtn.setToolTipText("Begriff sofort umbenennen (ALTER_PHRASE … RENAME) – nur ohne ausstehende Änderungen");
        deleteBtn.setToolTipText("Begriff samt seinen Beziehungen löschen (DROP_PHRASE, mit „Speichern“)");
        snBtn.setToolTipText("Scope Note setzen oder ersetzen (ALTER_PHRASE … SN)");
        ptBtn.setToolTipText("Gewähltes Synonym (oder diesen Begriff) zum Vorzugsbegriff des Synonymrings machen");
        gotoBtn.setToolTipText("Zum gewählten Begriff springen (auch per Doppelklick)");
        addBtn.addActionListener(e -> addRelation(null));
        removeBtn.addActionListener(e -> removeOrRestore());
        ptBtn.addActionListener(e -> makePreferred());
        gotoBtn.addActionListener(e -> gotoSelected());
        snBtn.addActionListener(e -> editScopeNote());
        renameBtn.addActionListener(e -> { if (key != null) host.renameTerm(key); });
        deleteBtn.addActionListener(e -> deleteTerm());
        show(null);
    }

    String key() { return key; }

    /** Zeigt einen Begriff (oder nichts) mit dem aktuellen Entwurfsstand. */
    void show(String k) {
        ThesDraft d = host.draft();
        key = d != null && k != null && d.current().has(k) ? k : null;
        shown.clear();
        List<Object[]> rows = new ArrayList<>();
        if (key == null) {
            title.setText(d == null ? "Kein Thesaurus gewählt" : "Kein Begriff gewählt");
            sub.setText(d == null ? " " : "Begriff links wählen oder mit „+“ neu anlegen.");
            snText.setText(" ");
        } else {
            ThesModel m = d.current();
            ThesModel.Term t = m.term(key);
            title.setText(key);
            List<String> parts = new ArrayList<>();
            if (t.qualifier != null) parts.add("Qualifier " + t.qualifier);
            ThesModel.Ring r = m.ring(key);
            if (r != null) {
                parts.add("Synonymring mit " + r.members.size() + " Begriffen"
                        + (r.pt == null ? ", ohne Vorzugsbegriff" : key.equals(r.pt) ? ", dieser ist Vorzugsbegriff" : ", Vorzugsbegriff " + r.pt));
            }
            int up = m.broader(key).size(), down = m.narrower(key).size();
            if (up + down == 0) parts.add("ohne Ober-/Unterbegriff"); else parts.add(up + " Ober-, " + down + " Unterbegriffe");
            if (d.isNew(key)) parts.add("neu (ungespeichert)");
            sub.setText(String.join("  ·  ", parts));
            snText.setText(t.scopeNote == null ? "–" : t.scopeNote + (d.scopeNoteChanged(key) ? "   (geändert)" : ""));
            snText.setForeground(t.scopeNote == null ? FTheme.TEXT_MUTED : d.scopeNoteChanged(key) ? FTheme.TEAL_LIGHT : FTheme.TEXT);
            for (Object[] row : d.rows(key)) {
                ThesModel.Row rr = (ThesModel.Row) row[0];
                shown.add(row);
                String code = rr.isTranslation() ? rr.language : rr.code;
                String meaning = rr.isTranslation() ? "Übersetzung" : ThesModel.meaning(rr.code);
                if ("SYN".equals(rr.code) && rr.target.equals(r == null ? null : r.pt)) meaning = "Synonym, Vorzugsbegriff";
                if ("PT".equals(rr.code) && rr.target.equals(key)) meaning = "Vorzugsbegriff (dieser)";
                rows.add(new Object[]{code, meaning, rr.target, row[1]});
            }
        }
        model.setRows(rows);
        hint.setText(key == null ? " " : rows.isEmpty() ? "Noch keine Beziehungen – mit „Beziehung …“ ergänzen."
                : "Doppelklick springt zum Begriff · Änderungen sammeln sich im Entwurf (Live-DDL).");
        updateButtons();
    }

    private List<Object[]> selectedRows() {
        List<Object[]> l = new ArrayList<>();
        for (int v : table.getSelectedRows()) l.add(shown.get(table.convertRowIndexToModel(v)));
        return l;
    }

    private void updateButtons() {
        ThesDraft d = host.draft();
        boolean has = key != null;
        addBtn.setEnabled(has);
        snBtn.setEnabled(has);
        deleteBtn.setEnabled(has);
        renameBtn.setEnabled(has && d != null && !d.isDirty());
        List<Object[]> sel = selectedRows();
        boolean allRemoved = !sel.isEmpty(), anyRemoved = false;
        for (Object[] r : sel) {
            boolean rem = "entfernt".equals(r[1]);
            allRemoved &= rem;
            anyRemoved |= rem;
        }
        removeBtn.setEnabled(has && !sel.isEmpty() && (allRemoved || !anyRemoved));
        removeBtn.setText(allRemoved ? "Zurückholen" : "Entfernen");
        removeBtn.setGlyph(allRemoved ? FGlyph.REFRESH : FGlyph.TRASH);
        ThesModel.Ring ring = has && d != null ? d.current().ring(key) : null;
        String ptTarget = preferredCandidate();
        ptBtn.setEnabled(ring != null && ptTarget != null && !ptTarget.equals(ring.pt));
        Object[] one = sel.size() == 1 ? sel.get(0) : null;
        gotoBtn.setEnabled(one != null && !((ThesModel.Row) one[0]).isTranslation() && d != null
                && d.current().has(((ThesModel.Row) one[0]).target));
    }

    /** Gewähltes Synonym oder – ohne Auswahl – dieser Begriff. */
    private String preferredCandidate() {
        List<Object[]> sel = selectedRows();
        if (sel.size() == 1) {
            ThesModel.Row r = (ThesModel.Row) sel.get(0)[0];
            if ("SYN".equals(r.code) && !"entfernt".equals(sel.get(0)[1])) return r.target;
            return null;
        }
        return sel.isEmpty() ? key : null;
    }

    // ================================================================== Aktionen

    /** Beziehungsdialog für den gezeigten Begriff, optional mit vorgewähltem Zielbegriff (Shift+Ziehen im Netz). */
    void addRelation(String presetTarget) {
        ThesDraft d = host.draft();
        if (key == null || d == null) return;
        ThesModel m = d.current();
        RelationDialog dlg = new RelationDialog(SwingUtilities.getWindowAncestor(this), m, key, host.languages(), presetTarget);
        if (!dlg.showDialog()) return;
        String code = dlg.code();
        if (RelationDialog.TRANSLATION.equals(code)) {
            String lang = dlg.language();
            String text = m.normalize(dlg.translation());
            if (lang.isEmpty() || text == null || text.isEmpty()) {
                FDialogs.error(this, "Übersetzung", "Sprache und Übersetzung angeben.");
                return;
            }
            List<String> have = m.term(key).translations.get(lang);
            if (have != null && have.contains(text)) {
                FDialogs.info(this, "Übersetzung", "Die Übersetzung " + lang + " „" + text + "“ gibt es schon.");
                return;
            }
            d.add(ThesOp.createTranslation(key, lang, text));
        } else {
            String raw = dlg.target();
            if (raw == null || raw.trim().isEmpty()) {
                FDialogs.error(this, "Beziehung", "Bitte einen Zielbegriff angeben.");
                return;
            }
            String target = m.resolve(raw);
            if (target == null) target = m.normalize(raw);
            if (target.equals(key)) {
                FDialogs.error(this, "Beziehung", "Ein Begriff kann nicht mit sich selbst verbunden werden.");
                return;
            }
            if (exists(m, code, target)) {
                FDialogs.info(this, "Beziehung", key + " " + code + " " + target + " gibt es schon.");
                return;
            }
            d.add(ThesOp.createRelation(key, code, target));
        }
        host.changed();
    }

    private boolean exists(ThesModel m, String code, String target) {
        String kind = ThesModel.kindOf(code);
        if (kind != null) return code.startsWith("BT") ? m.hasHier(target, key, kind) : m.hasHier(key, target, kind);
        if ("RT".equals(code)) return m.hasRelated(key, target);
        if ("SYN".equals(code)) return m.has(target) && m.sameRing(key, target);
        return false;
    }

    private void removeOrRestore() {
        ThesDraft d = host.draft();
        if (key == null || d == null) return;
        List<Object[]> sel = selectedRows();
        if (sel.isEmpty()) return;
        boolean restore = "entfernt".equals(sel.get(0)[1]);
        for (Object[] row : sel) {
            ThesModel.Row r = (ThesModel.Row) row[0];
            if ("entfernt".equals(row[1]) != restore) continue;
            if (r.isTranslation()) {
                d.add(restore ? ThesOp.createTranslation(key, r.language, r.target) : ThesOp.dropTranslation(key, r.language, r.target));
            } else if ("PT".equals(r.code)) {
                d.add(restore ? ThesOp.setPreferred(r.target) : ThesOp.dropPreferred(r.target));
            } else if ("SYN".equals(r.code)) {
                // das Synonym verlässt den Ring (DROP_RELATION mit dem Synonym als Phrase)
                d.add(restore ? ThesOp.createRelation(r.target, "SYN", key) : ThesOp.dropRelation(r.target, "SYN", key));
            } else {
                d.add(restore ? ThesOp.createRelation(key, r.code, r.target) : ThesOp.dropRelation(key, r.code, r.target));
            }
        }
        host.changed();
    }

    private void makePreferred() {
        ThesDraft d = host.draft();
        String t = preferredCandidate();
        if (d == null || t == null) return;
        d.add(ThesOp.setPreferred(t));
        host.changed();
    }

    private void gotoSelected() {
        List<Object[]> sel = selectedRows();
        if (sel.size() != 1) return;
        ThesModel.Row r = (ThesModel.Row) sel.get(0)[0];
        ThesDraft d = host.draft();
        if (r.isTranslation() || d == null || !d.current().has(r.target)) return;
        host.navigate(r.target);
    }

    private void editScopeNote() {
        ThesDraft d = host.draft();
        if (key == null || d == null) return;
        String old = d.current().term(key).scopeNote;
        String s = FDialogs.input(this, "Scope Note – " + key, "Erläuterung zum Begriff (Oracle speichert sie unverändert):", old);
        if (s == null) return;
        s = s.trim();
        if (s.isEmpty()) {
            FDialogs.error(this, "Scope Note", "Eine Scope Note lässt sich nur ersetzen, nicht löschen –\n"
                    + "ALTER_PHRASE … SN verlangt einen Text (DRG-10101).");
            return;
        }
        if (s.equals(old)) return;
        d.add(ThesOp.setScopeNote(key, s));
        host.changed();
    }

    private void deleteTerm() {
        ThesDraft d = host.draft();
        if (key == null || d == null) return;
        String k = key;
        if (d.isNew(k)) {
            d.dropTerm(k);
        } else {
            int n = d.current().rows(k).size();
            if (!FDialogs.confirm(this, "Begriff löschen", "Begriff " + k + (n > 0 ? " mit " + n + (n == 1 ? " Beziehung" : " Beziehungen") : "")
                    + " löschen?\nDas geschieht erst mit „Speichern“ (DROP_PHRASE).", "Löschen", true)) return;
            d.dropTerm(k);
        }
        host.navigate(null);
        host.changed();
    }

    // ================================================================== Darstellung

    private final class StatusRenderer extends FTableStyler.StripeRenderer {
        StatusRenderer() {
            new FTableStyler().super();
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, value, sel, focus, row, col);
            int mr = t.convertRowIndexToModel(row);
            Object status = mr < model.getRowCount() ? model.getValueAt(mr, 3) : null;
            if ("entfernt".equals(status)) {
                l.setForeground(FTheme.TEXT_MUTED);
                l.setText("<html><s>" + esc(String.valueOf(value)) + "</s></html>");
            } else if ("neu".equals(status)) {
                l.setForeground(sel ? Color.WHITE : FTheme.TEAL_LIGHT);
            } else if (col == 0) {
                l.setForeground(sel ? Color.WHITE : FTheme.TEXT_DIM);
            }
            return l;
        }
    }

    static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
