package com.dan.ctxstudio.app;

import com.dan.ctxstudio.dal.SqlLog;
import com.dan.ctxstudio.ui.FTheme;
import com.dan.ffilechooser.FFileChooser;
import com.dan.ffilechooser.FFileChooserBuilder;
import com.dan.ffilechooser.FFileChooserMemory;
import com.dan.ffilechooser.FFileChooserStyler;
import com.dan.ffilechooser.FFileFilter;
import java.awt.Component;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Properties;

/**
 * Die Dateiauswahl des Studios: ein Weg für alle Stellen, die nach einer Datei fragen. Dahinter steht
 * {@code FFileChooser} aus FStyle statt des hellen {@code JFileChooser} – mit Orten, Pfadleiste, Vorschau und
 * Rückfrage vor dem Überschreiben.
 *
 * <p>Jede Stelle nennt ihren Zweck ({@code thesaurus}, {@code woerterbuch} …); unter ihm merkt sich der Dialog den
 * Ordner. Ordner, Fenstergröße und Schalter stehen in {@code ~/.ctxstudio/dateiwahl.properties}.</p>
 */
public final class FileChoice {

    public static final FFileFilter SQL = FFileFilter.of("SQL-Skript", "sql");
    public static final FFileFilter CSV = FFileFilter.of("CSV-Datei", "csv");
    public static final FFileFilter JAR = FFileFilter.of("JDBC-Treiber", "jar");
    public static final FFileFilter XML = FFileFilter.of("Wörterbuch", "xml");
    /** Eingabedatei von ctxload. */
    public static final FFileFilter THESAURUS = FFileFilter.of("Thesaurus", "txt", "ths", "dat");

    private static Memory memory;

    private FileChoice() { }

    /** Fragt nach einer Datei zum Öffnen; {@code null}, wenn abgebrochen wurde. */
    public static File open(Component owner, String purpose, String title, FFileFilter... filters) {
        return dialog(owner, false, purpose, title, null, filters).showDialog();
    }

    /**
     * Fragt nach dem Ziel zum Speichern; {@code null}, wenn abgebrochen wurde. Fehlt dem Namen die Endung, hängt der
     * Dialog die des gewählten Filters an; gibt es die Datei schon, fragt er, bevor er sie hergibt.
     */
    public static File save(Component owner, String purpose, String title, String fileName, FFileFilter... filters) {
        return dialog(owner, true, purpose, title, fileName, filters).showDialog();
    }

    /** Der fertige, noch nicht gezeigte Dialog. */
    public static FFileChooser dialog(Component owner, boolean save, String purpose, String title, String fileName, FFileFilter... filters) {
        prepare();
        FFileChooserBuilder b = save ? FFileChooser.save(owner) : FFileChooser.open(owner);
        b.title(title).remember(purpose);
        if (fileName != null) b.fileName(fileName);
        for (FFileFilter f : filters) b.filter(f);
        return b.build();
    }

    /** Aussehen und Speicher, einmal vor dem ersten Dialog. */
    private static synchronized void prepare() {
        if (memory != null) return;
        memory = new Memory(new File(System.getProperty("user.home"), ".ctxstudio/dateiwahl.properties"));
        FFileChooser.setMemory(memory);
        FFileChooserStyler look = FFileChooserStyler.fromTheme();
        look.paneColor = FTheme.BG;
        FFileChooser.setDefaultStyler(look);
    }

    /** Was sich der Dialog merkt; geschrieben wird gleich, aber nur, wenn sich etwas geändert hat. */
    private static final class Memory implements FFileChooserMemory {

        private final File file;
        private final Properties p = new Properties();
        private boolean reported;

        Memory(File file) {
            this.file = file;
            if (!file.isFile()) return;
            try (Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException | IllegalArgumentException e) {
                SqlLog.warn("Dateiauswahl: " + file.getName() + " nicht lesbar: " + e.getMessage());
            }
        }

        @Override public String get(String key) { return p.getProperty(key); }

        @Override
        public void put(String key, String value) {
            if (Objects.equals(p.getProperty(key), value)) return;
            if (value == null) p.remove(key); else p.setProperty(key, value);
            try {
                File dir = file.getParentFile();
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Ordner " + dir + " fehlt");
                try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
                    p.store(w, "CTX Studio – Dateiauswahl");
                }
            } catch (IOException e) {
                // der Dialog arbeitet weiter, er merkt sich nur nichts über das Ende des Programms hinaus
                if (!reported) SqlLog.warn("Dateiauswahl: " + file.getName() + " nicht speicherbar: " + e.getMessage());
                reported = true;
            }
        }
    }
}
