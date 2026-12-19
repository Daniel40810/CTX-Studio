package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;
import javax.swing.plaf.basic.*;

/** UI-Delegate für {@link FComboBox}: Glasfeld, gemalter Pfeil, dunkles Popup. */
public class FComboBoxUI extends BasicComboBoxUI {

    @Override
    protected JButton createArrowButton() {
        JButton b = new JButton() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                FTheme.hints(g2);
                int w = getWidth(), h = getHeight();
                Path2D p = new Path2D.Float();
                p.moveTo(w / 2f - 5, h / 2f - 2);
                p.lineTo(w / 2f + 5, h / 2f - 2);
                p.lineTo(w / 2f, h / 2f + 4);
                p.closePath();
                g2.setPaint(new GradientPaint(0, h / 2f - 2, FTheme.TEAL_LIGHT, 0, h / 2f + 4, FTheme.WINE));
                g2.fill(p);
                g2.dispose();
            }
        };
        b.setOpaque(false);
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusable(false);
        b.setPreferredSize(new Dimension(26, 26));
        return b;
    }

    @Override
    public void paint(Graphics g, JComponent c) {
        FFieldBorder.paintFieldBackground(g, c);
        super.paint(g, c);
    }

    @Override
    public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean hasFocus) {
        // transparent — Hintergrund malt paint()
    }

    @Override
    public void paintCurrentValue(Graphics g, Rectangle bounds, boolean hasFocus) {
        @SuppressWarnings("unchecked") ListCellRenderer<Object> r = (ListCellRenderer<Object>) comboBox.getRenderer();
        Object v = comboBox.getSelectedItem();
        Component c = r.getListCellRendererComponent(listBox, v, -1, false, false);
        c.setFont(comboBox.getFont());
        c.setForeground(comboBox.isEnabled() ? comboBox.getForeground() : FTheme.TEXT_MUTED);
        if (c instanceof JComponent) ((JComponent) c).setOpaque(false);
        currentValuePane.paintComponent(g, c, comboBox, bounds.x, bounds.y, bounds.width, bounds.height, false);
    }

    /** Editierbare Combos: transparentes Textfeld auf dem Glasfeld statt weißem Standard-Editor. */
    @Override
    protected ComboBoxEditor createEditor() {
        ComboBoxEditor e = new BasicComboBoxEditor.UIResource() {
            @Override protected JTextField createEditorComponent() {
                JTextField f = new JTextField("", 9) {
                    // BasicComboBoxEditor setzt sonst bei jedem setBorder wieder einen Rahmen
                    @Override public void setBorder(javax.swing.border.Border b) { super.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0)); }
                };
                f.setOpaque(false);
                f.setForeground(FTheme.TEXT);
                f.setCaretColor(FTheme.TEAL);
                f.setSelectionColor(FTheme.alpha(FTheme.TEAL, 140));
                f.setSelectedTextColor(Color.WHITE);
                f.setFont(FTheme.FONT);
                return f;
            }
        };
        return e;
    }

    @Override
    protected ComboPopup createPopup() {
        BasicComboPopup p = new BasicComboPopup(comboBox) {
            @Override protected JScrollPane createScroller() {
                JScrollPane sp = super.createScroller();
                FScrollPane.style(sp);
                return sp;
            }
        };
        p.setBorder(BorderFactory.createLineBorder(FTheme.LINE_STRONG));
        p.getList().setBackground(FTheme.PANEL_2);
        p.getList().setForeground(FTheme.TEXT);
        p.getList().setSelectionBackground(FTheme.alpha(FTheme.TEAL, 140));
        p.getList().setSelectionForeground(Color.WHITE);
        return p;
    }
}
