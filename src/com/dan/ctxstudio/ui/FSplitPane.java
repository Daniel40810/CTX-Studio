package com.dan.ctxstudio.ui;

import java.awt.*;
import javax.swing.*;
import javax.swing.plaf.basic.*;

/** SplitPane mit schmalem Liquid-Divider. */
public class FSplitPane extends JSplitPane {

    public FSplitPane(int orientation, Component a, Component b) {
        super(orientation, a, b);
        setBorder(null);
        setOpaque(false);
        setDividerSize(7);
        setContinuousLayout(true);
    }

    /**
     * Setzt die Divider-Position als Anteil (0..1), sobald die SplitPane sichtbar ist.
     * Erst danach, per invokeLater – vorher setzt BasicSplitPaneUI die Position beim ersten Layout
     * wieder auf die Vorzugsgrößen zurück.
     */
    public void setInitialRatio(double ratio) {
        applyOnce(() -> (int) ((getOrientation() == HORIZONTAL_SPLIT ? getWidth() : getHeight()) * ratio));
    }

    /**
     * Gibt der rechten (unteren) Seite beim ersten Anzeigen eine feste Größe in Pixeln. Zusammen mit
     * {@code setResizeWeight(1.0)} bleibt sie so, auch wenn äußere Teiler danach noch verschoben werden.
     */
    public void setInitialTrailingSize(int px) {
        applyOnce(() -> Math.max(0, (getOrientation() == HORIZONTAL_SPLIT ? getWidth() : getHeight()) - px - getDividerSize()));
    }

    /**
     * Wie {@link #setInitialTrailingSize(int)}, die linke (obere) Seite behält dabei aber mindestens
     * {@code minLeading} Pixel – bei wenig Platz geht der Rest zulasten der rechten (unteren) Seite.
     */
    public void setInitialTrailingSize(int px, int minLeading) {
        applyOnce(() -> Math.max(minLeading, (getOrientation() == HORIZONTAL_SPLIT ? getWidth() : getHeight()) - px - getDividerSize()));
    }

    /** Setzt die Divider-Position in Pixeln, sobald die SplitPane sichtbar ist. */
    public void setInitialLocation(int px) {
        applyOnce(() -> px);
    }

    private void applyOnce(java.util.function.IntSupplier location) {
        final boolean[] done = {false};
        Runnable apply = () -> {
            int total = getOrientation() == HORIZONTAL_SPLIT ? getWidth() : getHeight();
            if (done[0] || total <= 0 || !isShowing()) return;
            done[0] = true;
            setDividerLocation(location.getAsInt());
        };
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                SwingUtilities.invokeLater(apply);
            }
        });
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                SwingUtilities.invokeLater(apply);
            }
        });
    }

    @Override
    public void updateUI() {
        setUI(new BasicSplitPaneUI() {
            @Override public BasicSplitPaneDivider createDefaultDivider() {
                return new BasicSplitPaneDivider(this) {
                    @Override public void paint(Graphics g) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        FTheme.hints(g2);
                        int w = getWidth(), h = getHeight();
                        g2.setColor(FTheme.BG);
                        g2.fillRect(0, 0, w, h);
                        if (orientation == HORIZONTAL_SPLIT) {
                            g2.setPaint(new GradientPaint(0, h / 2f - 20, FTheme.TEAL, 0, h / 2f + 20, FTheme.WINE));
                            g2.fillRoundRect(w / 2 - 1, h / 2 - 20, 3, 40, 3, 3);
                        } else {
                            g2.setPaint(new GradientPaint(w / 2f - 20, 0, FTheme.WINE, w / 2f + 20, 0, FTheme.TEAL));
                            g2.fillRoundRect(w / 2 - 20, h / 2 - 1, 40, 3, 3, 3);
                        }
                        g2.dispose();
                    }
                    @Override public void setBorder(javax.swing.border.Border b) { }
                };
            }
        });
        setBorder(null);
    }
}
