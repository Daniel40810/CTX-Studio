package com.dan.ctxstudio.film;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JRootPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.plaf.basic.ComboPopup;
import javax.swing.text.JTextComponent;
import javax.swing.tree.DefaultMutableTreeNode;

import com.dan.ctxstudio.app.CtxStudio;
import com.dan.ctxstudio.app.MainFrame;
import com.dan.ctxstudio.app.StudioContext;
import com.dan.ctxstudio.app.StudioModule;
import com.dan.ctxstudio.ui.FNavItem;

/**
 * Regie der Erklärvideos: startet das Programm, bedient es mit Maus und Tastatur und nimmt nach jedem Schritt ein Bild
 * des Fensters auf. Die Antworten der Datenbank kommen aus dem {@link Mitschnitt}, siehe {@link Abspieler}.
 *
 * <p>Aufgenommen wird nicht der Bildschirm, sondern das Fenster malt sich {@link #MASS}-fach vergrößert in ein Bild
 * (3072 × 1728 bei 1536 × 864). Mauszeiger, Zoom, Untertitel und Ton setzt danach der Schnitt
 * ({@code tools/erklaervideos/schnitt.py}).</p>
 *
 * <p>Eine Folge ist eine Unterklasse mit {@link #drehen()}. Ausgabe: {@code platten/*.jpg} und {@code aufnahme.json} im
 * Ordner aus {@code -Dfilm.ziel}.</p>
 */
abstract class Regie {

    /** Vergrößerung der Aufnahme gegenüber der Oberfläche. */
    static final int MASS = 2;
    static final int BREITE = 1536;
    static final int HOEHE = 864;

    private final File ziel;
    /** Der Heimordner für diese Aufnahme. */
    protected final File heim;
    private final ExecutorService schreiber = Executors.newFixedThreadPool(2);
    private final Map<String, Rectangle> orte = new LinkedHashMap<>();
    private final Map<String, Integer> reihen = new LinkedHashMap<>();
    private Robot robot;
    protected Abspieler datenbank;
    protected MainFrame fenster;

    Regie(File ziel, File heim) {
        this.ziel = ziel;
        this.heim = heim;
    }

    /** Die Schritte und Bilder dieser Folge. */
    abstract void drehen() throws Exception;

    static void start(Callable<Regie> r) throws Exception {
        int ende = 1;
        try {
            Regie x = r.call();
            x.aufbauen();
            x.drehen();
            x.abschliessen();
            ende = 0;
        } catch (Throwable t) {
            t.printStackTrace();
        }
        System.exit(ende);
    }

    static File ordner(String property) {
        String p = System.getProperty(property);
        if (p == null || p.isBlank()) {
            throw new IllegalArgumentException("-D" + property + " fehlt");
        }
        File f = new File(p);
        f.mkdirs();
        return f;
    }

    private void aufbauen() throws Exception {
        new File(ziel, "platten").mkdirs();
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        Locale.setDefault(Locale.GERMANY);
        ToolTipManager.sharedInstance().setEnabled(false);
        robot = new Robot();
        robot.setAutoDelay(4);
        robot.mouseMove(BREITE / 2, HOEHE - 2);
        File daten = new File(System.getProperty("film.werkzeug", "tools/erklaervideos"), "daten");
        datenbank = new Abspieler(mitschnitte().stream().map(n -> new File(daten, n)).toArray(File[]::new));
        datenbank.einhaengen();
        profil();
        edt(() -> {
            CtxStudio.installDefaults();
            fenster = new MainFrame();
            CtxStudio.registerModules(fenster);
            fenster.show("home");
            fenster.setBounds(0, 0, BREITE, HOEHE);
            fenster.setShape(null);
            fenster.setVisible(true);
        });
        ruhe(1500);
        edt(() -> alle((Container) fenster.getRootPane(), AbstractButton.class).stream()
                .filter(b -> "Protokoll".equals(b.getText())).findFirst().orElseThrow().doClick());
        ruhe(300);
    }

    /** Die Dateien, aus denen die Datenbank dieser Folge antwortet. */
    protected List<String> mitschnitte() {
        return List.of("mitschnitt.jsonl");
    }

    /** Ob das Profil sein Passwort schon kennt; sonst fragt das Programm beim Verbinden danach. */
    protected boolean passwortBekannt() {
        return true;
    }

    /** Das Verbindungsprofil, das im Film oben steht. Ein echtes Passwort braucht es nicht: Es antwortet der Mitschnitt. */
    private void profil() throws IOException {
        File f = new File(heim, ".ctxstudio/profiles.properties");
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), String.join("\n", "count=1", "profile.0.name=CTX_DEMO", "profile.0.host=localhost", "profile.0.port=1521", "profile.0.service=PDBORCL",
                "profile.0.mode=SERVICE", "profile.0.user=CTX_DEMO", "profile.0.savePassword=" + passwortBekannt(), passwortBekannt() ? "profile.0.password=ZmlsbQ==" : "#",
                "profile.0.color=TEAL", "")
                .getBytes(StandardCharsets.UTF_8));
    }

    private void abschliessen() throws Exception {
        schreiber.shutdown();
        schreiber.awaitTermination(5, TimeUnit.MINUTES);
        StringBuilder s = new StringBuilder("{\n  \"mass\": ").append(MASS).append(",\n  \"breite\": ").append(BREITE).append(",\n  \"hoehe\": ")
                .append(HOEHE).append(",\n  \"reihen\": {");
        String trenn = "\n";
        for (Map.Entry<String, Integer> e : reihen.entrySet()) {
            s.append(trenn).append("    \"").append(e.getKey()).append("\": ").append(e.getValue());
            trenn = ",\n";
        }
        s.append("\n  },\n  \"orte\": {");
        trenn = "\n";
        for (Map.Entry<String, Rectangle> e : orte.entrySet()) {
            Rectangle r = e.getValue();
            s.append(trenn).append(String.format(Locale.ROOT, "    \"%s\": [%d, %d, %d, %d]", e.getKey(), r.x, r.y, r.width, r.height));
            trenn = ",\n";
        }
        s.append("\n  }\n}\n");
        Files.write(new File(ziel, "aufnahme.json").toPath(), s.toString().getBytes(StandardCharsets.UTF_8));
        System.out.println(reihen.values().stream().mapToInt(Integer::intValue).sum() + " Bilder, " + orte.size() + " Orte");
        datenbank.fehlt().forEach(x -> System.out.println("NICHT IM MITSCHNITT: " + x));
    }

    // ------------------------------------------------------------------ Programm

    /** Verbindet wie der Knopf oben und wartet, bis alle Module geladen haben. */
    protected void verbinden() throws Exception {
        Component b = holen(() -> alle((Container) fenster.getRootPane(), AbstractButton.class).stream()
                .filter(x -> "Verbinden".equals(x.getText())).findFirst().orElseThrow());
        edt(((AbstractButton) b)::doClick);
        bis(() -> StudioContext.get().isConnected());
        ruhig();
    }

    protected void modul(String id) throws Exception {
        edt(() -> fenster.show(id));
        ruhig();
    }

    /** Die Fläche dieses Moduls in der Leiste links. */
    protected Rectangle navi(String id) throws Exception {
        Component leiste = teil(fenster, "nav");
        List<FNavItem> eintraege = teil(leiste, "items");
        return holen(() -> {
            int y = 14;
            for (FNavItem e : eintraege) {
                int h = e.isSection() ? 30 : 40;
                if (id.equals(e.getId())) {
                    return flaeche(leiste, new Rectangle(10, y + 3, leiste.getWidth() - 22, h - 6));
                }
                y += h;
            }
            throw new IllegalArgumentException(id);
        });
    }

    /** Das Modul selbst, für seine Bauteile. */
    @SuppressWarnings("unchecked")
    protected <T extends StudioModule> T module(String id) throws Exception {
        return (T) ((Map<String, StudioModule>) teil(fenster, "modules")).get(id);
    }

    /** Wartet, bis der Datenbank-Thread nichts mehr zu tun hat und alles angezeigt ist. */
    protected void ruhig() throws Exception {
        for (int i = 0; i < 6; i++) {
            if (StudioContext.get().isConnected()) {
                StudioContext.get().getSession().submit(() -> null).get();
            }
            ruhe(40);
        }
        ruhe(250);
    }

    // ------------------------------------------------------------------ Aufnehmen

    /** Ein Bild des ruhenden Fensters unter diesem Namen. */
    protected void bild(String name) throws Exception {
        reihen.put(name, 0);
        aufnehmen(name);
        System.out.println("Bild " + name);
    }

    private void aufnehmen(String name) throws Exception {
        BufferedImage b = foto();
        int nr = reihen.merge(name, 1, Integer::sum);
        File f = new File(new File(ziel, "platten"), String.format("%s_%03d.jpg", name, nr));
        schreiber.submit(() -> {
            ImageWriter w = ImageIO.getImageWritersByFormatName("jpeg").next();
            try (OutputStream o = Files.newOutputStream(f.toPath()); ImageOutputStream io = ImageIO.createImageOutputStream(o)) {
                ImageWriteParam p = w.getDefaultWriteParam();
                p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                p.setCompressionQuality(0.95f);
                w.setOutput(io);
                w.write(null, new IIOImage(b, null, null), p);
            } catch (IOException x) {
                x.printStackTrace();
            } finally {
                w.dispose();
            }
        });
    }

    /** Hauptfenster und alles, was darüber offen ist, vergrößert gemalt. */
    private BufferedImage foto() throws Exception {
        BufferedImage b = new BufferedImage(BREITE * MASS, HOEHE * MASS, BufferedImage.TYPE_3BYTE_BGR);
        holen(() -> {
            Graphics2D g = b.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setColor(new Color(0x07101A));
            g.fillRect(0, 0, b.getWidth(), b.getHeight());
            g.scale(MASS, MASS);
            malen(g, fenster);
            // erst, was über dem Hauptfenster aufklappt, dann die Dialoge, darüber deren Auswahllisten
            for (int ebene = 0; ebene < 3; ebene++) {
                for (Window w : Window.getWindows()) {
                    int e = w instanceof Dialog ? 1 : w.getOwner() instanceof Dialog ? 2 : 0;
                    if (w.isShowing() && w != fenster && e == ebene) {
                        malen(g, w);
                    }
                }
            }
            g.dispose();
            return null;
        });
        return b;
    }

    private static void malen(Graphics2D g, Window w) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.translate(w.getX(), w.getY());
        if (w instanceof RootPaneContainer c) {
            JRootPane r = c.getRootPane();
            g2.translate(r.getX(), r.getY());
            r.paint(g2);
        } else {
            w.paint(g2);
        }
        g2.dispose();
    }

    // ------------------------------------------------------------------ Orte

    /** Merkt sich eine Fläche in Koordinaten des Fensters. */
    protected void ort(String name, Rectangle r) {
        orte.put(name, r);
    }

    protected Rectangle ort(String name, Component c) throws Exception {
        Rectangle r = flaeche(c, null);
        ort(name, r);
        return r;
    }

    /** Ein Punkt in einem Bauteil, als Fläche ohne Ausdehnung. */
    protected Rectangle punkt(String name, Component c, double x, double y) throws Exception {
        Rectangle r = flaeche(c, new Rectangle((int) Math.round(x), (int) Math.round(y), 0, 0));
        ort(name, r);
        return r;
    }

    /** Die Fläche eines Bauteils oder eines Teils davon auf dem Schirm (gleich Fenster: Es beginnt bei 0, 0). */
    protected static Rectangle flaeche(Component c, Rectangle teil) throws Exception {
        return holen(() -> {
            Rectangle r = teil == null ? new Rectangle(0, 0, c.getWidth(), c.getHeight()) : new Rectangle(teil);
            Point p = c.getLocationOnScreen();
            r.translate(p.x, p.y);
            return r;
        });
    }

    /** Alle Bauteile dieser Klasse unter {@code c}. */
    protected static <T extends Component> List<T> alle(Container c, Class<T> k) {
        List<T> l = new ArrayList<>();
        for (Component x : c.getComponents()) {
            if (k.isInstance(x)) {
                l.add(k.cast(x));
            }
            if (x instanceof Container y) {
                l.addAll(alle(y, k));
            }
        }
        return l;
    }

    // ------------------------------------------------------------------ Bedienen

    /** Wartet, bis ein anderes Fenster als dieses oben liegt. */
    protected Window naechstes(Window bisher) throws Exception {
        for (int i = 0; i < 200; i++) {
            Window w = holen(Regie::dialog);
            if (w != bisher) {
                ruhe(500);
                return w;
            }
            Thread.sleep(50);
        }
        throw new IllegalStateException("Es kommt kein anderes Fenster");
    }

    /** Wartet, bis eine Bedingung im Oberflächen-Thread gilt. */
    protected void bis(java.util.concurrent.Callable<Boolean> bedingung) throws Exception {
        for (int i = 0; i < 1200; i++) {
            if (holen(bedingung)) {
                ruhe(300);
                return;
            }
            Thread.sleep(50);
        }
        throw new IllegalStateException("Darauf wartet die Regie vergeblich");
    }

    /** Der sichtbare Knopf im obersten Fenster, sonst im Hauptfenster, dessen Aufschrift so beginnt. */
    protected Component knopf(String anfang) throws Exception {
        return holen(() -> alle(dialog() == null ? fenster.getRootPane() : (Container) dialog(), AbstractButton.class).stream()
                .filter(b -> b.isShowing() && b.getText() != null && b.getText().startsWith(anfang)).findFirst().orElseThrow());
    }

    /** Stellt den Mauszeiger an den unteren Rand, wo er nichts berührt. */
    protected void parken() throws Exception {
        robot.mouseMove(BREITE / 2, HOEHE - 2);
        ruhe(120);
        ruhig();
    }

    /** Klickt an der Stelle, an der der Mauszeiger steht. */
    protected void druecke() throws Exception {
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        ruhe(120);
        ruhig();
    }

    /** Zeigt auf ein Bauteil, nimmt das auf (vor_NAME), klickt und nimmt das Ergebnis auf (NAME); merkt sich die Stelle. */
    protected void anklicken(String name, Component c) throws Exception {
        anklicken(name, flaeche(c, null));
    }

    protected void anklicken(String name, Rectangle r) throws Exception {
        ort(name, r);
        robot.mouseMove(r.x + r.width / 2, r.y + r.height / 2);
        ruhe(450);
        bild("vor_" + name);
        druecke();
        ruhe(350);
        bild(name);
    }

    /** Schließt alle Fenster über dem Hauptfenster. */
    protected void schliessen() throws Exception {
        edt(() -> {
            for (Window w : Window.getWindows()) {
                if (w instanceof Dialog && w.isVisible()) {
                    w.dispose();
                }
            }
        });
        ruhe(150);
        ruhig();
    }

    /** Das oberste Fenster über dem Hauptfenster. */
    protected static Window dialog() {
        Window oben = null;
        for (Window w : Window.getWindows()) {
            if (w instanceof Dialog && w.isShowing()) {
                oben = w;
            }
        }
        return oben;
    }

    /** Tippt an der Schreibmarke in dieses Feld; nach jedem Zeichen ein Bild der Reihe NAME. */
    protected void tippe(String name, JTextComponent feld, String text) throws Exception {
        reihen.put(name, 0);
        edt(feld::requestFocusInWindow);
        ruhe(150);
        for (int i = 0; i < text.length(); i++) {
            String zeichen = text.substring(i, i + 1);
            edt(() -> feld.replaceSelection(zeichen));
            ruhe(60);
            aufnehmen(name);
        }
        System.out.println("Getippt " + name + ": " + text);
    }

    /** Wie {@link #tippe}, für lange Texte: mehrere Zeichen je Bild. */
    protected void schreibe(String name, JTextComponent feld, String text, int zeichen) throws Exception {
        reihen.put(name, 0);
        edt(() -> {
            feld.setText("");
            feld.requestFocusInWindow();
        });
        ruhe(150);
        for (int i = 0; i < text.length(); i += zeichen) {
            String stueck = text.substring(i, Math.min(text.length(), i + zeichen));
            edt(() -> feld.replaceSelection(stueck));
            ruhe(60);
            aufnehmen(name);
        }
        System.out.println("Geschrieben " + name + ": " + reihen.get(name) + " Bilder");
    }

    /** Drückt Strg und diese Taste in diesem Feld. */
    protected void strg(Component feld, int taste) throws Exception {
        edt(feld::requestFocusInWindow);
        ruhe(150);
        robot.keyPress(KeyEvent.VK_CONTROL);
        robot.keyPress(taste);
        robot.keyRelease(taste);
        robot.keyRelease(KeyEvent.VK_CONTROL);
        ruhe(150);
        ruhig();
    }

    /** Drückt die Eingabetaste in diesem Feld. */
    protected void robotEnter(Component feld) throws Exception {
        edt(feld::requestFocusInWindow);
        ruhe(150);
        robot.keyPress(KeyEvent.VK_ENTER);
        robot.keyRelease(KeyEvent.VK_ENTER);
        ruhe(150);
        ruhig();
    }

    /** Der Eintrag einer Auswahlliste, dessen Text so beginnt. */
    protected static Object eintrag(JComboBox<?> box, String anfang) throws Exception {
        return holen(() -> {
            for (int i = 0; i < box.getItemCount(); i++) {
                if (String.valueOf(box.getItemAt(i)).startsWith(anfang)) {
                    return box.getItemAt(i);
                }
            }
            throw new IllegalArgumentException(anfang + " steht nicht zur Wahl");
        });
    }

    /** Die Fläche eines Reiters. */
    protected static Rectangle reiter(JTabbedPane reiter, String titel) throws Exception {
        return holen(() -> flaeche(reiter, reiter.getBoundsAt(reiter.indexOfTab(titel))));
    }

    /** Die Zeile eines Baums, deren Eintrag das erfüllt, in Sicht gerollt. */
    protected static Rectangle zweig(JTree baum, Predicate<Object> eintrag) throws Exception {
        int nr = holen(() -> {
            for (int i = 0; i < baum.getRowCount(); i++) {
                if (eintrag.test(((DefaultMutableTreeNode) baum.getPathForRow(i).getLastPathComponent()).getUserObject())) {
                    return i;
                }
            }
            throw new IllegalArgumentException("Steht nicht im Baum");
        });
        edt(() -> baum.scrollRowToVisible(nr));
        ruhe(100);
        return holen(() -> flaeche(baum, baum.getRowBounds(nr).intersection(baum.getVisibleRect())));
    }

    /** Der Schalter mit dieser Aufschrift. */
    protected static <T extends AbstractButton> T schalter(Container in, String text, Class<T> art) throws Exception {
        return holen(() -> alle(in, art).stream().filter(b -> text.equals(b.getText())).findFirst().orElseThrow());
    }

    /** Die Fläche einer Zeile einer Tabelle, über alle Spalten. */
    protected static Rectangle tabellenzeile(JTable t, int zeile) throws Exception {
        return holen(() -> {
            Rectangle r = t.getCellRect(zeile, 0, true).union(t.getCellRect(zeile, t.getColumnCount() - 1, true));
            return flaeche(t, r.intersection(t.getVisibleRect()));
        });
    }

    /** Wählt in einer Auswahlliste: aufklappen (NAME_auf), auf den Eintrag zeigen (NAME_zeig), nehmen (NAME). */
    protected void waehle(String name, JComboBox<?> box, Object eintrag) throws Exception {
        anklicken(name + "_auf", box);
        JList<?> liste = holen(() -> ((ComboPopup) box.getUI().getAccessibleChild(box, 0)).getList());
        Rectangle r = holen(() -> {
            for (int i = 0; i < liste.getModel().getSize(); i++) {
                if (String.valueOf(liste.getModel().getElementAt(i)).equals(String.valueOf(eintrag))) {
                    liste.ensureIndexIsVisible(i);
                    return flaeche(liste, liste.getCellBounds(i, i));
                }
            }
            throw new IllegalArgumentException(eintrag + " steht nicht zur Wahl");
        });
        ort(name + "_eintrag", r);
        robot.mouseMove(r.x + r.width / 2, r.y + r.height / 2);
        ruhe(300);
        bild(name + "_zeig");
        druecke();
        parken(); // sonst leuchtet auf, was nach dem Zuklappen unter dem Zeiger liegt
        ruhe(300);
        bild(name);
    }

    /** Ein Bauteil, das das Programm für sich behält. */
    @SuppressWarnings("unchecked")
    protected static <T> T teil(Object von, String name) throws Exception {
        return (T) feld(von.getClass(), name).get(von);
    }

    private static Field feld(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException x) {
                // weiter oben suchen
            }
        }
        throw new NoSuchFieldException(name);
    }

    // ------------------------------------------------------------------ Warten

    protected static void ruhe(long ms) throws Exception {
        Thread.sleep(ms);
        edt(() -> { });
    }

    protected static void edt(Runnable r) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            r.run();
        } else {
            SwingUtilities.invokeAndWait(r);
        }
    }

    protected static <T> T holen(Callable<T> c) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            return c.call();
        }
        Object[] o = new Object[1];
        Exception[] f = new Exception[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                o[0] = c.call();
            } catch (Exception x) {
                f[0] = x;
            }
        });
        if (f[0] != null) {
            throw f[0];
        }
        @SuppressWarnings("unchecked")
        T t = (T) o[0];
        return t;
    }
}
