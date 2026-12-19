package com.dan.ctxstudio.app;

import com.dan.ctxstudio.icons.FIcon;
import javax.swing.JComponent;

/** Ein Modul (Ansicht) des Studios. */
public interface StudioModule {

    String getId();

    String getTitle();

    FIcon getGlyph();

    JComponent getView();

    /** Sitzung wurde geöffnet (session != null) oder geschlossen (null). */
    default void sessionChanged(com.dan.ctxstudio.dal.CtxSession session) { }

    /** Modul wird sichtbar. */
    default void shown() { }
}
