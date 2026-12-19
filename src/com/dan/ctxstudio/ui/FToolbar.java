package com.dan.ctxstudio.ui;

import java.awt.*;
import javax.swing.*;

/** Horizontale Leiste für Buttons/Felder mit Glas-Hintergrund. */
public class FToolbar extends JPanel {

    public FToolbar() {
        super(new FlowLayout(FlowLayout.LEFT, 6, 4));
        setOpaque(false);
    }

    public FToolbar gap(int w) {
        add(Box.createHorizontalStrut(w));
        return this;
    }

    public FToolbar separator() {
        JComponent s = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(FTheme.LINE_STRONG);
                g.fillRect(getWidth() / 2, 6, 1, getHeight() - 12);
            }
        };
        s.setPreferredSize(new Dimension(10, 30));
        add(s);
        return this;
    }
}
