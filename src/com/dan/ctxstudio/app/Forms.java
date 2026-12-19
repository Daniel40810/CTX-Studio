package com.dan.ctxstudio.app;

import com.dan.ctxstudio.ui.FLabel;
import java.awt.*;
import javax.swing.*;

/** Kleiner GridBag-Formularbauer: Label links, Feld rechts. */
public final class Forms {

    private final JPanel panel = new JPanel(new GridBagLayout());
    private int row;

    public Forms() {
        panel.setOpaque(false);
    }

    public Forms add(String label, JComponent field) {
        GridBagConstraints l = new GridBagConstraints();
        l.gridx = 0; l.gridy = row; l.anchor = GridBagConstraints.WEST; l.insets = new Insets(2, 0, 2, 12);
        panel.add(FLabel.text(label), l);
        GridBagConstraints f = new GridBagConstraints();
        f.gridx = 1; f.gridy = row; f.fill = GridBagConstraints.HORIZONTAL; f.weightx = 1; f.insets = new Insets(0, 0, 0, 0);
        panel.add(field, f);
        row++;
        return this;
    }

    public Forms full(JComponent c) {
        GridBagConstraints f = new GridBagConstraints();
        f.gridx = 0; f.gridy = row++; f.gridwidth = 2; f.fill = GridBagConstraints.HORIZONTAL; f.weightx = 1;
        f.insets = new Insets(4, 0, 4, 0);
        panel.add(c, f);
        return this;
    }

    public Forms caption(String text) {
        JLabel l = FLabel.caption(text);
        l.setBorder(BorderFactory.createEmptyBorder(10, 0, 4, 0));
        return full(l);
    }

    public Forms filler() {
        GridBagConstraints f = new GridBagConstraints();
        f.gridx = 0; f.gridy = row++; f.weighty = 1; f.fill = GridBagConstraints.VERTICAL;
        panel.add(Box.createVerticalGlue(), f);
        return this;
    }

    public JPanel panel() { return panel; }
}
