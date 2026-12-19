package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.util.function.DoubleFunction;
import javax.swing.*;

/**
 * Waagerechte Balken je Kategorie, gestapelt (Teile einer Summe) oder gruppiert (mehrere Werte nebeneinander,
 * je Reihe optional eine gestrichelte Schwelle). Ein NaN-Wert gilt als „wird geladen“ und zeigt einen blassen
 * Platzhalter. Höhe wächst mit der Zahl der Kategorien – für viele in einen senkrecht scrollenden Bereich legen.
 */
public class FBarChart extends JComponent implements Scrollable {

    public enum Mode { STACKED, GROUPED }

    public interface Listener {
        void categoryClicked(int index);
    }

    private static final int TOP = 6, BOTTOM = 20;

    private Mode mode = Mode.STACKED;
    private String[] categories = {};
    private String[] series = {};
    private Color[] colors = {};
    private double[][] values = new double[0][];   // [Reihe][Kategorie]
    private double[] thresholds = {};
    private DoubleFunction<String> format = v -> String.valueOf(Math.round(v));
    private String empty = "Keine Daten.";
    private String[] tips;                          // zusätzliche Zeile je Kategorie im Tooltip
    private int selected = -1, hover = -1;
    private int rowHeight = 22;
    private Listener listener;

    public FBarChart() {
        setOpaque(false);
        setFont(FTheme.FONT_SMALL);
        ToolTipManager.sharedInstance().registerComponent(this);
        MouseAdapter m = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) {
                int r = rowAt(e.getY());
                if (r != hover) {
                    hover = r;
                    repaint();
                }
            }

            @Override public void mouseExited(MouseEvent e) {
                hover = -1;
                repaint();
            }

            @Override public void mouseClicked(MouseEvent e) {
                int r = rowAt(e.getY());
                if (r >= 0 && listener != null) listener.categoryClicked(r);
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
    }

    // ================================================================== Daten

    public void setMode(Mode m) {
        mode = m;
        rowHeight = m == Mode.GROUPED ? 26 : 22;
        revalidate();
        repaint();
    }

    public void setSeries(String[] names, Color[] c) {
        series = names;
        colors = c;
        repaint();
    }

    /** values[Reihe][Kategorie]; NaN = wird noch geladen. */
    public void setData(String[] cats, double[][] v, String[] tooltips) {
        categories = cats;
        values = v;
        tips = tooltips;
        if (selected >= cats.length) selected = -1;
        hover = -1;
        revalidate();
        repaint();
    }

    /** Schwelle je Reihe (NaN = keine); nur im Modus GROUPED. */
    public void setThresholds(double... t) {
        thresholds = t;
        repaint();
    }

    public void setFormat(DoubleFunction<String> f) {
        format = f;
        repaint();
    }

    public void setEmptyText(String s) {
        empty = s;
        repaint();
    }

    public void setSelected(int i) {
        selected = i;
        repaint();
        if (i >= 0) scrollRectToVisible(new Rectangle(0, TOP + i * rowHeight - 4, 10, rowHeight + 8));
    }

    public int indexOf(String category) {
        for (int i = 0; i < categories.length; i++) if (categories[i].equals(category)) return i;
        return -1;
    }

    public void setListener(Listener l) {
        listener = l;
    }

    // ================================================================== Geometrie

    private int rowAt(int y) {
        int r = (y - TOP) / rowHeight;
        return y < TOP || r >= categories.length ? -1 : r;
    }

    private int labelWidth(FontMetrics fm) {
        int w = 0;
        for (String c : categories) w = Math.max(w, fm.stringWidth(c));
        return Math.min(w + 10, Math.max(90, getWidth() * 2 / 5));
    }

    private double max() {
        double m = 0;
        for (int c = 0; c < categories.length; c++) {
            if (mode == Mode.STACKED) {
                double s = 0;
                for (double[] v : values) if (!Double.isNaN(v[c])) s += v[c];
                m = Math.max(m, s);
            } else {
                for (double[] v : values) if (!Double.isNaN(v[c])) m = Math.max(m, v[c]);
            }
        }
        if (mode == Mode.GROUPED) for (double t : thresholds) if (!Double.isNaN(t)) m = Math.max(m, t);
        return m <= 0 ? 1 : m * 1.08;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(260, TOP + Math.max(1, categories.length) * rowHeight + BOTTOM);
    }

    // ================================================================== Tooltip

    @Override
    public String getToolTipText(MouseEvent e) {
        int r = rowAt(e.getY());
        if (r < 0) return null;
        StringBuilder b = new StringBuilder("<html><b>").append(esc(categories[r])).append("</b>");
        double sum = 0;
        boolean loading = false;
        for (int s = 0; s < values.length; s++) {
            double v = values[s][r];
            if (Double.isNaN(v)) {
                loading = true;
                continue;
            }
            sum += v;
            b.append("<br><font color='").append(hex(colors[s])).append("'>■</font> ").append(esc(series[s])).append(": ")
             .append(esc(format.apply(v)));
        }
        if (loading) b.append("<br><i>wird geladen …</i>");
        else if (mode == Mode.STACKED && values.length > 1) b.append("<br>Summe: ").append(esc(format.apply(sum)));
        if (tips != null && r < tips.length && tips[r] != null) b.append("<br><font color='#8A9AAA'>").append(esc(tips[r])).append("</font>");
        return b.append("</html>").toString();
    }

    private static String hex(Color c) {
        return String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue());
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ================================================================== Zeichnen

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        g2.setFont(getFont());
        FontMetrics fm = g2.getFontMetrics();
        if (categories.length == 0) {
            g2.setColor(FTheme.TEXT_MUTED);
            g2.drawString(empty, 8, 20);
            g2.dispose();
            return;
        }
        int lw = labelWidth(fm);
        int valueW = 64;
        int x0 = lw + 6, x1 = getWidth() - valueW;
        int w = Math.max(20, x1 - x0);
        double max = max();
        int bottom = TOP + categories.length * rowHeight;
        // Raster
        g2.setColor(FTheme.alpha(FTheme.LINE, 40));
        for (int k = 1; k <= 4; k++) {
            int x = x0 + w * k / 4;
            g2.drawLine(x, TOP, x, bottom);
        }
        // Zeilen
        for (int c = 0; c < categories.length; c++) {
            int y = TOP + c * rowHeight;
            if (c == selected || c == hover) {
                g2.setColor(FTheme.alpha(c == selected ? FTheme.TEAL : FTheme.LINE_STRONG, c == selected ? 46 : 22));
                g2.fill(new RoundRectangle2D.Float(2, y + 1, getWidth() - 4, rowHeight - 2, 8, 8));
            }
            String label = fit(fm, categories[c], lw - 8);
            g2.setColor(c == selected ? FTheme.TEAL_LIGHT : FTheme.TEXT_DIM);
            g2.drawString(label, lw - fm.stringWidth(label), y + (rowHeight + fm.getAscent() - fm.getDescent()) / 2);
            boolean loading = false;
            for (double[] v : values) if (Double.isNaN(v[c])) loading = true;
            if (loading) {
                g2.setColor(FTheme.alpha(FTheme.LINE_STRONG, 30));
                g2.fill(new RoundRectangle2D.Float(x0, y + rowHeight / 2f - 5, w * 0.3f, 10, 6, 6));
                g2.setColor(FTheme.TEXT_MUTED);
                g2.drawString("…", x0 + w * 0.3f + 6, y + (rowHeight + fm.getAscent() - fm.getDescent()) / 2);
                continue;
            }
            if (mode == Mode.STACKED) paintStacked(g2, fm, c, x0, w, y, max);
            else paintGrouped(g2, fm, c, x0, w, y, max);
        }
        // Schwellen
        if (mode == Mode.GROUPED) {
            Stroke dash = new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{4f, 4f}, 0f);
            for (int s = 0; s < thresholds.length && s < colors.length; s++) {
                double t = thresholds[s];
                if (Double.isNaN(t)) continue;
                float x = (float) (x0 + w * t / max);
                g2.setStroke(dash);
                g2.setColor(FTheme.alpha(colors[s], 170));
                g2.draw(new Line2D.Float(x, TOP, x, bottom));
                g2.setStroke(new BasicStroke(1f));
            }
        }
        g2.dispose();
    }

    private void paintStacked(Graphics2D g2, FontMetrics fm, int c, int x0, int w, int y, double max) {
        float x = x0;
        double sum = 0;
        float h = 12, top = y + (rowHeight - h) / 2f;
        for (int s = 0; s < values.length; s++) {
            double v = values[s][c];
            if (v <= 0) continue;
            float bw = (float) (w * v / max);
            g2.setColor(FTheme.alpha(colors[s], c == hover || c == selected ? 235 : 200));
            g2.fill(new Rectangle.Float(x, top, Math.max(1f, bw), h));
            x += bw;
            sum += v;
        }
        if (sum > 0) {
            g2.setColor(FTheme.alpha(Color.WHITE, 40));
            g2.draw(new RoundRectangle2D.Float(x0, top, x - x0, h, 3, 3));
        }
        g2.setColor(FTheme.TEXT);
        String t = format.apply(sum);
        g2.drawString(t, x + 6, y + (rowHeight + fm.getAscent() - fm.getDescent()) / 2);
    }

    private void paintGrouped(Graphics2D g2, FontMetrics fm, int c, int x0, int w, int y, double max) {
        int n = Math.max(1, values.length);
        float h = Math.max(5f, (rowHeight - 8f) / n - 1), top = y + 4;
        for (int s = 0; s < values.length; s++) {
            double v = values[s][c];
            float by = top + s * (h + 2);
            float bw = (float) (w * Math.max(0, v) / max);
            boolean over = s < thresholds.length && !Double.isNaN(thresholds[s]) && v >= thresholds[s];
            g2.setColor(FTheme.alpha(colors[s], c == hover || c == selected ? 235 : 190));
            g2.fill(new RoundRectangle2D.Float(x0, by, Math.max(1.5f, bw), h, 4, 4));
            if (v <= 0) continue;
            String t = format.apply(v);
            g2.setColor(over ? FTheme.WARN : FTheme.TEXT_DIM);
            g2.setFont(getFont().deriveFont(over ? Font.BOLD : Font.PLAIN, 10f));
            g2.drawString(t, x0 + bw + 5, by + h);
            g2.setFont(getFont());
        }
    }

    private static String fit(FontMetrics fm, String s, int w) {
        if (fm.stringWidth(s) <= w) return s;
        while (s.length() > 3 && fm.stringWidth(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    // ================================================================== Scrollable

    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }

    @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return rowHeight; }

    @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(rowHeight, r.height - rowHeight); }

    @Override public boolean getScrollableTracksViewportWidth() { return true; }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        Container p = getParent();
        return p instanceof JViewport && p.getHeight() >= getPreferredSize().height;
    }

    /** Senkrecht scrollender, randloser Rahmen für das Chart. */
    public FScrollPane scroller() {
        FScrollPane s = new FScrollPane(this);
        s.setBorder(BorderFactory.createEmptyBorder());
        s.setOpaque(false);
        s.getViewport().setOpaque(false);
        s.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        return s;
    }
}
