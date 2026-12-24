package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.beans.PropertyChangeListener;
import javax.swing.*;
import javax.swing.plaf.basic.BasicSpinnerUI;

/** Zahlenfeld im Glas-Look, passend zu {@link FTextField} und {@link FComboBox}: dunkles Feld, gemalte Pfeile. */
public class FSpinner extends JSpinner {

    private static final int ARC = 10;
    /** Breite der Pfeile. */
    private static final int ARROWS = 15;

    public FSpinner(SpinnerModel model) {
        super(model);
        setOpaque(false);
        setFont(FTheme.FONT);
        setForeground(FTheme.TEXT);
        setBackground(FTheme.PANEL_2);
        styleEditor();
    }

    /** Ganze Zahlen von min bis max. */
    public FSpinner(int value, int min, int max, int step) {
        this(new SpinnerNumberModel(value, min, max, step));
    }

    @Override
    public void updateUI() {
        setUI(new Delegate());
    }

    @Override
    public void setEditor(JComponent editor) {
        super.setEditor(editor);
        styleEditor();
    }

    @Override
    public void setEnabled(boolean on) {
        super.setEnabled(on);
        JTextField f = field();
        if (f != null) f.setForeground(on ? getForeground() : FTheme.TEXT_MUTED);
        repaint();
    }

    private JTextField field() {
        JComponent e = getEditor();
        return e instanceof DefaultEditor ? ((DefaultEditor) e).getTextField() : null;
    }

    private void styleEditor() {
        JTextField f = field();
        if (f == null) return;
        getEditor().setOpaque(false);
        f.setOpaque(false);
        f.setBorder(BorderFactory.createEmptyBorder());
        f.setFont(FTheme.FONT);
        f.setForeground(isEnabled() ? FTheme.TEXT : FTheme.TEXT_MUTED);
        f.setDisabledTextColor(FTheme.TEXT_MUTED);
        f.setCaretColor(FTheme.TEAL_LIGHT);
        f.setSelectionColor(FTheme.alpha(FTheme.TEAL, 120));
        f.setSelectedTextColor(Color.WHITE);
        f.setHorizontalAlignment(SwingConstants.LEADING);
        for (java.awt.event.FocusListener l : f.getFocusListeners()) if (l instanceof Redraw) return;
        f.addFocusListener(new Redraw());
    }

    /** Der Rahmen leuchtet, solange das Textfeld im Innern den Fokus hat. */
    private final class Redraw extends FocusAdapter {
        @Override public void focusGained(FocusEvent e) { repaint(); }
        @Override public void focusLost(FocusEvent e) { repaint(); }
    }

    @Override
    protected void paintComponent(Graphics g) {
        FFieldBorder.paintFieldBackground(g, this);
        super.paintComponent(g);
    }

    /** Wie {@link FFieldBorder}, aber mit dem Fokus des inneren Textfelds und schmalerem Rand rechts für die Pfeile. */
    private static final class Rand extends javax.swing.border.AbstractBorder {
        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
            JTextField f = ((FSpinner) c).field();
            boolean focus = f != null && f.isFocusOwner();
            Graphics2D g2 = (Graphics2D) g.create();
            FTheme.hints(g2);
            RoundRectangle2D r = new RoundRectangle2D.Float(x + 4, y + 4, w - 9, h - 9, ARC, ARC);
            if (focus) FTheme.halo(g2, r, FTheme.TEAL, 0.8f);
            g2.setColor(focus ? FTheme.TEAL : c.isEnabled() ? FTheme.LINE_STRONG : FTheme.LINE);
            g2.setStroke(new BasicStroke(focus ? 1.4f : 1f));
            g2.draw(r);
            g2.dispose();
        }

        @Override public Insets getBorderInsets(Component c) { return new Insets(9, 12, 9, 8); }

        @Override public Insets getBorderInsets(Component c, Insets i) {
            i.set(9, 12, 9, 8);
            return i;
        }
    }

    /** Text links, Pfeile rechts übereinander, alles innerhalb des Rahmens. */
    private static final class Aufteilung implements LayoutManager {

        private Component editor, next, previous;

        @Override public void addLayoutComponent(String name, Component c) {
            if ("Editor".equals(name)) editor = c;
            else if ("Next".equals(name)) next = c;
            else if ("Previous".equals(name)) previous = c;
        }

        @Override public void removeLayoutComponent(Component c) {
            if (c == editor) editor = null;
            else if (c == next) next = null;
            else if (c == previous) previous = null;
        }

        @Override public Dimension preferredLayoutSize(Container p) {
            Insets in = p.getInsets();
            Dimension e = editor == null ? new Dimension() : editor.getPreferredSize();
            return new Dimension(in.left + e.width + ARROWS + in.right, in.top + e.height + in.bottom);
        }

        @Override public Dimension minimumLayoutSize(Container p) {
            return preferredLayoutSize(p);
        }

        @Override public void layoutContainer(Container p) {
            Insets in = p.getInsets();
            int x = p.getWidth() - in.right - ARROWS, top = 6, h = p.getHeight() - 2 * top - 1, half = h / 2;
            if (editor != null) editor.setBounds(in.left, in.top, Math.max(0, x - in.left), p.getHeight() - in.top - in.bottom);
            if (next != null) next.setBounds(x, top, ARROWS, half);
            if (previous != null) previous.setBounds(x, top + half, ARROWS, h - half);
        }
    }

    private static final class Delegate extends BasicSpinnerUI {

        @Override
        protected void installDefaults() {
            super.installDefaults();
            spinner.setOpaque(false);
            spinner.setBorder(new Rand());
        }

        @Override
        protected LayoutManager createLayout() {
            return new Aufteilung();
        }

        /** Die Oberfläche richtet den Editor beim Wechsel neu ein – Rahmen und Farben bleiben die des Zahlenfelds. */
        @Override
        protected PropertyChangeListener createPropertyChangeListener() {
            PropertyChangeListener basic = super.createPropertyChangeListener();
            return e -> {
                basic.propertyChange(e);
                if ("editor".equals(e.getPropertyName())) ((FSpinner) spinner).styleEditor();
            };
        }

        @Override
        protected Component createNextButton() {
            Component b = arrow(true);
            b.setName("Spinner.nextButton");
            installNextButtonListeners(b);
            return b;
        }

        @Override
        protected Component createPreviousButton() {
            Component b = arrow(false);
            b.setName("Spinner.previousButton");
            installPreviousButtonListeners(b);
            return b;
        }

        private static JButton arrow(boolean up) {
            JButton b = new JButton() {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    FTheme.hints(g2);
                    float x = getWidth() / 2f, y = getHeight() / 2f + (up ? 1.5f : -1.5f), s = up ? -1 : 1;
                    if (getModel().isRollover() && isEnabled()) {
                        g2.setColor(FTheme.alpha(FTheme.TEAL, getModel().isPressed() ? 90 : 45));
                        g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 5, 5));
                    }
                    Path2D p = new Path2D.Float();
                    p.moveTo(x - 4, y - 2 * s);
                    p.lineTo(x + 4, y - 2 * s);
                    p.lineTo(x, y + 2.5f * s);
                    p.closePath();
                    g2.setColor(!isEnabled() ? FTheme.TEXT_MUTED : up ? FTheme.TEAL_LIGHT : FTheme.MAGENTA);
                    g2.fill(p);
                    g2.dispose();
                }
            };
            b.setOpaque(false);
            b.setContentAreaFilled(false);
            b.setBorderPainted(false);
            b.setBorder(BorderFactory.createEmptyBorder());
            b.setRolloverEnabled(true);
            b.setFocusable(false);
            b.setPreferredSize(new Dimension(ARROWS, 9));
            return b;
        }
    }
}
