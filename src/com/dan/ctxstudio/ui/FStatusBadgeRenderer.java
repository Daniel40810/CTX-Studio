package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import javax.swing.*;
import javax.swing.table.TableCellRenderer;

/** Tabellenzelle als farbige Pille (VALID/INPROGRESS/FAILED, Index-Typ …). */
public class FStatusBadgeRenderer extends JComponent implements TableCellRenderer {

    private String text = "";
    private Color color = FTheme.TEXT_DIM;
    private boolean selected;
    private int row;

    @Override
    public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
        this.text = value == null ? "" : value.toString();
        this.color = colorFor(text);
        this.selected = sel;
        this.row = row;
        return this;
    }

    public static Color colorFor(String s) {
        String u = s.toUpperCase();
        // Dokumentstatus (Modul Dokumente)
        if (u.equals("FEHLER")) return FTheme.ERROR;
        if (u.equals("AUSSTEHEND")) return FTheme.WARN;
        if (u.equals("INDEXIERT")) return FTheme.OK;
        if (u.equals("NICHT IM INDEX")) return FTheme.MAGENTA;
        if (u.contains("FAIL") || u.contains("ERR") || u.contains("INVALID") || u.contains("UNUSABLE")) return FTheme.ERROR;
        if (u.contains("PROGRESS") || u.contains("PEND") || u.contains("RUNNING") || u.contains("SCHED")) return FTheme.WARN;
        if (u.equals("VALID") || u.contains("INDEXED") || u.equals("OK") || u.contains("SUCCEEDED") || u.equals("ENABLED")) return FTheme.OK;
        if (u.equals("CONTEXT")) return FTheme.TEAL;
        if (u.equals("CTXCAT")) return FTheme.INFO;
        if (u.equals("CTXRULE")) return FTheme.MAGENTA;
        return FTheme.TEXT_DIM;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        g2.setColor(selected ? FTheme.alpha(FTheme.TEAL, 110) : (row % 2 == 0 ? FTheme.PANEL : new Color(0x171E28)));
        g2.fillRect(0, 0, getWidth(), getHeight());
        if (!text.isEmpty()) {
            g2.setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD));
            FontMetrics fm = g2.getFontMetrics();
            int bw = fm.stringWidth(text) + 18;
            int bh = 18;
            RoundRectangle2D r = new RoundRectangle2D.Float(8, (getHeight() - bh) / 2f, bw, bh, bh, bh);
            g2.setColor(FTheme.alpha(color, 45));
            g2.fill(r);
            g2.setColor(FTheme.alpha(color, 170));
            g2.draw(r);
            g2.fillOval(13, getHeight() / 2 - 3, 6, 6);
            g2.setColor(FTheme.TEXT);
            g2.drawString(text, 22, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
        }
        g2.dispose();
    }
}
