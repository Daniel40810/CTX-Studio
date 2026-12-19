package com.dan.ctxstudio.ui;

import java.awt.*;
import javax.swing.*;
import javax.swing.table.*;

/** Preset: dunkle Tabelle mit Glas-Header, Zebra-Zeilen und Türkis-Selektion. */
public final class FTableStyler {

    public int rowHeight = 26;
    public Color stripe = new Color(0x171E28);

    public FTableStyler() { }

    public static FTableStyler standard() { return new FTableStyler(); }

    public void apply(JTable t) {
        t.setBackground(FTheme.PANEL);
        t.setForeground(FTheme.TEXT);
        t.setFont(FTheme.FONT);
        t.setRowHeight(rowHeight);
        t.setShowVerticalLines(false);
        t.setShowHorizontalLines(false);
        t.setIntercellSpacing(new Dimension(0, 0));
        t.setGridColor(FTheme.LINE);
        t.setSelectionBackground(FTheme.alpha(FTheme.TEAL, 110));
        t.setSelectionForeground(Color.WHITE);
        t.setFillsViewportHeight(true);
        t.setDefaultRenderer(Object.class, new StripeRenderer());
        t.setDefaultRenderer(Number.class, new StripeRenderer(SwingConstants.RIGHT));
        t.setDefaultRenderer(Integer.class, new StripeRenderer(SwingConstants.RIGHT));
        t.setDefaultRenderer(Long.class, new StripeRenderer(SwingConstants.RIGHT));
        t.setDefaultRenderer(Double.class, new StripeRenderer(SwingConstants.RIGHT));
        JTableHeader h = t.getTableHeader();
        h.setDefaultRenderer(new HeaderRenderer());
        h.setReorderingAllowed(true);
        h.setPreferredSize(new Dimension(10, 30));
        h.setBackground(FTheme.PANEL_2);
    }

    /** Basis-Renderer mit Zebra-Streifen, für eigene Renderer wiederverwendbar. */
    public class StripeRenderer extends DefaultTableCellRenderer {
        public StripeRenderer() { this(SwingConstants.LEFT); }
        public StripeRenderer(int align) { setHorizontalAlignment(align); }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean sel, boolean focus, int row, int col) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(table, value == null ? "" : value, sel, false, row, col);
            l.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
            l.setFont(table.getFont());
            if (!sel) {
                l.setBackground(row % 2 == 0 ? FTheme.PANEL : stripe);
                l.setForeground(value == null ? FTheme.TEXT_MUTED : FTheme.TEXT);
            }
            return l;
        }
    }

    static class HeaderRenderer extends DefaultTableCellRenderer {
        HeaderRenderer() { setHorizontalAlignment(SwingConstants.LEFT); }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean sel, boolean focus, int row, int col) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(table, value, false, false, row, col);
            l.setFont(FTheme.FONT_BOLD.deriveFont(12f));
            l.setForeground(FTheme.TEAL_LIGHT);
            l.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
            l.setOpaque(false);
            return l;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setPaint(new GradientPaint(0, 0, FTheme.PANEL_3, 0, getHeight(), FTheme.PANEL_2));
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.setColor(FTheme.LINE);
            g2.drawLine(getWidth() - 1, 6, getWidth() - 1, getHeight() - 6);
            g2.setPaint(new GradientPaint(0, 0, FTheme.TEAL, getWidth(), 0, FTheme.WINE));
            g2.fillRect(0, getHeight() - 2, getWidth(), 2);
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
