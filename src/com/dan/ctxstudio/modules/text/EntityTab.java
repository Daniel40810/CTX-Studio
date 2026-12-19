package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.dal.CtxEntityDao;
import com.dan.ctxstudio.model.EntityDictionary;
import com.dan.ctxstudio.model.EntityDraft;
import com.dan.ctxstudio.model.EntityPolicy;
import java.awt.*;
import java.util.List;
import java.util.Set;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Gemeinsame Basis der Reiter für Extraktions-Policies. */
abstract class EntityTab extends JPanel {

    interface Host {
        CtxEntityDao dao();
        EntityPolicy current();
        EntityDraft draft();
        /** Arbeitsstand des Wörterbuchs (Studio-Kopie plus ungeladene Änderungen). */
        EntityDictionary dictionary();
        /** Stand, der zuletzt nach Oracle geladen wurde (Studio-Kopie) – null, wenn unbekannt. */
        EntityDictionary loadedDictionary();
        void dictionaryLoaded(EntityDictionary d);
        void draftChanged();
        void scriptChanged(EntityTab tab);
        List<CtxClassifyDao.Source> sources();
        /** Bekannte Entitätstypen (Regeln, Stopp-Entitäten, Wörterbuch, Oracle). */
        Set<String> knownTypes();
        void reload(String select, Runnable after);
        String schema();
    }

    /** Von Oracle mitgelieferte Typen (Doku 21c, Tabelle 10-1). */
    static final String[] SUPPLIED_TYPES = {"building", "city", "company", "country", "currency", "date", "day", "email_address", "geo_political",
        "holiday", "location_other", "month", "non_profit", "organization_other", "percent", "person_jobtitle", "person_name", "person_other",
        "phone_number", "postal_address", "product", "region", "ssn", "state", "time_duration", "tod", "url", "zip_code"};

    protected final Host host;

    EntityTab(Host host) {
        super(new BorderLayout(0, 8));
        this.host = host;
        setOpaque(false);
        setBorder(new EmptyBorder(10, 4, 4, 4));
    }

    /** Andere Policy gewählt (oder keine) bzw. nach dem Speichern neu geladen. */
    void policyChanged() { }

    /** Der Entwurf wurde verworfen oder von außen geändert. */
    void draftReset() { }

    void sourcesChanged() { }

    void shown() { }

    abstract String script();

    String hint() { return " "; }

    static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static String statusLabel(String oracle) {
        if (oracle == null) return "";
        switch (oracle) {
            case "compiled": return "";
            case "not compiled": return "nicht kompiliert";
            case "to be deleted": return "wird gelöscht";
            case "subset": return "Teilmenge";
            default: return oracle;
        }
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

    static JPanel labeled(String label, int w, JComponent c) {
        JPanel p = new JPanel(new BorderLayout(8, 0));
        p.setOpaque(false);
        p.add(width(com.dan.ctxstudio.ui.FLabel.dim(label), w), BorderLayout.WEST);
        p.add(c, BorderLayout.CENTER);
        return p;
    }
}
