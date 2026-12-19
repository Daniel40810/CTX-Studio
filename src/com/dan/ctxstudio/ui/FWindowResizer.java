package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.event.*;

/** Resize an allen 8 Rändern eines randlosen Fensters (analog DResizer). */
public class FWindowResizer extends MouseAdapter {

    private static final int EDGE = 6;
    private final Window window;
    private int cursor = Cursor.DEFAULT_CURSOR;
    private Point start;
    private Rectangle startBounds;

    private FWindowResizer(Window w) { this.window = w; }

    public static void install(Window w, Component surface) {
        FWindowResizer r = new FWindowResizer(w);
        surface.addMouseListener(r);
        surface.addMouseMotionListener(r);
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        if (window instanceof Frame && (((Frame) window).getExtendedState() & Frame.MAXIMIZED_BOTH) != 0) {
            cursor = Cursor.DEFAULT_CURSOR;
        } else {
            cursor = detect(e.getPoint(), e.getComponent().getSize());
        }
        e.getComponent().setCursor(Cursor.getPredefinedCursor(cursor));
    }

    @Override
    public void mouseExited(MouseEvent e) {
        if (start == null) e.getComponent().setCursor(Cursor.getDefaultCursor());
    }

    @Override
    public void mousePressed(MouseEvent e) {
        if (cursor != Cursor.DEFAULT_CURSOR) {
            start = e.getLocationOnScreen();
            startBounds = window.getBounds();
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        start = null;
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (start == null) return;
        Point p = e.getLocationOnScreen();
        int dx = p.x - start.x, dy = p.y - start.y;
        Rectangle b = new Rectangle(startBounds);
        Dimension min = window.getMinimumSize();
        switch (cursor) {
            case Cursor.E_RESIZE_CURSOR: b.width += dx; break;
            case Cursor.S_RESIZE_CURSOR: b.height += dy; break;
            case Cursor.SE_RESIZE_CURSOR: b.width += dx; b.height += dy; break;
            case Cursor.W_RESIZE_CURSOR: b.x += dx; b.width -= dx; break;
            case Cursor.N_RESIZE_CURSOR: b.y += dy; b.height -= dy; break;
            case Cursor.NW_RESIZE_CURSOR: b.x += dx; b.width -= dx; b.y += dy; b.height -= dy; break;
            case Cursor.NE_RESIZE_CURSOR: b.width += dx; b.y += dy; b.height -= dy; break;
            case Cursor.SW_RESIZE_CURSOR: b.x += dx; b.width -= dx; b.height += dy; break;
            default: return;
        }
        if (b.width < min.width) {
            if (b.x != startBounds.x) b.x = startBounds.x + startBounds.width - min.width;
            b.width = min.width;
        }
        if (b.height < min.height) {
            if (b.y != startBounds.y) b.y = startBounds.y + startBounds.height - min.height;
            b.height = min.height;
        }
        window.setBounds(b);
        window.validate();
    }

    private int detect(Point p, Dimension s) {
        boolean l = p.x < EDGE, r = p.x >= s.width - EDGE, t = p.y < EDGE, bo = p.y >= s.height - EDGE;
        if (t && l) return Cursor.NW_RESIZE_CURSOR;
        if (t && r) return Cursor.NE_RESIZE_CURSOR;
        if (bo && l) return Cursor.SW_RESIZE_CURSOR;
        if (bo && r) return Cursor.SE_RESIZE_CURSOR;
        if (l) return Cursor.W_RESIZE_CURSOR;
        if (r) return Cursor.E_RESIZE_CURSOR;
        if (t) return Cursor.N_RESIZE_CURSOR;
        if (bo) return Cursor.S_RESIZE_CURSOR;
        return Cursor.DEFAULT_CURSOR;
    }
}
