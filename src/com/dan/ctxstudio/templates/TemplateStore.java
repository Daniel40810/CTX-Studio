package com.dan.ctxstudio.templates;

import com.dan.ctxstudio.dal.SqlLog;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;

/**
 * Vorlagen unter ~/.ctxstudio/templates/ – eine JSON-Datei je Vorlage. Die Werksvorlagen liegen als Ressourcen
 * im JAR (com/dan/ctxstudio/templates/builtin/) und werden beim ersten Start in den Ordner kopiert;
 * danach sind sie ganz normale, änderbare Dateien.
 */
public final class TemplateStore {

    private static final String BUILTIN_DIR = "/com/dan/ctxstudio/templates/builtin/";
    private static final String MARKER = ".werksvorlagen";

    private final File dir;

    public TemplateStore() {
        this(new File(new File(System.getProperty("user.home"), ".ctxstudio"), "templates"));
    }

    public TemplateStore(File dir) {
        this.dir = dir;
    }

    public File dir() { return dir; }

    /** Ergebnis von {@link #list()}: gelesene Vorlagen und Dateien, die sich nicht lesen ließen. */
    public static final class Listing {
        public final List<Template> templates = new ArrayList<>();
        public final List<String> problems = new ArrayList<>();
    }

    /** Legt den Ordner an und installiert beim ersten Mal die Werksvorlagen. */
    public void ensure() throws IOException {
        Files.createDirectories(dir.toPath());
        if (!new File(dir, MARKER).exists()) {
            int n = restoreBuiltins();
            SqlLog.info(n + " Werksvorlagen nach " + dir + " installiert.");
        }
    }

    public Listing list() throws IOException {
        ensure();
        Listing l = new Listing();
        File[] files = dir.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".json"));
        if (files == null) return l;
        Arrays.sort(files, Comparator.comparing(File::getName));
        for (File f : files) {
            try {
                Template t = Template.fromJson(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
                t.file = f;
                l.templates.add(t);
            } catch (Exception e) {
                l.problems.add(f.getName() + ": " + e.getMessage());
            }
        }
        l.templates.sort(Comparator.comparing((Template t) -> t.builtin ? 1 : 0).thenComparing(t -> t.name.toLowerCase(Locale.ROOT)));
        return l;
    }

    /** Speichert eine Vorlage; neue bekommen einen Dateinamen aus ihrem Namen. Liefert die Datei. */
    public File save(Template t) throws IOException {
        ensure();
        if (t.file == null) t.file = freeFile(slug(t.name));
        Files.write(t.file.toPath(), Json.write(t.toJson()).getBytes(StandardCharsets.UTF_8));
        return t.file;
    }

    /** Neuer Name: Inhalt und Dateiname ändern sich. */
    public void rename(Template t, String newName) throws IOException {
        File old = t.file;
        t.name = newName;
        t.file = freeFile(slug(newName));
        save(t);
        if (old != null && !old.equals(t.file)) Files.deleteIfExists(old.toPath());
    }

    public void delete(Template t) throws IOException {
        if (t.file != null) Files.deleteIfExists(t.file.toPath());
    }

    /** Schreibt alle Werksvorlagen (vorhandene Dateien gleichen Namens werden überschrieben). */
    public int restoreBuiltins() throws IOException {
        Files.createDirectories(dir.toPath());
        int n = 0;
        for (String f : builtinFiles()) {
            try (InputStream in = TemplateStore.class.getResourceAsStream(BUILTIN_DIR + f)) {
                if (in == null) continue;
                Files.copy(in, new File(dir, f).toPath(), StandardCopyOption.REPLACE_EXISTING);
                n++;
            }
        }
        Files.write(new File(dir, MARKER).toPath(), ("Werksvorlagen installiert – Datei löschen, um sie beim nächsten Start neu "
                + "anzulegen.\n").getBytes(StandardCharsets.UTF_8));
        return n;
    }

    /** Dateinamen der Werksvorlagen laut index.txt im JAR. */
    static List<String> builtinFiles() throws IOException {
        List<String> l = new ArrayList<>();
        try (InputStream in = TemplateStore.class.getResourceAsStream(BUILTIN_DIR + "index.txt")) {
            if (in == null) return l;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) l.add(line);
            }
        }
        return l;
    }

    private File freeFile(String base) {
        File f = new File(dir, base + ".json");
        for (int i = 2; f.exists(); i++) f = new File(dir, base + "-" + i + ".json");
        return f;
    }

    /** Dateiname aus dem Vorlagennamen: Kleinbuchstaben, Umlaute umschrieben, sonst nur a–z, 0–9 und -. */
    static String slug(String name) {
        String s = name.toLowerCase(Locale.ROOT).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss");
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        s = s.replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return s.isEmpty() ? "vorlage" : s.length() > 60 ? s.substring(0, 60) : s;
    }
}
