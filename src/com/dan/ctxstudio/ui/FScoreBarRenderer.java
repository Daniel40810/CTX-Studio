package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import javax.swing.*;
import javax.swing.table.TableCellRenderer;

/** Zahl als liegender Liquid-Balken relativ zu einem Maximum (SCORE 0..100, Pending …). */
public class FScoreBarRenderer extends JComponent implements TableCellRenderer {

    private double max;
    private double value;
    private boolean selected;
    private int row;
    private boolean hasValue;

    public FScoreBarRenderer(double max) {
        this.max = max;
    }

    public void setMax(double max) { this.max = max; }

    @Override
    public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int row, int col) {
        hasValue = v instanceof Number;
        value = hasValue ? ((Number) v).doubleValue() : 0;
        selected = sel;
        this.row = row;
        return this;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        g2.setColor(selected ? FTheme.alpha(FTheme.TEAL, 110) : (row % 2 == 0 ? FTheme.PANEL : new Color(0x171E28)));
        g2.fillRect(0, 0, getWidth(), getHeight());
        if (hasValue) {
            int tw = 46;
            int bw = getWidth() - tw - 16;
            RoundRectangle2D track = new RoundRectangle2D.Float(8, getHeight() / 2f - 5, bw, 10, 10, 10);
            g2.setColor(new Color(0x0A0E13));
            g2.fill(track);
            double f = max <= 0 ? 0 : Math.max(0, Math.min(1, value / max));
            if (f > 0) {
                RoundRectangle2D bar = new RoundRectangle2D.Float(8, getHeight() / 2f - 5, (float) Math.max(10, bw * f), 10, 10, 10);
                g2.setPaint(new GradientPaint(8, 0, FTheme.WINE, 8 + bw, 0, FTheme.TEAL));
                g2.fill(bar);
                g2.setColor(new Color(255, 255, 255, 60));
                g2.fill(new RoundRectangle2D.Float(10, getHeight() / 2f - 4, (float) Math.max(6, bw * f - 4), 3, 3, 3));
            }
            g2.setColor(FTheme.LINE_STRONG);
            g2.draw(track);
            g2.setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD));
            g2.setColor(FTheme.TEXT);
            String s = value == Math.rint(value) ? String.valueOf((long) value) : String.format("%.1f", value);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(s, getWidth() - fm.stringWidth(s) - 8, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
        }
        g2.dispose();
    }
}
