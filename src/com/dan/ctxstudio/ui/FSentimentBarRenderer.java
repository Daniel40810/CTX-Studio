package com.dan.ctxstudio.ui;

import java.awt.*;
import javax.swing.*;
import javax.swing.table.TableCellRenderer;

/**
 * Stimmungsbalken für Tabellen (−100 … +100): von der Mitte aus, links negativ (rot), rechts positiv (grün), rechts der
 * Wert. Ein nicht numerischer Zellwert (z. B. Fehlertext) erscheint gedimmt statt des Balkens.
 */
public class FSentimentBarRenderer extends JComponent implements TableCellRenderer {

    private Double value;
    private String text;
    private boolean selected;
    private int row;

    @Override
    public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int r, int c) {
        value = v instanceof Number ? ((Number) v).doubleValue() : null;
        text = v == null || v instanceof Number ? null : v.toString();
        selected = sel;
        row = r;
        setToolTipText(text);
        return this;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        g2.setColor(selected ? FTheme.alpha(FTheme.TEAL, 110) : (row % 2 == 0 ? FTheme.PANEL : new Color(0x171E28)));
        g2.fillRect(0, 0, getWidth(), getHeight());
        if (text != null) {
            g2.setColor(FTheme.TEXT_DIM);
            g2.setFont(FTheme.FONT_SMALL);
            FontMetrics fm = g2.getFontMetrics();
            String s = text;
            while (s.length() > 4 && fm.stringWidth(s + "…") > getWidth() - 16) s = s.substring(0, s.length() - 1);
            if (!s.equals(text)) s += "…";
            g2.drawString(s, 8, (getHeight() + fm.getAscent()) / 2 - 2);
            g2.dispose();
            return;
        }
        int tw = 52, w = getWidth() - tw - 16, mid = 8 + w / 2, h = 10, y = (getHeight() - h) / 2;
        g2.setColor(FTheme.alpha(FTheme.LINE_STRONG, 60));
        g2.fillRoundRect(8, y, w, h, h, h);
        g2.setColor(FTheme.LINE_STRONG);
        g2.drawLine(mid, y - 3, mid, y + h + 3);
        if (value != null) {
            double v = Math.max(-100, Math.min(100, value));
            int len = (int) Math.round(Math.abs(v) / 100.0 * (w / 2.0));
            g2.setColor(v < 0 ? FTheme.ERROR : FTheme.OK);
            if (v < 0) g2.fillRoundRect(mid - len, y, len, h, h, h);
            else g2.fillRoundRect(mid, y, len, h, h, h);
            g2.setColor(FTheme.TEXT);
            g2.setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD));
            long r = Math.round(v);
            String s = r == 0 ? "0" : String.format("%+d", r);
            g2.drawString(s, getWidth() - tw + 4, (getHeight() + g2.getFontMetrics().getAscent()) / 2 - 2);
        }
        g2.dispose();
    }
}
