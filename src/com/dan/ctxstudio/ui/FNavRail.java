package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;

/**
 * Seitliche Navigation: Glas-Leiste, gleitender Liquid-Selektor (Overshoot-Easing), Hover-Glow.
 */
public class FNavRail extends JComponent {

    private static final int ITEM_H = 40;
    private static final int SECTION_H = 30;
    private static final int TOP = 14;

    private final List<FNavItem> items = new ArrayList<>();
    private final List<Consumer<String>> listeners = new ArrayList<>();
    private int selected = -1;
    private int hoverIndex = -1;

    private float selY, selTarget;
    private float hoverAlpha;
    private final Timer timer;

    public FNavRail() {
        setOpaque(false);
        setFont(FTheme.FONT_BOLD);
        setPreferredSize(new Dimension(218, 400));
        timer = new Timer(16, e -> tick());
        MouseAdapter ma = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) {
                int i = indexAt(e.getY());
                if (i != hoverIndex) { hoverIndex = i; hoverAlpha = 0f; ensureRunning(); }
                setCursor(i >= 0 ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
            }
            @Override public void mouseExited(MouseEvent e) { hoverIndex = -1; repaint(); }
            @Override public void mousePressed(MouseEvent e) {
                int i = indexAt(e.getY());
                if (i >= 0) setSelectedIndex(i);
            }
        };
        addMouseListener(ma);
        addMouseMotionListener(ma);
    }

    public void addItem(FNavItem item) {
        items.add(item);
        if (selected < 0 && !item.isSection()) {
            selected = items.size() - 1;
            selY = selTarget = yOf(selected);
        }
        revalidate();
        repaint();
    }

    public void addSelectionListener(Consumer<String> l) { listeners.add(l); }

    public void setSelectedId(String id) {
        for (int i = 0; i < items.size(); i++) {
            if (id.equals(items.get(i).getId())) { setSelectedIndex(i); return; }
        }
    }

    public String getSelectedId() {
        return selected >= 0 ? items.get(selected).getId() : null;
    }

    public void setSelectedIndex(int i) {
        if (i < 0 || i >= items.size() || items.get(i).isSection()) return;
        boolean changed = i != selected;
        selected = i;
        selTarget = yOf(i);
        ensureRunning();
        if (changed) {
            String id = items.get(i).getId();
            for (Consumer<String> l : listeners) l.accept(id);
        }
    }

    private int yOf(int index) {
        int y = TOP;
        for (int i = 0; i < index; i++) y += items.get(i).isSection() ? SECTION_H : ITEM_H;
        return y;
    }

    private int indexAt(int py) {
        int y = TOP;
        for (int i = 0; i < items.size(); i++) {
            int h = items.get(i).isSection() ? SECTION_H : ITEM_H;
            if (py >= y && py < y + h) return items.get(i).isSection() ? -1 : i;
            y += h;
        }
        return -1;
    }

    private void ensureRunning() {
        if (!timer.isRunning()) timer.start();
    }

    private void tick() {
        selY += (selTarget - selY) * 0.24f;
        if (Math.abs(selTarget - selY) < 0.3f) selY = selTarget;
        hoverAlpha = Math.min(1f, hoverAlpha + 0.12f);
        if (selY == selTarget && hoverAlpha >= 1f) timer.stop();
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(218, yOf(items.size()) + TOP);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        int w = getWidth();

        // Hintergrund
        g2.setPaint(new GradientPaint(0, 0, new Color(0x121820), 0, getHeight(), new Color(0x0C1016)));
        g2.fillRect(0, 0, w, getHeight());
        g2.setColor(FTheme.LINE);
        g2.fillRect(w - 1, 0, 1, getHeight());

        // Selektor
        if (selected >= 0) {
            RoundRectangle2D sel = new RoundRectangle2D.Float(10, selY + 3, w - 22, ITEM_H - 6, 14, 14);
            FTheme.halo(g2, sel, FTheme.TEAL, 0.5f);
            g2.setPaint(new GradientPaint(10, 0, FTheme.alpha(FTheme.TEAL, 70), w - 12, 0, FTheme.alpha(FTheme.WINE, 70)));
            g2.fill(sel);
            g2.setColor(FTheme.alpha(FTheme.TEAL_LIGHT, 120));
            g2.draw(sel);
            // Reagenzglas-Strich links
            g2.setPaint(new GradientPaint(0, selY + 8, FTheme.TEAL_LIGHT, 0, selY + ITEM_H - 8, FTheme.WINE));
            g2.fill(new RoundRectangle2D.Float(3, selY + 8, 4, ITEM_H - 16, 4, 4));
        }

        int y = TOP;
        for (int i = 0; i < items.size(); i++) {
            FNavItem it = items.get(i);
            if (it.isSection()) {
                g2.setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD));
                g2.setColor(FTheme.TEXT_MUTED);
                g2.drawString(it.getLabel().toUpperCase(), 22, y + 20);
                y += SECTION_H;
                continue;
            }
            if (i == hoverIndex && i != selected) {
                g2.setColor(FTheme.alpha(Color.WHITE, (int) (14 * hoverAlpha)));
                g2.fill(new RoundRectangle2D.Float(10, y + 3, w - 22, ITEM_H - 6, 14, 14));
            }
            if (it.getGlyph() != null) {
                Graphics2D gi = (Graphics2D) g2.create();
                gi.translate(22, y + ITEM_H / 2 - 10);
                it.getGlyph().paintGlyph(gi, 20);
                gi.dispose();
            }
            g2.setFont(getFont());
            g2.setColor(i == selected ? Color.WHITE : FTheme.TEXT_DIM);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(it.getLabel(), 52, y + (ITEM_H + fm.getAscent() - fm.getDescent()) / 2);
            if (it.getBadge() != null) {
                g2.setFont(FTheme.FONT_SMALL);
                FontMetrics bm = g2.getFontMetrics();
                int bw = bm.stringWidth(it.getBadge()) + 12;
                RoundRectangle2D b = new RoundRectangle2D.Float(w - bw - 18, y + ITEM_H / 2f - 9, bw, 18, 18, 18);
                g2.setColor(FTheme.alpha(FTheme.MAGENTA, 60));
                g2.fill(b);
                g2.setColor(FTheme.alpha(FTheme.MAGENTA, 160));
                g2.draw(b);
                g2.setColor(FTheme.TEXT);
                g2.drawString(it.getBadge(), (float) b.getX() + 6, y + ITEM_H / 2f + bm.getAscent() / 2f - 2);
            }
            y += ITEM_H;
        }
        g2.dispose();
    }
}
