package com.dan.ctxstudio.ui;

import com.dan.ctxstudio.icons.FIcon;
import java.awt.*;
import java.awt.event.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Modaler, randloser Dialog im F-Style mit Titelleiste und Button-Leiste. */
public class FDialog extends JDialog {

    private final JPanel body = new JPanel(new BorderLayout());
    private final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    private final FTitleBar titleBar;
    private boolean confirmed;

    public FDialog(Window owner, String title) {
        super(owner, title, ModalityType.APPLICATION_MODAL);
        setUndecorated(true);
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(FTheme.BG);
        root.setBorder(BorderFactory.createLineBorder(FTheme.LINE_STRONG));
        titleBar = new FTitleBar(this, title, false);
        root.add(titleBar, BorderLayout.NORTH);
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(16, 18, 10, 18));
        root.add(body, BorderLayout.CENTER);
        buttons.setOpaque(false);
        buttons.setBorder(new EmptyBorder(6, 12, 14, 12));
        root.add(buttons, BorderLayout.SOUTH);
        setContentPane(root);
        getRootPane().registerKeyboardAction(e -> close(false),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { close(false); }
        });
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
    }

    public void setLogo(FIcon icon) { titleBar.setLogo(icon); }

    public JPanel getBody() { return body; }

    public FButton addButton(String text, FButtonVariant v, ActionListener l) {
        FButton b = new FButton(text, null, v);
        b.addActionListener(l);
        buttons.add(b);
        return b;
    }

    /** Fügt OK/Abbrechen hinzu; OK schließt mit confirmed=true. */
    public FButton addOkCancel(String okText) {
        addButton("Abbrechen", FButtonVariant.GHOST, e -> close(false));
        FButton ok = addButton(okText, FButtonVariant.PRIMARY, e -> close(true));
        getRootPane().setDefaultButton(ok);
        return ok;
    }

    public void close(boolean ok) {
        confirmed = ok;
        setVisible(false);
        dispose();
    }

    /** Zeigt modal, liefert true bei OK. */
    public boolean showDialog() {
        pack();
        setLocationRelativeTo(getOwner());
        setVisible(true);
        return confirmed;
    }

    public boolean isConfirmed() { return confirmed; }
}
