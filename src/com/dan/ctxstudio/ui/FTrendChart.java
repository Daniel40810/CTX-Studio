package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import javax.swing.*;

/**
 * Senkrechte Säulen über eine Zeitachse (z. B. Tage), je Säule nach Reihen gestapelt. Hover hebt die Säule
 * hervor, der Tooltip nennt die Werte, ein Klick meldet die Säule.
 */
public class FTrendChart extends JComponent {

    public interface Listener {
        void columnClicked(int index);
    }

    private String[] labels = {};       // Beschriftung je Säule (kurz)
    private String[] longLabels = {};   // für den Tooltip
    private String[] series = {};
    private Color[] colors = {};
    private double[][] values = new double[0][];   // [Reihe][Säule]
    private String empty = "Keine Daten.";
    private String unit = "";
    private int hover = -1;
    private Listener listener;

    public FTrendChart() {
        setOpaque(false);
        setFont(FTheme.FONT_SMALL);
        setPreferredSize(new Dimension(300, 160));
        ToolTipManager.sharedInstance().registerComponent(this);
        MouseAdapter m = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) {
                int c = columnAt(e.getX());
                if (c != hover) {
                    hover = c;
                    repaint();
                }
            }

            @Override public void mouseExited(MouseEvent e) {
                hover = -1;
                repaint();
            }

            @Override public void mouseClicked(MouseEvent e) {
                int c = columnAt(e.getX());
                if (c >= 0 && listener != null && total(c) > 0) listener.columnClicked(c);
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
    }

    public void setData(String[] shortLabels, String[] longLabels, String[] seriesNames, Color[] c, double[][] v) {
        labels = shortLabels;
        this.longLabels = longLabels;
        series = seriesNames;
        colors = c;
        values = v;
        hover = -1;
        repaint();
    }

    public void setEmptyText(String s) {
        empty = s;
        repaint();
    }

    /** Einheit im Tooltip, z. B. „Fehler“. */
    public void setUnit(String u) {
        unit = u;
    }

    public void setListener(Listener l) {
        listener = l;
    }

    private static final int LEFT = 34, RIGHT = 8, TOP = 10, BOTTOM = 22;

    private float colWidth() {
        return labels.length == 0 ? 0 : (getWidth() - LEFT - RIGHT) / (float) labels.length;
    }

    private int columnAt(int x) {
        float cw = colWidth();
        if (cw <= 0 || x < LEFT) return -1;
        int c = (int) ((x - LEFT) / cw);
        return c >= labels.length ? -1 : c;
    }

    private double total(int c) {
        double s = 0;
        for (double[] v : values) s += v[c];
        return s;
    }

    private double max() {
        double m = 0;
        for (int c = 0; c < labels.length; c++) m = Math.max(m, total(c));
        return m;
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        int c = columnAt(e.getX());
        if (c < 0) return null;
        StringBuilder b = new StringBuilder("<html><b>").append(longLabels[c]).append("</b>");
        double t = total(c);
        if (t == 0) return b.append("<br>keine ").append(unit).append("</html>").toString();
        for (int s = 0; s < values.length; s++) {
            if (values[s][c] <= 0) continue;
            b.append("<br><font color='").append(String.format("#%02X%02X%02X", colors[s].getRed(), colors[s].getGreen(),
                    colors[s].getBlue())).append("'>■</font> ").append(series[s]).append(": ").append(Math.round(values[s][c]));
        }
        b.append("<br>").append(Math.round(t)).append(' ').append(unit).append(" – Klick zeigt sie");
        return b.append("</html>").toString();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        g2.setFont(getFont());
        FontMetrics fm = g2.getFontMetrics();
        int bottom = getHeight() - BOTTOM, top = TOP;
        double max = max();
        // Achse und Raster
        g2.setColor(FTheme.LINE_STRONG);
        g2.drawLine(LEFT, bottom, getWidth() - RIGHT, bottom);
        long top0 = Math.max(1, (long) Math.ceil(max));
        g2.setColor(FTheme.TEXT_MUTED);
        g2.drawString(String.valueOf(top0), LEFT - 6 - fm.stringWidth(String.valueOf(top0)), top + fm.getAscent());
        g2.drawString("0", LEFT - 6 - fm.stringWidth("0"), bottom);
        g2.setColor(FTheme.alpha(FTheme.LINE, 40));
        g2.drawLine(LEFT, top + fm.getAscent() / 2, getWidth() - RIGHT, top + fm.getAscent() / 2);
        float cw = colWidth();
        if (labels.length == 0 || max <= 0) {
            g2.setColor(FTheme.TEXT_MUTED);
            String s = labels.length == 0 ? "" : empty;
            g2.drawString(s, LEFT + Math.max(0, (getWidth() - LEFT - RIGHT - fm.stringWidth(s)) / 2), top + (bottom - top) / 2);
        }
        float plotTop = top + fm.getAscent() / 2f;
        for (int c = 0; c < labels.length; c++) {
            float x = LEFT + c * cw;
            if (c == hover) {
                g2.setColor(FTheme.alpha(FTheme.LINE_STRONG, 26));
                g2.fill(new RoundRectangle2D.Float(x, top - 4, cw, bottom - top + 4, 6, 6));
            }
            if (max > 0) {
                float y = bottom;
                for (int s = 0; s < values.length; s++) {
                    double v = values[s][c];
                    if (v <= 0) continue;
                    float h = (float) ((bottom - plotTop) * v / top0);
                    g2.setColor(FTheme.alpha(colors[s], c == hover ? 240 : 200));
                    g2.fill(new Rectangle.Float(x + Math.max(1f, cw * 0.18f), y - h, Math.max(2f, cw * 0.64f), h));
                    y -= h;
                }
            }
        }
        // Beschriftung der Zeitachse: so viele, wie ohne Überlappung passen; die letzte immer
        int lw = 0;
        for (String l : labels) lw = Math.max(lw, fm.stringWidth(l));
        int every = cw <= 0 ? 1 : Math.max(1, (int) Math.ceil((lw + 8) / cw));
        g2.setColor(FTheme.TEXT_MUTED);
        float leftOfLast = Float.MAX_VALUE;
        for (int c = labels.length - 1; c >= 0; c -= every) {
            float x = LEFT + c * cw + cw / 2;
            String l = labels[c];
            float lx = Math.min(getWidth() - RIGHT - fm.stringWidth(l), Math.max(LEFT, x - fm.stringWidth(l) / 2f));
            if (lx + fm.stringWidth(l) > leftOfLast - 6) continue;   // die letzte Beschriftung wurde nach links geschoben
            g2.drawString(l, lx, bottom + 15);
            leftOfLast = lx;
        }
        g2.dispose();
    }
}
