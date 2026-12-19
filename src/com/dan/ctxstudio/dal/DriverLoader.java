package com.dan.ctxstudio.dal;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.sql.Driver;
import java.util.HashMap;
import java.util.Map;

/**
 * Lädt den Oracle-JDBC-Treiber: aus dem Classpath, aus einer im Profil angegebenen JAR
 * oder automatisch aus ./lib/ojdbc*.jar neben dem Programm.
 */
public final class DriverLoader {

    private static final String DRIVER_CLASS = "oracle.jdbc.OracleDriver";
    private static final Map<String, Driver> CACHE = new HashMap<>();

    private DriverLoader() { }

    public static synchronized Driver load(String jarPath) throws Exception {
        String key = jarPath == null ? "" : jarPath.trim();
        Driver d = CACHE.get(key);
        if (d != null) return d;
        if (!key.isEmpty()) {
            d = fromJar(new File(key));
        } else {
            try {
                d = (Driver) Class.forName(DRIVER_CLASS).getDeclaredConstructor().newInstance();
            } catch (ClassNotFoundException e) {
                File jar = findLocalJar();
                if (jar == null) {
                    throw new IllegalStateException("Oracle-JDBC-Treiber nicht gefunden. Bitte ojdbc8/ojdbc11.jar im Profil "
                            + "angeben, in den Ordner ./lib legen oder in NetBeans zu den Libraries hinzufügen.");
                }
                d = fromJar(jar);
            }
        }
        CACHE.put(key, d);
        return d;
    }

    private static Driver fromJar(File jar) throws Exception {
        if (!jar.isFile()) throw new IllegalStateException("Treiber-JAR nicht gefunden: " + jar.getAbsolutePath());
        URLClassLoader cl = new URLClassLoader(new URL[]{jar.toURI().toURL()}, DriverLoader.class.getClassLoader());
        SqlLog.info("JDBC-Treiber geladen aus " + jar.getAbsolutePath());
        return (Driver) Class.forName(DRIVER_CLASS, true, cl).getDeclaredConstructor().newInstance();
    }

    private static File findLocalJar() {
        for (String dir : new String[]{"lib", "dist/lib", System.getProperty("user.home") + "/.ctxstudio/lib"}) {
            File f = new File(dir);
            File[] jars = f.listFiles((p, n) -> n.toLowerCase().startsWith("ojdbc") && n.toLowerCase().endsWith(".jar"));
            if (jars != null && jars.length > 0) return jars[0];
        }
        return null;
    }
}
