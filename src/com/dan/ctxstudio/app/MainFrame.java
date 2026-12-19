package com.dan.ctxstudio.app;

import com.dan.ctxstudio.dal.SqlLog;
import com.dan.ctxstudio.icons.AppIcon;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Hauptfenster: Navigation links, Verbindungsleiste oben, Module mittig, Protokoll unten. */
public class MainFrame extends FStudioFrame {

    private final FNavRail nav = new FNavRail();
    private final CardLayout cards = new CardLayout();
    private final JPanel center = new JPanel(cards);
    private final Map<String, StudioModule> modules = new LinkedHashMap<>();
    private final FLogPanel log = new FLogPanel();
    private final FSplitPane split;
    private final JLabel statusText = FLabel.dim("Bereit.");
    private int lastDivider = -1;

    public MainFrame() {
        super("CTX Studio Deluxe – Oracle Text Laboratory");
        StudioContext ctx = StudioContext.get();
        ctx.setRoot(this);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { exit(); }
        });

        SqlLog.addListener((level, text) -> log.append(FLogPanel.Level.valueOf(level.name()), text));

        center.setOpaque(false);
        JPanel main = new JPanel(new BorderLayout());
        main.setBackground(FTheme.BG);
        ConnectionBar bar = new ConnectionBar();
        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(bar, BorderLayout.CENTER);
        JComponent line = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setPaint(new GradientPaint(0, 0, FTheme.alpha(FTheme.TEAL, 140), getWidth(), 0, FTheme.alpha(FTheme.WINE, 30)));
                g2.fillRect(0, 0, getWidth(), 1);
            }
        };
        line.setPreferredSize(new Dimension(10, 1));
        north.add(line, BorderLayout.SOUTH);
        main.add(north, BorderLayout.NORTH);
        main.add(center, BorderLayout.CENTER);

        JPanel logWrap = new JPanel(new BorderLayout());
        logWrap.setBackground(FTheme.BG);
        logWrap.setBorder(new EmptyBorder(4, 10, 6, 10));
        JPanel logHead = new JPanel(new BorderLayout());
        logHead.setOpaque(false);
        logHead.add(FLabel.caption("Protokoll"), BorderLayout.WEST);
        FToolbar lt = new FToolbar();
        FButton clear = new FButton("Leeren");
        clear.addActionListener(e -> log.clear());
        FButton script = new FButton("Session-Script", FGlyph.SCRIPT, FButtonVariant.GHOST);
        script.setToolTipText("Alle verändernden Statements dieser Sitzung als SQL-Script speichern");
        script.addActionListener(e -> exportScript());
        lt.add(script);
        lt.add(clear);
        logHead.add(lt, BorderLayout.EAST);
        logWrap.add(logHead, BorderLayout.NORTH);
        logWrap.add(log, BorderLayout.CENTER);

        split = new FSplitPane(JSplitPane.VERTICAL_SPLIT, main, logWrap);
        split.setResizeWeight(1.0);

        JPanel body = new JPanel(new BorderLayout());
        body.setBackground(FTheme.BG);
        JScrollPane navScroll = new JScrollPane(nav, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        navScroll.setBorder(null);
        navScroll.getVerticalScrollBar().setUI(new FScrollBarUI());
        navScroll.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        navScroll.getViewport().setBackground(new Color(0x0C1016));
        body.add(navScroll, BorderLayout.WEST);
        body.add(split, BorderLayout.CENTER);
        body.add(statusBar(), BorderLayout.SOUTH);
        getComponentPane().add(body, BorderLayout.CENTER);

        nav.addSelectionListener(this::show);
        ctx.addStatusListener(statusText::setText);
        ctx.addSessionListener(s -> {
            for (StudioModule m : modules.values()) m.sessionChanged(s);
            setTitle("CTX Studio Deluxe – " + (s == null ? "nicht verbunden" : s.getUser() + " @ " + s.getProfile().getName()));
        });
        // Normale Größe (nach „Wiederherstellen“): 1440 × 900, auf kleineren Bildschirmen 90 % der freien Fläche
        Rectangle scr = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setPreferredFrameSize(new Dimension(Math.min(1440, scr.width * 9 / 10), Math.min(900, scr.height * 9 / 10)));
        setLocationRelativeTo(null);
        // Programmsymbol mit Goldkante: Taskleiste, Alt+Tab und links in der eigenen Titelleiste
        setIconImages(AppIcon.images());
        getTitleBar().setLogo(AppIcon.INSTANCE);
        SwingUtilities.invokeLater(() -> split.setDividerLocation(split.getHeight() - 170));
    }

    private JComponent statusBar() {
        JPanel sb = new JPanel(new BorderLayout(10, 0)) {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(new Color(0x0A0D12));
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(FTheme.LINE);
                g.fillRect(0, 0, getWidth(), 1);
            }
        };
        sb.setBorder(new EmptyBorder(4, 12, 4, 12));
        sb.add(StudioContext.get().getBusy(), BorderLayout.WEST);
        sb.add(statusText, BorderLayout.CENTER);
        FButton toggleLog = new FButton("Protokoll");
        toggleLog.setFont(FTheme.FONT_SMALL);
        toggleLog.setMargin(new Insets(2, 10, 2, 10));
        toggleLog.addActionListener(e -> toggleLog());
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        right.add(FLabel.dim("CTX Studio Deluxe 1.0  ·  com.dan"));
        right.add(toggleLog);
        sb.add(right, BorderLayout.EAST);
        return sb;
    }

    private void toggleLog() {
        int max = split.getMaximumDividerLocation();
        if (split.getDividerLocation() >= max - 5) {
            split.setDividerLocation(lastDivider > 0 ? lastDivider : split.getHeight() - 170);
        } else {
            lastDivider = split.getDividerLocation();
            split.setDividerLocation(1.0);
        }
    }

    public void addSection(String label) {
        nav.addItem(FNavItem.section(label));
    }

    public void addModule(StudioModule m) {
        addModule(m, null);
    }

    public void addModule(StudioModule m, String badge) {
        modules.put(m.getId(), m);
        center.add(m.getView(), m.getId());
        FNavItem item = new FNavItem(m.getId(), m.getTitle(), m.getGlyph());
        if (badge != null) item.badge(badge);
        nav.addItem(item);
    }

    public void show(String id) {
        StudioModule m = modules.get(id);
        if (m == null) return;
        cards.show(center, id);
        if (!id.equals(nav.getSelectedId())) nav.setSelectedId(id);
        m.shown();
    }

    private void exportScript() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("ctx_studio_session.sql"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try (Writer w = new OutputStreamWriter(new FileOutputStream(fc.getSelectedFile()), StandardCharsets.UTF_8)) {
            w.write(SqlLog.script());
            SqlLog.ok("Session-Script gespeichert: " + fc.getSelectedFile());
        } catch (IOException ex) {
            FDialogs.error(this, "Script speichern", ex);
        }
    }

    private void exit() {
        StudioContext.get().setSession(null);
        dispose();
        System.exit(0);
    }
}
