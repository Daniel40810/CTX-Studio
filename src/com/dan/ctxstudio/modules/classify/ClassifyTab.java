package com.dan.ctxstudio.modules.classify;

import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.model.RuleIndex;
import com.dan.ctxstudio.ui.FComboBox;
import java.awt.*;
import java.util.List;
import java.util.Map;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Gemeinsame Basis der Reiter im Klassifikations-Modul. */
abstract class ClassifyTab extends JPanel {

    /** Was ein Reiter vom Modul braucht. */
    interface Host {
        CtxClassifyDao dao();
        RuleIndex current();
        List<CtxClassifyDao.Source> sources();
        /** Quelle aus den Auswertungs-Einstellungen des Klassifikators, sonst die erste brauchbare. */
        CtxClassifyDao.Source defaultSource();
        Map<Long, String> names();
        ClassifySettings settings();
        /** Live-DDL des Reiters hat sich geändert. */
        void scriptChanged(ClassifyTab tab);
        /** Klassifikatoren und Cluster-Ergebnisse neu laden, danach auswählen. */
        void reload(String selectIndex, Runnable after);
        void openDoc(CtxClassifyDao.Source s, String key, String query);
        void openQuery(String index, String query);
        void showMatches(CtxClassifyDao.Source s, String key);
        void showEvaluation(boolean run);
        void namesChanged();
        void rulesChanged();
    }

    protected final Host host;

    ClassifyTab(Host host) {
        super(new BorderLayout(0, 8));
        this.host = host;
        setOpaque(false);
        setBorder(new EmptyBorder(10, 4, 4, 4));
    }

    /** Ein anderer Klassifikator wurde gewählt (oder keiner). */
    void classifierChanged() { }

    /** Die Liste der Dokumentquellen wurde neu geladen. */
    void sourcesChanged() { }

    /** Inhalt der Live-DDL für diesen Reiter. */
    abstract String script();

    /** Kurzer Hinweis unter der Live-DDL. */
    String hint() { return " "; }

    /** Reiter wird sichtbar. */
    void shown() { }

    // -------------------------------------------------------------- Helfer

    String catLabel(Long id) {
        if (id == null) return "–";
        String n = host.names().get(id);
        return n == null ? String.valueOf(id) : id + " · " + n;
    }

    /** Quellen-Combo füllen, gewünschte Quelle (oder die bisherige) wieder wählen. */
    static void fillSources(FComboBox<CtxClassifyDao.Source> combo, List<CtxClassifyDao.Source> list, String prefer) {
        Object keep = combo.getSelectedItem();
        String want = prefer != null ? prefer : keep == null ? null : keep.toString();
        combo.removeAllItems();
        CtxClassifyDao.Source pick = null;
        for (CtxClassifyDao.Source s : list) {
            combo.addItem(s);
            if (s.index.equals(want)) pick = s;
        }
        if (pick == null) {
            for (CtxClassifyDao.Source s : list) if (s.labeled && s.directText() && s.key != null) { pick = s; break; }
        }
        if (pick == null) {
            for (CtxClassifyDao.Source s : list) if (s.directText() && s.key != null) { pick = s; break; }
        }
        if (pick != null) combo.setSelectedItem(pick);
    }

    static JPanel row(Component... cs) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(0, -8, 0, 0));
        for (Component c : cs) p.add(c);
        return p;
    }

    static <T extends JComponent> T width(T c, int w) {
        c.setPreferredSize(new Dimension(w, c.getPreferredSize().height));
        return c;
    }

    static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
