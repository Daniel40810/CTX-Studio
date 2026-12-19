package com.dan.ctxstudio.ui;

import com.dan.ctxstudio.icons.FGlyph;
import java.awt.*;
import javax.swing.*;

/** Kurzdialoge (Info, Fehler, Rückfrage, Eingabe) im F-Style statt JOptionPane. */
public final class FDialogs {

    private FDialogs() { }

    private static Window win(Component c) {
        return c == null ? null : (c instanceof Window ? (Window) c : SwingUtilities.getWindowAncestor(c));
    }

    private static JComponent message(String text) {
        JTextArea a = new JTextArea(text);
        a.setEditable(false);
        a.setLineWrap(true);
        a.setWrapStyleWord(true);
        a.setOpaque(false);
        a.setForeground(FTheme.TEXT);
        a.setFont(FTheme.FONT);
        a.setColumns(42);
        a.setBorder(null);
        a.setSize(new Dimension(460, 10));
        return a;
    }

    public static void info(Component parent, String title, String text) {
        FDialog d = new FDialog(win(parent), title);
        d.setLogo(FGlyph.CHECK);
        d.getBody().add(message(text));
        FButton ok = d.addButton("OK", FButtonVariant.PRIMARY, e -> d.close(true));
        d.getRootPane().setDefaultButton(ok);
        d.showDialog();
    }

    public static void error(Component parent, String title, Throwable t) {
        error(parent, title, t == null ? "Unbekannter Fehler" : String.valueOf(t.getMessage() != null ? t.getMessage() : t));
    }

    public static void error(Component parent, String title, String text) {
        FDialog d = new FDialog(win(parent), title);
        d.setLogo(FGlyph.WARNING);
        d.getBody().add(message(text));
        FButton ok = d.addButton("Schließen", FButtonVariant.DANGER, e -> d.close(true));
        d.getRootPane().setDefaultButton(ok);
        d.showDialog();
    }

    public static boolean confirm(Component parent, String title, String text, String okText, boolean danger) {
        FDialog d = new FDialog(win(parent), title);
        d.setLogo(danger ? FGlyph.WARNING : FGlyph.CHECK);
        d.getBody().add(message(text));
        d.addButton("Abbrechen", FButtonVariant.GHOST, e -> d.close(false));
        FButton ok = d.addButton(okText, danger ? FButtonVariant.DANGER : FButtonVariant.PRIMARY, e -> d.close(true));
        d.getRootPane().setDefaultButton(ok);
        return d.showDialog();
    }

    public static String input(Component parent, String title, String label, String initial) {
        FDialog d = new FDialog(win(parent), title);
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setOpaque(false);
        p.add(FLabel.text(label), BorderLayout.NORTH);
        FTextField tf = new FTextField(initial == null ? "" : initial, 28);
        p.add(tf, BorderLayout.CENTER);
        d.getBody().add(p);
        d.addOkCancel("OK");
        return d.showDialog() ? tf.getText() : null;
    }
}
