package com.dan.ctxstudio.ui;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Randloses Hauptfenster (DFrame-Prinzip): Gradient-Titelleiste, abgerundete Ecken, Resize-Rand.
 * Inhalt über {@link #getComponentPane()}.
 */
public class FStudioFrame extends JFrame {

    private static final int ARC = 18;
    private final FTitleBar titleBar;
    private final JPanel componentPane;

    public FStudioFrame(String title) {
        super(title);
        setUndecorated(true);
        setMinimumSize(new Dimension(900, 600));
        JPanel root = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(FTheme.BG);
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        root.setBorder(new EmptyBorder(1, 1, 1, 1));
        titleBar = new FTitleBar(this, title, true);
        componentPane = new JPanel(new BorderLayout());
        componentPane.setBackground(FTheme.BG);
        root.add(titleBar, BorderLayout.NORTH);
        root.add(componentPane, BorderLayout.CENTER);
        setContentPane(root);
        FWindowResizer.install(this, root);
        addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent e) { updateShape(); }
        });
        addWindowStateListener(e -> updateShape());
    }

    /**
     * Ein randloses Fenster deckt beim Maximieren unter Windows die Taskleiste zu. Vor jedem Maximieren
     * (beim Start, über die Titelleiste) daher die Grenzen auf den Bildschirm ohne Taskleiste setzen –
     * neu je Aufruf, damit es auch auf einem anderen Monitor stimmt.
     */
    @Override
    public void setExtendedState(int state) {
        if ((state & MAXIMIZED_BOTH) == MAXIMIZED_BOTH) setMaximizedBounds(usableScreenBounds());
        super.setExtendedState(state);
    }

    /** Bildschirm, auf dem das Fenster steht, abzüglich Taskleiste (Screen-Insets). */
    private Rectangle usableScreenBounds() {
        GraphicsConfiguration gc = getGraphicsConfiguration();
        if (gc == null) {
            gc = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration();
        }
        Rectangle b = gc.getBounds();
        Insets in = Toolkit.getDefaultToolkit().getScreenInsets(gc);
        return new Rectangle(b.x + in.left, b.y + in.top,
                b.width - in.left - in.right, b.height - in.top - in.bottom);
    }

    private void updateShape() {
        try {
            if ((getExtendedState() & MAXIMIZED_BOTH) != 0) {
                setShape(null);
            } else {
                setShape(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), ARC, ARC));
            }
        } catch (UnsupportedOperationException | IllegalComponentStateException ex) {
            // Plattform ohne Shaped Windows: eckig weiter
        }
    }

    @Override
    public void setTitle(String title) {
        super.setTitle(title);
        if (titleBar != null) titleBar.setTitle(title);
    }

    public JPanel getComponentPane() { return componentPane; }

    public FTitleBar getTitleBar() { return titleBar; }

    public void setPreferredFrameSize(Dimension d) {
        setPreferredSize(d);
        pack();
    }

    public void setComponentPaneColor(Color c) { componentPane.setBackground(c); }
}
