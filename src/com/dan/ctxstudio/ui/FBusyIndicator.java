package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;

/** Kleine Liquid-Röhre mit laufender Welle, solange gearbeitet wird. */
public class FBusyIndicator extends JComponent {

    private int busyCount;
    private float phase;
    private float alpha;
    private final Timer timer;

    public FBusyIndicator() {
        setOpaque(false);
        setPreferredSize(new Dimension(90, 14));
        timer = new Timer(16, e -> {
            phase += 0.035f;
            if (phase > 1f) phase -= 1f;
            alpha += ((busyCount > 0 ? 1f : 0f) - alpha) * 0.15f;
            if (busyCount == 0 && alpha < 0.02f) { alpha = 0f; ((Timer) e.getSource()).stop(); }
            repaint();
        });
    }

    public synchronized void begin() {
        busyCount++;
        if (!timer.isRunning()) timer.start();
    }

    public synchronized void end() {
        busyCount = Math.max(0, busyCount - 1);
    }

    public boolean isBusy() { return busyCount > 0; }

    @Override
    protected void paintComponent(Graphics g) {
        if (alpha <= 0f) return;
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        int w = getWidth(), h = getHeight();
        RoundRectangle2D r = new RoundRectangle2D.Float(1, 2, w - 3, h - 4, h - 4, h - 4);
        g2.setColor(new Color(0x0A0E13));
        g2.fill(r);
        Shape old = g2.getClip();
        g2.clip(r);
        float seg = w * 0.45f;
        float x = -seg + phase * (w + seg);
        g2.setPaint(new GradientPaint(x, 0, FTheme.alpha(FTheme.WINE, 0), x + seg / 2, 0, FTheme.TEAL, true));
        g2.fill(new Rectangle2D.Float(x, 0, seg, h));
        g2.setClip(old);
        g2.setColor(FTheme.GLASS_RIM);
        g2.draw(r);
        g2.dispose();
    }
}
