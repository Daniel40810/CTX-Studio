package com.dan.ctxstudio.app;

import com.dan.ctxstudio.dal.*;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.ConnectionProfile;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/** Verwaltung der Verbindungsprofile mit Verbindungstest. */
public class ProfileDialog extends FDialog {

    private final DefaultListModel<ConnectionProfile> listModel = new DefaultListModel<>();
    private final JList<ConnectionProfile> list = new JList<>(listModel);
    private final FTextField name = new FTextField("", 22);
    private final FComboBox<ConnectionProfile.Mode> mode = new FComboBox<>(ConnectionProfile.Mode.values());
    private final FTextField host = new FTextField();
    private final FTextField port = new FTextField();
    private final FTextField service = new FTextField();
    private final FTextField url = new FTextField();
    private final FTextField user = new FTextField();
    private final FPasswordField password = new FPasswordField();
    private final FCheckBox savePw = new FCheckBox("Passwort speichern (nur Base64, nicht verschlüsselt)");
    private final FTextField driverJar = new FTextField();
    private final JLabel testResult = FLabel.dim(" ");
    private ConnectionProfile current;
    private boolean loading;

    public ProfileDialog(Window owner, List<ConnectionProfile> profiles, ConnectionProfile select) {
        super(owner, "Verbindungsprofile");
        setLogo(FGlyph.DATABASE);
        for (ConnectionProfile p : profiles) listModel.addElement(p.copy());
        if (listModel.isEmpty()) listModel.addElement(new ConnectionProfile());

        list.setBackground(FTheme.PANEL);
        list.setForeground(FTheme.TEXT);
        list.setFont(FTheme.FONT);
        list.setSelectionBackground(FTheme.alpha(FTheme.TEAL, 120));
        list.setSelectionForeground(Color.WHITE);
        list.setFixedCellHeight(30);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) load(list.getSelectedValue()); });

        JPanel left = new JPanel(new BorderLayout(0, 8));
        left.setOpaque(false);
        FScrollPane lsp = new FScrollPane(list);
        lsp.setPreferredSize(new Dimension(200, 360));
        left.add(lsp, BorderLayout.CENTER);
        JPanel lb = new JPanel(new GridLayout(1, 2, 6, 0));
        lb.setOpaque(false);
        FButton add = new FButton("Neu", FGlyph.PLUS, FButtonVariant.GHOST);
        add.addActionListener(e -> { store(); ConnectionProfile p = new ConnectionProfile(); p.setName("Profil " + (listModel.size() + 1)); listModel.addElement(p); list.setSelectedValue(p, true); });
        FButton del = new FButton("Löschen", FGlyph.TRASH, FButtonVariant.GHOST);
        del.addActionListener(e -> { int i = list.getSelectedIndex(); if (i >= 0 && listModel.size() > 1) { current = null; listModel.remove(i); list.setSelectedIndex(Math.max(0, i - 1)); } });
        lb.add(add);
        lb.add(del);
        left.add(lb, BorderLayout.SOUTH);

        FButton browse = new FButton("…");
        browse.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("JDBC-Treiber (*.jar)", "jar"));
            if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) driverJar.setText(fc.getSelectedFile().getAbsolutePath());
        });
        JPanel jarRow = new JPanel(new BorderLayout(6, 0));
        jarRow.setOpaque(false);
        jarRow.add(driverJar, BorderLayout.CENTER);
        jarRow.add(browse, BorderLayout.EAST);
        driverJar.setPlaceholder("leer = Classpath bzw. ./lib/ojdbc*.jar");
        url.setPlaceholder("jdbc:oracle:thin:@…");
        service.setPlaceholder("Service-Name bzw. SID");

        FButton test = new FButton("Verbindung testen", FGlyph.PLUG, FButtonVariant.GHOST);
        test.addActionListener(e -> testConnection());
        JPanel testRow = new JPanel(new BorderLayout(10, 0));
        testRow.setOpaque(false);
        testRow.add(test, BorderLayout.WEST);
        testRow.add(testResult, BorderLayout.CENTER);

        Forms f = new Forms()
                .caption("Profil")
                .add("Name", name)
                .caption("Datenbank")
                .add("Modus", mode)
                .add("Host", host)
                .add("Port", port)
                .add("Service / SID", service)
                .add("JDBC-URL", url)
                .caption("Anmeldung")
                .add("Benutzer", user)
                .add("Passwort", password)
                .full(savePw)
                .caption("Treiber")
                .add("ojdbc-JAR", jarRow)
                .full(testRow);
        mode.addActionListener(e -> updateModeFields());

        JPanel body = new JPanel(new BorderLayout(16, 0));
        body.setOpaque(false);
        body.add(left, BorderLayout.WEST);
        JPanel right = f.panel();
        right.setPreferredSize(new Dimension(460, 460));
        body.add(right, BorderLayout.CENTER);
        getBody().add(body);

        addOkCancel("Speichern & übernehmen");
        int idx = 0;
        if (select != null) {
            for (int i = 0; i < listModel.size(); i++) if (listModel.get(i).getName().equals(select.getName())) idx = i;
        }
        list.setSelectedIndex(idx);
    }

    private void updateModeFields() {
        boolean u = mode.getSelectedItem() == ConnectionProfile.Mode.URL;
        host.setEnabled(!u);
        port.setEnabled(!u);
        service.setEnabled(!u);
        url.setEnabled(u);
    }

    private void load(ConnectionProfile p) {
        if (loading) return;
        store();
        current = p;
        if (p == null) return;
        loading = true;
        name.setText(p.getName());
        mode.setSelectedItem(p.getMode());
        host.setText(p.getHost());
        port.setText(String.valueOf(p.getPort()));
        service.setText(p.getService());
        url.setText(p.getCustomUrl());
        user.setText(p.getUser());
        password.setText(p.getPassword());
        savePw.setSelected(p.isSavePassword());
        driverJar.setText(p.getDriverJar());
        testResult.setText(" ");
        updateModeFields();
        loading = false;
    }

    private void store() {
        if (current == null) return;
        current.setName(name.getText().trim().isEmpty() ? "Ohne Namen" : name.getText().trim());
        current.setMode((ConnectionProfile.Mode) mode.getSelectedItem());
        current.setHost(host.getText().trim());
        try {
            current.setPort(Integer.parseInt(port.getText().trim()));
        } catch (NumberFormatException ex) {
            current.setPort(1521);
        }
        current.setService(service.getText().trim());
        current.setCustomUrl(url.getText().trim());
        current.setUser(user.getText().trim());
        current.setPassword(new String(password.getPassword()));
        current.setSavePassword(savePw.isSelected());
        current.setDriverJar(driverJar.getText().trim());
        list.repaint();
    }

    private void testConnection() {
        store();
        final ConnectionProfile p = current.copy();
        testResult.setForeground(FTheme.TEXT_DIM);
        testResult.setText("Teste …");
        new SwingWorker<String, Void>() {
            @Override protected String doInBackground() throws Exception {
                try (CtxSession s = CtxSession.open(p, p.getPassword())) {
                    return "OK · " + s.getUser() + " · Oracle Text " + s.getCtxVersion();
                }
            }
            @Override protected void done() {
                try {
                    testResult.setForeground(FTheme.OK);
                    testResult.setText(get());
                } catch (Exception ex) {
                    testResult.setForeground(FTheme.ERROR);
                    Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                    testResult.setText("<html>" + c.getMessage() + "</html>");
                }
            }
        }.execute();
    }

    public List<ConnectionProfile> getProfiles() {
        store();
        List<ConnectionProfile> l = new ArrayList<>();
        for (int i = 0; i < listModel.size(); i++) l.add(listModel.get(i));
        return l;
    }

    public ConnectionProfile getSelectedProfile() {
        store();
        return list.getSelectedValue();
    }
}
