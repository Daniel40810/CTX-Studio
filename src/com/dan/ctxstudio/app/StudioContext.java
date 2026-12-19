package com.dan.ctxstudio.app;

import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.dal.SqlLog;
import com.dan.ctxstudio.ui.FBusyIndicator;
import com.dan.ctxstudio.ui.FDialogs;
import java.awt.Component;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import javax.swing.*;

/** Gemeinsamer Zustand des Studios: Sitzung, Busy-Anzeige, asynchrone DB-Aufgaben. */
public final class StudioContext {

    private static final StudioContext INSTANCE = new StudioContext();

    private CtxSession session;
    private final FBusyIndicator busy = new FBusyIndicator();
    private final List<Consumer<CtxSession>> sessionListeners = new CopyOnWriteArrayList<>();
    private final List<Consumer<String>> statusListeners = new CopyOnWriteArrayList<>();
    private Component root;

    private StudioContext() { }

    public static StudioContext get() { return INSTANCE; }

    public CtxSession getSession() { return session; }

    public boolean isConnected() { return session != null; }

    public void setSession(CtxSession s) {
        if (session != null && session != s) session.close();
        session = s;
        for (Consumer<CtxSession> l : sessionListeners) l.accept(s);
    }

    public void addSessionListener(Consumer<CtxSession> l) { sessionListeners.add(l); }

    public void addStatusListener(Consumer<String> l) { statusListeners.add(l); }

    public void status(String text) {
        for (Consumer<String> l : statusListeners) l.accept(text);
    }

    public FBusyIndicator getBusy() { return busy; }

    public void setRoot(Component c) { root = c; }

    public Component getRoot() { return root; }

    public <T> void run(String what, Callable<T> task, Consumer<T> onOk) {
        run(what, task, onOk, null);
    }

    /**
     * Führt eine DB-Aufgabe auf dem Worker-Thread aus; Ergebnis/Fehler kommen auf dem EDT an.
     * Ohne eigenen Fehler-Handler wird ein F-Fehlerdialog gezeigt.
     */
    public <T> void run(String what, Callable<T> task, Consumer<T> onOk, Consumer<Throwable> onError) {
        if (session == null) {
            FDialogs.info(root, "Keine Verbindung", "Bitte zuerst über die Verbindungsleiste mit einer Datenbank verbinden.");
            return;
        }
        busy.begin();
        status(what + " …");
        final long t0 = System.currentTimeMillis();
        session.submit(() -> {
            try {
                T r = task.call();
                SwingUtilities.invokeLater(() -> {
                    busy.end();
                    status(what + " – fertig (" + (System.currentTimeMillis() - t0) + " ms)");
                    if (onOk != null) onOk.accept(r);
                });
            } catch (Throwable t) {
                SqlLog.error(what + ": " + t.getMessage(), t);
                SwingUtilities.invokeLater(() -> {
                    busy.end();
                    status(what + " – Fehler");
                    if (onError != null) onError.accept(t);
                    else FDialogs.error(root, what, t);
                });
            }
            return null;
        });
    }
}
