package com.dan.ctxstudio.dal;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Zentrales Protokoll aller ausgeführten Statements und Meldungen; dient auch als Script-Recorder.
 * Zusätzlich wird alles in ./logs/ctxstudio-JJJJ-MM-TT.log geschrieben (Fallback: ~/.ctxstudio/logs),
 * Fehler mit Stacktrace.
 */
public final class SqlLog {

    public enum Level { INFO, SQL, OK, WARN, ERROR }

    public interface Listener {
        void logged(Level level, String text);
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static final StringBuffer SCRIPT = new StringBuffer();
    private static final Object FILE_LOCK = new Object();
    private static File logFile;
    private static boolean fileDisabled;

    private SqlLog() { }

    public static void addListener(Listener l) { LISTENERS.add(l); }

    public static void removeListener(Listener l) { LISTENERS.remove(l); }

    public static void log(Level level, String text) {
        for (Listener l : LISTENERS) l.logged(level, text);
        toFile(level, text, null);
    }

    public static void info(String t) { log(Level.INFO, t); }
    public static void ok(String t) { log(Level.OK, t); }
    public static void warn(String t) { log(Level.WARN, t); }
    public static void error(String t) { log(Level.ERROR, t); }

    /** Fehler ins Panel (nur Meldung) und in die Logdatei (mit Stacktrace). */
    public static void error(String t, Throwable cause) {
        for (Listener l : LISTENERS) l.logged(Level.ERROR, t);
        toFile(Level.ERROR, t, cause);
    }

    /** Protokolliert einen lesenden Aufruf (z. B. CTX_DOC/CTX_REPORT) ohne ihn ins Session-Script aufzunehmen. */
    public static void query(String text) {
        log(Level.SQL, text.trim().replaceAll("\\s+", " "));
    }

    /** Protokolliert SQL und nimmt verändernde Statements ins Session-Script auf. */
    public static void sql(String sql) {
        String s = sql.trim();
        log(Level.SQL, s.replaceAll("\\s+", " "));
        String u = s.toUpperCase();
        if (!(u.startsWith("SELECT") || u.startsWith("WITH"))) {
            SCRIPT.append(s);
            if (u.startsWith("BEGIN") || u.startsWith("DECLARE")) SCRIPT.append("\n/\n\n");
            else SCRIPT.append(";\n\n");
        }
    }

    /** Alle verändernden Statements dieser Sitzung als ausführbares Script. */
    public static String script() {
        return "-- CTX Studio Deluxe – Session-Script\n-- erzeugt " + new java.util.Date() + "\n\n" + SCRIPT;
    }

    public static void clearScript() { SCRIPT.setLength(0); }

    /** Pfad der Logdatei oder null, falls keine geschrieben werden kann. */
    public static File getLogFile() {
        synchronized (FILE_LOCK) {
            return resolveFile();
        }
    }

    private static void toFile(Level level, String text, Throwable cause) {
        synchronized (FILE_LOCK) {
            File f = resolveFile();
            if (f == null) return;
            StringBuilder b = new StringBuilder();
            b.append(new SimpleDateFormat("HH:mm:ss.SSS").format(new Date())).append(' ')
                    .append(String.format("%-5s", level.name())).append(' ')
                    .append(text == null ? "" : text).append(System.lineSeparator());
            if (cause != null) {
                StringWriter sw = new StringWriter();
                cause.printStackTrace(new PrintWriter(sw));
                b.append(sw);
            }
            if (!append(f, b.toString())) fileDisabled = true; // Panel-Protokoll läuft weiter
        }
    }

    private static File resolveFile() {
        if (logFile != null || fileDisabled) return logFile;
        String name = "ctxstudio-" + new SimpleDateFormat("yyyy-MM-dd").format(new Date()) + ".log";
        String head = System.lineSeparator() + "===== CTX Studio Deluxe – Start "
                + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date())
                + " – Java " + System.getProperty("java.version") + " – " + System.getProperty("user.dir")
                + " =====" + System.lineSeparator();
        File[] dirs = {new File("logs"), new File(System.getProperty("user.home"), ".ctxstudio/logs")};
        for (File dir : dirs) {
            if (!dir.isDirectory() && !dir.mkdirs()) continue;
            File f = new File(dir, name);
            if (append(f, head)) {
                logFile = f.getAbsoluteFile();
                return logFile;
            }
        }
        fileDisabled = true;
        return null;
    }

    private static boolean append(File f, String s) {
        try (Writer w = new OutputStreamWriter(new FileOutputStream(f, true), StandardCharsets.UTF_8)) {
            w.write(s);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
