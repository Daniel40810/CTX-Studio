package com.dan.ctxstudio.ui;

import java.awt.*;
import javax.swing.*;

/** Label-Fabrik für einheitliche Typografie. */
public final class FLabel {

    private FLabel() { }

    public static JLabel text(String s) {
        JLabel l = new JLabel(s);
        l.setForeground(FTheme.TEXT);
        l.setFont(FTheme.FONT);
        return l;
    }

    public static JLabel dim(String s) {
        JLabel l = new JLabel(s);
        l.setForeground(FTheme.TEXT_DIM);
        l.setFont(FTheme.FONT_SMALL);
        return l;
    }

    public static JLabel caption(String s) {
        JLabel l = new JLabel(s.toUpperCase());
        l.setForeground(FTheme.TEAL_LIGHT);
        l.setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD));
        return l;
    }

    public static JLabel title(String s) {
        JLabel l = new JLabel(s);
        l.setForeground(FTheme.TEXT);
        l.setFont(FTheme.FONT_TITLE);
        return l;
    }

    public static JLabel hero(String s) {
        JLabel l = new JLabel(s);
        l.setForeground(FTheme.TEXT);
        l.setFont(FTheme.FONT_HERO);
        return l;
    }
}
