package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;

/**
 * Horizontales Reagenzglas (ReagenzglasBar quer): Füllstand 0..1 mit Overshoot+Settle,
 * Sinuswellen an der Front, optionaler Warnfarbe ab Schwellwert.
 */
public class FLiquidGauge extends JComponent {

    private enum Phase { IDLE, RISE, SETTLE }

    private double value;
    private double displayFill, targetFill, finalFill;
    private double overshootFactor = 0.08;
    private Phase phase = Phase.IDLE;
    private double waveOffset, waveAmp = 1.5;
    private String label = "";
    private String valueText;
    private double warnThreshold = 2.0; // >1 = aus
    private Color liquidTop = FTheme.TEAL;
    private Color liquidBottom = FTheme.WINE;
    private final Timer timer;

    public FLiquidGauge() {
        setOpaque(false);
        setPreferredSize(new Dimension(260, 58));
        timer = new Timer(16, e -> tick());
    }

    private void tick() {
        waveOffset += 0.09;
        if (phase == Phase.RISE) {
            displayFill += (targetFill - displayFill) * 0.07;
            if (Math.abs(targetFill - displayFill) < 0.003) phase = Phase.SETTLE;
            waveAmp = Math.min(4.0, waveAmp + 0.08);
        } else if (phase == Phase.SETTLE) {
            displayFill += (finalFill - displayFill) * 0.1;
            if (Math.abs(finalFill - displayFill) < 0.002) {
                displayFill = finalFill;
                phase = Phase.IDLE;
            }
        } else {
            waveAmp = Math.max(1.0, waveAmp * 0.97);
            if (waveAmp <= 1.01) timer.stop();
        }
        repaint();
    }

    public void setValue(double v) {
        value = Math.max(0, Math.min(1, v));
        finalFill = value;
        targetFill = finalFill >= displayFill ? Math.min(1.0, finalFill + overshootFactor) : Math.max(0, finalFill - overshootFactor * 0.5);
        phase = Phase.RISE;
        if (!timer.isRunning()) timer.start();
    }

    public double getValue() { return value; }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        int w = getWidth(), h = getHeight();
        g2.setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD));
        FontMetrics fm = g2.getFontMetrics();
        String vt = valueText != null ? valueText : Math.round(value * 100) + " %";
        int vw = fm.stringWidth(vt);
        String lb = label.toUpperCase();
        while (lb.length() > 1 && fm.stringWidth(lb) > w - vw - 16) lb = lb.substring(0, lb.length() - 2) + "…";
        g2.setColor(FTheme.TEXT_DIM);
        g2.drawString(lb, 4, fm.getAscent());
        g2.setColor(FTheme.TEXT);
        g2.drawString(vt, w - vw - 4, fm.getAscent());

        float ty = fm.getHeight() + 4, th = Math.max(14, h - ty - 4), tx = 2, tw = w - 4;
        // Röhre: abgerundet links, Halbkreis rechts (liegendes Reagenzglas)
        Area tube = new Area(new RoundRectangle2D.Float(tx, ty, tw - th / 2, th, th * 0.5f, th * 0.5f));
        tube.add(new Area(new Ellipse2D.Float(tx + tw - th, ty, th, th)));

        FTheme.shadow(g2, tube, 3);
        g2.setColor(new Color(0x0A0E13));
        g2.fill(tube);

        // Flüssigkeit
        Shape oldClip = g2.getClip();
        g2.clip(tube);
        boolean warn = displayFill >= warnThreshold;
        Color top = warn ? FTheme.WARN : liquidTop;
        Color bottom = warn ? new Color(0x8B2000) : liquidBottom;
        float fillX = (float) (tx + displayFill * tw);
        Path2D liq = new Path2D.Float();
        liq.moveTo(tx - 10, ty - 2);
        for (int i = 0; i <= 20; i++) {
            double frac = i / 20.0;
            double y = ty + frac * th;
            double wv = Math.sin(frac * Math.PI * 2.5 + waveOffset) * waveAmp + Math.sin(frac * Math.PI * 1.3 + waveOffset * 0.7) * waveAmp * 0.4;
            liq.lineTo(fillX + wv, y);
        }
        liq.lineTo(tx - 10, ty + th + 2);
        liq.closePath();
        if (displayFill > 0.001) {
            g2.setPaint(new GradientPaint(tx, 0, bottom, tx + tw, 0, top));
            g2.fill(liq);
            g2.setColor(new Color(255, 255, 255, 60));
            g2.fill(new Rectangle2D.Float(tx, ty + 2, fillX - tx, th * 0.25f));
        }
        // Glanz
        g2.setPaint(new GradientPaint(0, ty, new Color(255, 255, 255, 70), 0, ty + th * 0.5f, new Color(255, 255, 255, 0)));
        g2.fill(new Rectangle2D.Float(tx, ty, tw, th * 0.5f));
        g2.setColor(new Color(0, 0, 0, 50));
        g2.fill(new Rectangle2D.Float(tx, ty + th * 0.75f, tw, th * 0.25f));
        g2.setClip(oldClip);

        g2.setColor(FTheme.GLASS_RIM);
        g2.setStroke(new BasicStroke(1.4f));
        g2.draw(tube);
        // Skalenstriche
        g2.setColor(new Color(255, 255, 255, 40));
        for (int i = 1; i < 10; i++) {
            float x = tx + tw * i / 10f;
            g2.draw(new Line2D.Float(x, ty + 2, x, ty + (i == 5 ? 7 : 4)));
        }
        g2.dispose();
    }

    public String getLabel() { return label; }
    public void setLabel(String l) { this.label = l == null ? "" : l; repaint(); }
    public String getValueText() { return valueText; }
    public void setValueText(String t) { this.valueText = t; repaint(); }
    public double getWarnThreshold() { return warnThreshold; }
    public void setWarnThreshold(double t) { this.warnThreshold = t; repaint(); }
    public double getOvershootFactor() { return overshootFactor; }
    public void setOvershootFactor(double f) { this.overshootFactor = Math.max(0, Math.min(0.3, f)); }
    public Color getLiquidTop() { return liquidTop; }
    public void setLiquidTop(Color c) { this.liquidTop = c; repaint(); }
    public Color getLiquidBottom() { return liquidBottom; }
    public void setLiquidBottom(Color c) { this.liquidBottom = c; repaint(); }
}
