package com.dan.ctxstudio.app;

import com.dan.ctxstudio.icons.FIcon;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Platzhalter für Module, die noch in Arbeit sind — zeigt den geplanten Funktionsumfang. */
public class PlannedModule implements StudioModule {

    private final String id;
    private final String title;
    private final FIcon glyph;
    private final JPanel view;

    public PlannedModule(String id, String title, FIcon glyph, String intro, String... features) {
        this.id = id;
        this.title = title;
        this.glyph = glyph;
        view = new JPanel(new BorderLayout());
        view.setOpaque(false);
        view.setBorder(new EmptyBorder(24, 28, 24, 28));
        JPanel head = new JPanel(new BorderLayout(0, 6));
        head.setOpaque(false);
        head.add(FLabel.hero(title), BorderLayout.NORTH);
        head.add(FLabel.dim(intro), BorderLayout.CENTER);
        view.add(head, BorderLayout.NORTH);
        FGlassPanel card = new FGlassPanel("Geplanter Funktionsumfang", glyph);
        JPanel list = new JPanel(new GridLayout(0, 1, 0, 8));
        list.setOpaque(false);
        for (String f : features) {
            JLabel l = FLabel.text("•  " + f);
            list.add(l);
        }
        card.add(list, BorderLayout.NORTH);
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(20, 0, 0, 0));
        wrap.add(card, BorderLayout.NORTH);
        view.add(wrap, BorderLayout.CENTER);
    }

    @Override public String getId() { return id; }
    @Override public String getTitle() { return title; }
    @Override public FIcon getGlyph() { return glyph; }
    @Override public JComponent getView() { return view; }
}
