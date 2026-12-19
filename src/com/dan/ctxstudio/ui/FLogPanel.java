package com.dan.ctxstudio.ui;

import java.awt.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import javax.swing.*;
import javax.swing.text.*;

/** Farbiges Protokoll (Zeitstempel, Level, Text) — für SQL-Echo, Infos und Fehler. */
public class FLogPanel extends JPanel {

    public enum Level { INFO, SQL, OK, WARN, ERROR }

    private final JTextPane pane = new JTextPane();
    private final SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss");
    private int maxChars = 400_000;

    public FLogPanel() {
        super(new BorderLayout());
        setOpaque(false);
        pane.setEditable(false);
        pane.setBackground(new Color(0x0B0F14));
        pane.setFont(FTheme.FONT_MONO.deriveFont(12f));
        pane.setMargin(new Insets(6, 8, 6, 8));
        add(new FScrollPane(pane), BorderLayout.CENTER);
    }

    public void append(Level level, String text) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> append(level, text));
            return;
        }
        StyledDocument doc = pane.getStyledDocument();
        try {
            doc.insertString(doc.getLength(), fmt.format(new Date()) + "  ", style(FTheme.TEXT_MUTED, false));
            doc.insertString(doc.getLength(), String.format("%-5s ", level.name()), style(colorOf(level), true));
            doc.insertString(doc.getLength(), text + "\n", style(level == Level.SQL ? FTheme.SYN_KEYWORD : FTheme.TEXT, false));
            if (doc.getLength() > maxChars) doc.remove(0, doc.getLength() - maxChars);
            pane.setCaretPosition(doc.getLength());
        } catch (BadLocationException ignored) {
            // nicht erwartet
        }
    }

    private static Color colorOf(Level l) {
        switch (l) {
            case SQL: return FTheme.SYN_CTX;
            case OK: return FTheme.OK;
            case WARN: return FTheme.WARN;
            case ERROR: return FTheme.ERROR;
            default: return FTheme.INFO;
        }
    }

    private static SimpleAttributeSet style(Color c, boolean bold) {
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setForeground(a, c);
        StyleConstants.setBold(a, bold);
        return a;
    }

    public void clear() { pane.setText(""); }

    public String getPlainText() { return pane.getText(); }

    public int getMaxChars() { return maxChars; }
    public void setMaxChars(int m) { this.maxChars = m; }
}
