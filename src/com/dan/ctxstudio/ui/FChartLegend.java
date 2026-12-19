package com.dan.ctxstudio.ui;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/** Legende für Charts: Farbfeld und Name je Reihe, in Zeilen umbrochen; Tooltips je Eintrag. */
public class FChartLegend extends JComponent {

    private final List<String> names = new ArrayList<>();
    private final List<Color> colors = new ArrayList<>();
    private final List<String> tips = new ArrayList<>();
    private final List<Rectangle> boxes = new ArrayList<>();
    private String note = "";

    public FChartLegend() {
        setOpaque(false);
        setFont(FTheme.FONT_SMALL);
        ToolTipManager.sharedInstance().registerComponent(this);
    }

    public void set(String[] n, Color[] c, String[] tip) {
        names.clear();
        colors.clear();
        tips.clear();
        for (int i = 0; i < n.length; i++) {
            names.add(n[i]);
            colors.add(c[i]);
            tips.add(tip == null || i >= tip.length ? null : tip[i]);
        }
        revalidate();
        repaint();
    }

    /** Text rechts (z. B. Quelle oder Stand). */
    public void setNote(String s) {
        note = s == null ? "" : s;
        repaint();
    }

    private int rows(int width) {
        FontMetrics fm = getFontMetrics(getFont());
        int x = 0, rows = 1;
        for (String n : names) {
            int w = 14 + fm.stringWidth(n) + 14;
            if (x > 0 && x + w > width) {
                rows++;
                x = 0;
            }
            x += w;
        }
        return rows;
    }

    @Override
    public Dimension getPreferredSize() {
        int w = getWidth() > 0 ? getWidth() : 400;
        return new Dimension(w, rows(Math.max(80, w - noteWidth() - 10)) * 18 + 4);
    }

    private int noteWidth() {
        return note.isEmpty() ? 0 : getFontMetrics(getFont()).stringWidth(note) + 8;
    }

    @Override
    public String getToolTipText(java.awt.event.MouseEvent e) {
        for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).contains(e.getPoint())) return tips.get(i);
        return null;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        g2.setFont(getFont());
        FontMetrics fm = g2.getFontMetrics();
        int avail = getWidth() - noteWidth() - 10;
        int x = 0, y = 2;
        boxes.clear();
        for (int i = 0; i < names.size(); i++) {
            int w = 14 + fm.stringWidth(names.get(i)) + 14;
            if (x > 0 && x + w > avail) {
                x = 0;
                y += 18;
            }
            g2.setColor(colors.get(i));
            g2.fillRoundRect(x, y + 3, 10, 10, 3, 3);
            g2.setColor(FTheme.TEXT_DIM);
            g2.drawString(names.get(i), x + 14, y + 12);
            boxes.add(new Rectangle(x, y, w - 8, 16));
            x += w;
        }
        if (!note.isEmpty()) {
            g2.setColor(FTheme.TEXT_MUTED);
            g2.drawString(note, getWidth() - fm.stringWidth(note), 14);
        }
        g2.dispose();
    }
}
