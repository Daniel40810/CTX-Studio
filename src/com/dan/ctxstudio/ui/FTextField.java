package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

/** Textfeld im Glas-Look mit Platzhaltertext. */
public class FTextField extends JTextField {

    private String placeholder;

    public FTextField() { this(""); }

    public FTextField(String text) { this(text, 0); }

    public FTextField(String text, int columns) {
        super(text, columns);
        setOpaque(false);
        setForeground(FTheme.TEXT);
        setCaretColor(FTheme.TEAL_LIGHT);
        setSelectionColor(FTheme.alpha(FTheme.TEAL, 120));
        setSelectedTextColor(Color.WHITE);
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
        if (placeholder != null && getText().isEmpty() && !isFocusOwner()) {
            Graphics2D g2 = (Graphics2D) g.create();
            FTheme.hints(g2);
            g2.setColor(FTheme.TEXT_MUTED);
            g2.setFont(getFont().deriveFont(Font.ITALIC));
            Insets in = getInsets();
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(placeholder, in.left, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }

    public String getPlaceholder() { return placeholder; }
    public void setPlaceholder(String p) { this.placeholder = p; repaint(); }
}
