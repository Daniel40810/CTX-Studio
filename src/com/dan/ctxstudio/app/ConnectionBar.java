package com.dan.ctxstudio.app;

import com.dan.ctxstudio.dal.*;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.ConnectionProfile;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.io.IOException;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Obere Leiste: Profilwahl, Verbinden/Trennen, Verbindungs-Pille. */
public class ConnectionBar extends JPanel {

    private final ProfileStore store = new ProfileStore();
    private List<ConnectionProfile> profiles;
    private final FComboBox<ConnectionProfile> combo = new FComboBox<>();
    private final FButton connect = new FButton("Verbinden", FGlyph.PLUG, FButtonVariant.PRIMARY);
    private final StatusPill pill = new StatusPill();

    public ConnectionBar() {
        super(new BorderLayout(10, 0));
        setOpaque(false);
        setBorder(new EmptyBorder(8, 14, 8, 14));
        FToolbar left = new FToolbar();
        left.add(FLabel.caption("Profil"));
        combo.setPreferredSize(new Dimension(220, 38));
        left.add(combo);
        FButton edit = new FButton("", FGlyph.GEAR, FButtonVariant.GHOST);
        edit.setToolTipText("Verbindungsprofile bearbeiten");
        edit.addActionListener(e -> editProfiles());
        left.add(edit);
        left.add(connect);
        add(left, BorderLayout.WEST);
        add(pill, BorderLayout.EAST);
        connect.addActionListener(e -> toggle());
        reloadProfiles(null);
        StudioContext.get().addSessionListener(s -> {
            connect.setText(s == null ? "Verbinden" : "Trennen");
            connect.setVariant(s == null ? FButtonVariant.PRIMARY : FButtonVariant.DANGER);
            combo.setEnabled(s == null);
            pill.setSession(s);
        });
    }

    private void reloadProfiles(ConnectionProfile select) {
        profiles = store.load();
        combo.removeAllItems();
        for (ConnectionProfile p : profiles) combo.addItem(p);
        if (select != null) {
            for (ConnectionProfile p : profiles) if (p.getName().equals(select.getName())) combo.setSelectedItem(p);
        }
    }

    private void editProfiles() {
        ProfileDialog d = new ProfileDialog(SwingUtilities.getWindowAncestor(this), profiles, (ConnectionProfile) combo.getSelectedItem());
        if (d.showDialog()) {
            try {
                store.save(d.getProfiles());
                SqlLog.ok("Verbindungsprofile gespeichert.");
            } catch (IOException ex) {
                FDialogs.error(this, "Profile speichern", ex);
            }
            ConnectionProfile sel = d.getSelectedProfile();
            reloadProfiles(sel);
            // nicht gespeichertes Passwort für diese Sitzung merken
            for (ConnectionProfile p : profiles) {
                for (ConnectionProfile q : d.getProfiles()) {
                    if (p.getName().equals(q.getName()) && !q.isSavePassword()) p.setPassword(q.getPassword());
                }
            }
        }
    }

    private void toggle() {
        StudioContext ctx = StudioContext.get();
        if (ctx.isConnected()) {
            ctx.setSession(null);
            return;
        }
        ConnectionProfile p = (ConnectionProfile) combo.getSelectedItem();
        if (p == null) {
            editProfiles();
            return;
        }
        String pw = p.getPassword();
        if (pw == null || pw.isEmpty()) {
            pw = askPassword(p);
            if (pw == null) return;
        }
        final String password = pw;
        connect.setEnabled(false);
        ctx.getBusy().begin();
        ctx.status("Verbinde mit " + p.getName() + " …");
        new SwingWorker<CtxSession, Void>() {
            @Override protected CtxSession doInBackground() throws Exception {
                return CtxSession.open(p, password);
            }
            @Override protected void done() {
                connect.setEnabled(true);
                ctx.getBusy().end();
                try {
                    CtxSession s = get();
                    ctx.setSession(s);
                    ctx.status("Verbunden: " + s.getUser() + " @ " + p.getName());
                    SqlLog.ok("Verbunden als " + s.getUser() + " – " + s.getDbVersion() + " – Oracle Text " + s.getCtxVersion());
                } catch (Exception ex) {
                    Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                    SqlLog.error("Verbindung fehlgeschlagen: " + c.getMessage(), c);
                    ctx.status("Verbindung fehlgeschlagen");
                    FDialogs.error(ConnectionBar.this, "Verbindung fehlgeschlagen", c);
                }
            }
        }.execute();
    }

    private String askPassword(ConnectionProfile p) {
        FDialog d = new FDialog(SwingUtilities.getWindowAncestor(this), "Anmeldung – " + p.getName());
        d.setLogo(FGlyph.PLUG);
        FPasswordField pf = new FPasswordField();
        pf.setColumns(24);
        d.getBody().add(new Forms().add("Passwort für " + p.getUser(), pf).panel());
        d.addOkCancel("Verbinden");
        SwingUtilities.invokeLater(pf::requestFocusInWindow);
        return d.showDialog() ? new String(pf.getPassword()) : null;
    }

    /** Pille mit pulsierender Statuslampe. */
    static class StatusPill extends JComponent {
        private CtxSession session;
        private float pulse;
        private final Timer timer = new Timer(40, e -> { pulse += 0.08f; repaint(); });

        StatusPill() {
            setPreferredSize(new Dimension(420, 38));
        }

        void setSession(CtxSession s) {
            session = s;
            if (s != null) timer.start(); else timer.stop();
            repaint();
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            FTheme.hints(g2);
            String text = session == null ? "Nicht verbunden"
                    : session.getUser() + " @ " + session.getProfile().getName() + "  ·  Oracle Text " + session.getCtxVersion();
            g2.setFont(FTheme.FONT_BOLD);
            FontMetrics fm = g2.getFontMetrics();
            int w = Math.min(getWidth() - 4, fm.stringWidth(text) + 44);
            int x = getWidth() - w - 2;
            RoundRectangle2D r = new RoundRectangle2D.Float(x, 4, w, getHeight() - 8, getHeight() - 8, getHeight() - 8);
            FTheme.glass(g2, r, 0f);
            Color lamp = session == null ? FTheme.TEXT_MUTED : (session.isCtxAvailable() ? FTheme.OK : FTheme.WARN);
            float a = session == null ? 0f : (float) (0.5 + 0.5 * Math.sin(pulse));
            int cy = getHeight() / 2;
            g2.setColor(FTheme.alpha(lamp, (int) (60 * a)));
            g2.fillOval(x + 10, cy - 9, 18, 18);
            g2.setColor(lamp);
            g2.fillOval(x + 14, cy - 5, 10, 10);
            g2.setColor(FTheme.TEXT);
            g2.drawString(text, x + 34, cy + (fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }
}
