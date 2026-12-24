package com.dan.ctxstudio.ui;

import java.awt.*;
import javax.swing.*;

/** ComboBox im Glas-Look. */
public class FComboBox<E> extends JComboBox<E> {

    public FComboBox() {
        super();
        init();
    }

    public FComboBox(E[] items) {
        super(items);
        init();
    }

    private void init() {
        setOpaque(false);
        setFont(FTheme.FONT);
        setForeground(FTheme.TEXT);
        setBackground(FTheme.PANEL_2);
        setBorder(new FFieldBorder());
        setMaximumRowCount(16);
        setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean sel, boolean focus) {
                JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, sel, focus);
                l.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
                // FComboBoxUI malt mit demselben Label auch das Feld und schaltet es dafür durchsichtig – in der Liste bliebe sonst jede Hervorhebung aus
                l.setOpaque(true);
                if (!sel) {
                    l.setBackground(FTheme.PANEL_2);
                    l.setForeground(FTheme.TEXT);
                }
                return l;
            }
        });
    }

    @Override
    public void updateUI() {
        setUI(new FComboBoxUI());
    }

    /** Textfarbe — delegiert an setForeground (BasicComboBoxUI liest getForeground()). */
    public void setTextColor(Color c) {
        setForeground(c);
    }

    public Color getTextColor() {
        return getForeground();
    }
}
