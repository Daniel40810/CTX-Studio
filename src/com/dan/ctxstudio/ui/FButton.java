package com.dan.ctxstudio.ui;

import com.dan.ctxstudio.icons.FIcon;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import javax.swing.*;

/**
 * Glas-/Liquid-Button im F-Style mit Hover-, Press- und Fokus-Animation (ein 16ms-Timer).
 */
public class FButton extends JButton {

    private FButtonVariant variant = FButtonVariant.GHOST;
    private FIcon glyph;
    private int glyphSize = 16;
    private int arc = 14;

    private float hover, hoverTarget;
    private float press, pressTarget;
    private final Timer timer;

    public FButton() {
        this("");
    }

    public FButton(String text) {
        this(text, null, FButtonVariant.GHOST);
    }

    public FButton(String text, FIcon glyph, FButtonVariant variant) {
        super(text);
        this.glyph = glyph;
        this.variant = variant == null ? FButtonVariant.GHOST : variant;
        setOpaque(false);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setRolloverEnabled(true);
        setForeground(FTheme.TEXT);
        setFont(FTheme.FONT_BOLD);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setMargin(new Insets(6, 14, 6, 14));
        timer = new Timer(16, e -> tick());
        addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { hoverTarget = 1f; ensureRunning(); }
            @Override public void mouseExited(MouseEvent e) { hoverTarget = 0f; pressTarget = 0f; ensureRunning(); }
            @Override public void mousePressed(MouseEvent e) { if (isEnabled()) { pressTarget = 1f; ensureRunning(); } }
            @Override public void mouseReleased(MouseEvent e) { pressTarget = 0f; ensureRunning(); }
        });
    }

    private void ensureRunning() {
        if (!timer.isRunning()) timer.start();
    }

    private void tick() {
        hover += (hoverTarget - hover) * 0.22f;
        press += (pressTarget - press) * 0.3f;
        if (Math.abs(hoverTarget - hover) < 0.004f) hover = hoverTarget;
        if (Math.abs(pressTarget - press) < 0.004f) press = pressTarget;
        if (hover == hoverTarget && press == pressTarget) timer.stop();
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics fm = getFontMetrics(getFont());
        int w = fm.stringWidth(getText() == null ? "" : getText());
        Insets m = getMargin();
        int gw = glyph != null ? glyphSize + (w > 0 ? 8 : 0) : 0;
        int h = Math.max(fm.getHeight(), glyph != null ? glyphSize : 0) + m.top + m.bottom + 4;
        return new Dimension(w + gw + m.left + m.right, Math.max(32, h));
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        int w = getWidth(), h = getHeight();
        float lift = hover * 1f - press * 1f;
        RoundRectangle2D r = new RoundRectangle2D.Float(3, 3 - lift, w - 6, h - 7, arc, arc);
        boolean en = isEnabled();

        FTheme.shadow(g2, r, 3);
        Color top = variant.top, bottom = variant.bottom;
        if (!en) {
            top = FTheme.PANEL_3;
            bottom = FTheme.PANEL_2;
        } else if (variant == FButtonVariant.GHOST) {
            top = FTheme.blend(top, new Color(0x2E3D50), hover);
        } else {
            top = FTheme.blend(top, Color.WHITE, hover * 0.18f);
        }
        top = FTheme.blend(top, Color.BLACK, press * 0.25f);
        g2.setPaint(new GradientPaint(0, (float) r.getY(), top, 0, (float) (r.getY() + r.getHeight()), bottom));
        g2.fill(r);

        // Glanz
        Shape oldClip = g2.getClip();
        g2.clip(r);
        g2.setPaint(new GradientPaint(0, (float) r.getY(), new Color(255, 255, 255, 70),
                0, (float) (r.getY() + r.getHeight() * 0.5), new Color(255, 255, 255, 0)));
        g2.fill(new Rectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight() * 0.5));
        g2.setClip(oldClip);

        // Rand + Glow
        if (en && (hover > 0.01f || isFocusOwner())) {
            FTheme.halo(g2, r, variant == FButtonVariant.DANGER ? FTheme.ERROR : FTheme.TEAL,
                    Math.max(hover, isFocusOwner() ? 0.6f : 0f));
        }
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(en ? FTheme.blend(FTheme.GLASS_RIM, Color.WHITE, hover * 0.3f) : FTheme.LINE);
        g2.draw(r);

        // Inhalt
        String text = getText() == null ? "" : getText();
        FontMetrics fm = g2.getFontMetrics(getFont());
        int tw = fm.stringWidth(text);
        int gw = glyph != null ? glyphSize + (tw > 0 ? 8 : 0) : 0;
        int x = (int) ((w - tw - gw) / 2f);
        int cy = (int) (r.getY() + r.getHeight() / 2);
        if (glyph != null) {
            Graphics2D gi = (Graphics2D) g2.create();
            gi.translate(x, cy - glyphSize / 2);
            if (!en) gi.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.4f));
            glyph.paintGlyph(gi, glyphSize);
            gi.dispose();
            x += gw;
        }
        g2.setFont(getFont());
        int ty = cy + (fm.getAscent() - fm.getDescent()) / 2;
        g2.setColor(new Color(0, 0, 0, 90));
        g2.drawString(text, x, ty + 1);
        g2.setColor(en ? getForeground() : FTheme.TEXT_MUTED);
        g2.drawString(text, x, ty);
        g2.dispose();
    }

    // ---- Properties ----
    public FButtonVariant getVariant() { return variant; }
    public void setVariant(FButtonVariant v) { this.variant = v == null ? FButtonVariant.GHOST : v; repaint(); }
    public FIcon getGlyph() { return glyph; }
    public void setGlyph(FIcon glyph) { this.glyph = glyph; revalidate(); repaint(); }
    public int getGlyphSize() { return glyphSize; }
    public void setGlyphSize(int s) { this.glyphSize = s; revalidate(); repaint(); }
    public int getArc() { return arc; }
    public void setArc(int arc) { this.arc = arc; repaint(); }
}
