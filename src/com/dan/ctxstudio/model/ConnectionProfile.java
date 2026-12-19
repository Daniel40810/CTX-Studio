package com.dan.ctxstudio.model;

/** Verbindungsprofil für eine Oracle-Datenbank mit Oracle Text. */
public class ConnectionProfile {

    public enum Mode { SERVICE, SID, URL }

    private String name = "Neu";
    private String host = "localhost";
    private int port = 1521;
    private String service = "FREEPDB1";
    private Mode mode = Mode.SERVICE;
    private String customUrl = "";
    private String user = "";
    private String password = "";
    private boolean savePassword;
    private String driverJar = "";
    private String colorTag = "TEAL";

    public ConnectionProfile() { }

    public String toJdbcUrl() {
        switch (mode) {
            case SID: return "jdbc:oracle:thin:@" + host + ":" + port + ":" + service;
            case URL: return customUrl;
            default: return "jdbc:oracle:thin:@//" + host + ":" + port + "/" + service;
        }
    }

    public ConnectionProfile copy() {
        ConnectionProfile p = new ConnectionProfile();
        p.name = name; p.host = host; p.port = port; p.service = service; p.mode = mode;
        p.customUrl = customUrl; p.user = user; p.password = password; p.savePassword = savePassword;
        p.driverJar = driverJar; p.colorTag = colorTag;
        return p;
    }

    @Override
    public String toString() { return name; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getHost() { return host; }
    public void setHost(String host) { this.host = host; }
    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }
    public String getService() { return service; }
    public void setService(String service) { this.service = service; }
    public Mode getMode() { return mode; }
    public void setMode(Mode mode) { this.mode = mode; }
    public String getCustomUrl() { return customUrl; }
    public void setCustomUrl(String customUrl) { this.customUrl = customUrl; }
    public String getUser() { return user; }
    public void setUser(String user) { this.user = user; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public boolean isSavePassword() { return savePassword; }
    public void setSavePassword(boolean savePassword) { this.savePassword = savePassword; }
    public String getDriverJar() { return driverJar; }
    public void setDriverJar(String driverJar) { this.driverJar = driverJar; }
    public String getColorTag() { return colorTag; }
    public void setColorTag(String colorTag) { this.colorTag = colorTag; }
}
