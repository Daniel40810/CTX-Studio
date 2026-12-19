package com.dan.ctxstudio.ui;

import com.dan.ctxstudio.icons.FIcon;
import com.dan.ctxstudio.icons.FGlyph;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import javax.swing.*;

/**
 * Titelleiste im DFrame-Stil (Dunkelcyan → Magenta), Drag-to-Move, gemalte Fensterknöpfe.
 */
public class FTitleBar extends JComponent {

    public static final int HEIGHT = 38;

    private final Window window;
    private String title;
    private FIcon logo = FGlyph.INDEX;
    private final boolean frameButtons;
    private Point dragStart;
    private int hoverBtn = -1;
    private Color left = FTheme.DARK_CYAN;
    private Color right = FTheme.MAGENTA;
    private JComponent trailing;

    public FTitleBar(Window window, String title, boolean frameButtons) {
        this.window = window;
        this.title = title;
        this.frameButtons = frameButtons;
        setLayout(null);
        setPreferredSize(new Dimension(400, HEIGHT));
        MouseAdapter ma = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                int b = buttonAt(e.getX());
                if (b < 0) dragStart = e.getPoint();
            }
            @Override public void mouseReleased(MouseEvent e) {
                int b = buttonAt(e.getX());
                dragStart = null;
                if (b >= 0 && b == hoverBtn) click(b);
            }
            @Override public void mouseDragged(MouseEvent e) {
                if (dragStart == null || isMaximized()) return;
                Point p = e.getLocationOnScreen();
                window.setLocation(p.x - dragStart.x, p.y - dragStart.y);
            }
            @Override public void mouseMoved(MouseEvent e) {
                int b = buttonAt(e.getX());
                if (b != hoverBtn) { hoverBtn = b; repaint(); }
            }
            @Override public void mouseExited(MouseEvent e) { hoverBtn = -1; repaint(); }
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && frameButtons && buttonAt(e.getX()) < 0) click(1);
            }
        };
        addMouseListener(ma);
        addMouseMotionListener(ma);
    }

    /** Optionale Komponente rechts in der Leiste (vor den Fensterknöpfen). */
    public void setTrailing(JComponent c) {
        if (trailing != null) remove(trailing);
        trailing = c;
        if (c != null) add(c);
        revalidate();
        repaint();
    }

    @Override
    public void doLayout() {
        if (trailing != null) {
            Dimension d = trailing.getPreferredSize();
            int x = getWidth() - buttonCount() * 46 - d.width - 10;
            trailing.setBounds(x, (HEIGHT - d.height) / 2, d.width, d.height);
        }
    }

    private int buttonCount() { return frameButtons ? 3 : 1; }

    private int buttonAt(int x) {
        int n = buttonCount();
        int start = getWidth() - n * 46;
        if (x < start) return -1;
        int idx = (x - start) / 46;
        return frameButtons ? idx : 2;
    }

    private boolean isMaximized() {
        return window instanceof Frame && (((Frame) window).getExtendedState() & Frame.MAXIMIZED_BOTH) != 0;
    }

    private void click(int b) {
        if (b == 0 && window instanceof Frame) {
            ((Frame) window).setExtendedState(Frame.ICONIFIED);
        } else if (b == 1 && window instanceof Frame) {
            Frame f = (Frame) window;
            f.setExtendedState(isMaximized() ? Frame.NORMAL : Frame.MAXIMIZED_BOTH);
        } else if (b == 2) {
            window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        int w = getWidth(), h = getHeight();
        g2.setPaint(new GradientPaint(0, 0, left, w, 0, right));
        g2.fillRect(0, 0, w, h);
        g2.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, 45), 0, h * 0.6f, new Color(255, 255, 255, 0)));
        g2.fillRect(0, 0, w, h / 2);
        g2.setColor(new Color(0, 0, 0, 70));
        g2.fillRect(0, h - 1, w, 1);

        int x = 14;
        if (logo != null) {
            Graphics2D gi = (Graphics2D) g2.create();
            gi.translate(x, (h - 20) / 2);
            logo.paintGlyph(gi, 20);
            gi.dispose();
            x += 28;
        }
        g2.setFont(FTheme.FONT_BOLD);
        FontMetrics fm = g2.getFontMetrics();
        int ty = (h + fm.getAscent() - fm.getDescent()) / 2;
        g2.setColor(new Color(0, 0, 0, 80));
        g2.drawString(title, x, ty + 1);
        g2.setColor(Color.WHITE);
        g2.drawString(title, x, ty);

        int n = buttonCount();
        int start = w - n * 46;
        for (int i = 0; i < n; i++) {
            int kind = frameButtons ? i : 2;
            int bx = start + i * 46;
            if (hoverBtn == kind) {
                g2.setColor(kind == 2 ? new Color(0xC0392B) : new Color(255, 255, 255, 40));
                g2.fillRect(bx, 0, 46, h);
            }
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int cx = bx + 23, cy = h / 2;
            if (kind == 0) {
                g2.draw(new Line2D.Float(cx - 5, cy, cx + 5, cy));
            } else if (kind == 1) {
                if (isMaximized()) {
                    g2.draw(new Rectangle2D.Float(cx - 5, cy - 3, 8, 8));
                    g2.draw(new Line2D.Float(cx - 3, cy - 5, cx + 5, cy - 5));
                    g2.draw(new Line2D.Float(cx + 5, cy - 5, cx + 5, cy + 3));
                } else {
                    g2.draw(new Rectangle2D.Float(cx - 5, cy - 5, 10, 10));
                }
            } else {
                g2.draw(new Line2D.Float(cx - 5, cy - 5, cx + 5, cy + 5));
                g2.draw(new Line2D.Float(cx + 5, cy - 5, cx - 5, cy + 5));
            }
        }
        g2.dispose();
    }

    public String getTitle() { return title; }
    public void setTitle(String t) { this.title = t; repaint(); }
    public FIcon getLogo() { return logo; }
    public void setLogo(FIcon l) { this.logo = l; repaint(); }
    public void setColors(Color left, Color right) { this.left = left; this.right = right; repaint(); }
}
