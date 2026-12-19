package com.dan.ctxstudio.ui;

import com.dan.ctxstudio.icons.FIcon;

/** Eintrag der {@link FNavRail}. */
public class FNavItem {

    private final String id;
    private final String label;
    private final FIcon glyph;
    private String badge;
    private boolean section;

    public FNavItem(String id, String label, FIcon glyph) {
        this.id = id;
        this.label = label;
        this.glyph = glyph;
    }

    /** Abschnittsüberschrift (nicht wählbar). */
    public static FNavItem section(String label) {
        FNavItem i = new FNavItem(null, label, null);
        i.section = true;
        return i;
    }

    public String getId() { return id; }
    public String getLabel() { return label; }
    public FIcon getGlyph() { return glyph; }
    public String getBadge() { return badge; }
    public FNavItem badge(String b) { this.badge = b; return this; }
    public boolean isSection() { return section; }
}
