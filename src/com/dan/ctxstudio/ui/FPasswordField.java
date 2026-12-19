package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

/** Passwortfeld im Glas-Look. */
public class FPasswordField extends JPasswordField {

    public FPasswordField() {
        setOpaque(false);
        setForeground(FTheme.TEXT);
        setCaretColor(FTheme.TEAL_LIGHT);
        setSelectionColor(FTheme.alpha(FTheme.TEAL, 120));
        setFont(FTheme.FONT);
        setBorder(new FFieldBorder());
        addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { repaint(); }
            @Override public void focusLost(FocusEvent e) { repaint(); }
        });
    }

    @Override
    protected void paintComponent(Graphics g) {
        FFieldBorder.paintFieldBackground(g, this);
        super.paintComponent(g);
    }
}
