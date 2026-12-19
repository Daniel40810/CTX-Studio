package com.dan.ctxstudio.dal;

import com.dan.ctxstudio.model.ConnectionProfile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Speichert Verbindungsprofile in ~/.ctxstudio/profiles.properties.
 * Passwörter nur, wenn im Profil gewünscht — Base64, also NICHT verschlüsselt.
 */
public final class ProfileStore {

    private final File file;

    public ProfileStore() {
        this(new File(System.getProperty("user.home"), ".ctxstudio/profiles.properties"));
    }

    public ProfileStore(File file) {
        this.file = file;
    }

    public List<ConnectionProfile> load() {
        List<ConnectionProfile> list = new ArrayList<>();
        if (!file.isFile()) return list;
        Properties p = new Properties();
        try (Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException e) {
            SqlLog.warn("Profile konnten nicht gelesen werden: " + e.getMessage());
            return list;
        }
        int n = Integer.parseInt(p.getProperty("count", "0"));
        for (int i = 0; i < n; i++) {
            String k = "profile." + i + ".";
            ConnectionProfile c = new ConnectionProfile();
            c.setName(p.getProperty(k + "name", "Profil " + (i + 1)));
            c.setHost(p.getProperty(k + "host", "localhost"));
            c.setPort(Integer.parseInt(p.getProperty(k + "port", "1521")));
            c.setService(p.getProperty(k + "service", ""));
            c.setMode(ConnectionProfile.Mode.valueOf(p.getProperty(k + "mode", "SERVICE")));
            c.setCustomUrl(p.getProperty(k + "url", ""));
            c.setUser(p.getProperty(k + "user", ""));
            c.setSavePassword(Boolean.parseBoolean(p.getProperty(k + "savePassword", "false")));
            String pw = p.getProperty(k + "password", "");
            if (!pw.isEmpty()) c.setPassword(new String(Base64.getDecoder().decode(pw), StandardCharsets.UTF_8));
            c.setDriverJar(p.getProperty(k + "driverJar", ""));
            c.setColorTag(p.getProperty(k + "color", "TEAL"));
            list.add(c);
        }
        return list;
    }

    public void save(List<ConnectionProfile> profiles) throws IOException {
        Properties p = new Properties();
        p.setProperty("count", String.valueOf(profiles.size()));
        for (int i = 0; i < profiles.size(); i++) {
            ConnectionProfile c = profiles.get(i);
            String k = "profile." + i + ".";
            p.setProperty(k + "name", c.getName());
            p.setProperty(k + "host", c.getHost());
            p.setProperty(k + "port", String.valueOf(c.getPort()));
            p.setProperty(k + "service", c.getService());
            p.setProperty(k + "mode", c.getMode().name());
            p.setProperty(k + "url", c.getCustomUrl());
            p.setProperty(k + "user", c.getUser());
            p.setProperty(k + "savePassword", String.valueOf(c.isSavePassword()));
            if (c.isSavePassword() && c.getPassword() != null) {
                p.setProperty(k + "password", Base64.getEncoder().encodeToString(c.getPassword().getBytes(StandardCharsets.UTF_8)));
            }
            p.setProperty(k + "driverJar", c.getDriverJar());
            p.setProperty(k + "color", c.getColorTag());
        }
        file.getParentFile().mkdirs();
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            p.store(w, "CTX Studio Deluxe – Verbindungsprofile");
        }
    }
}
