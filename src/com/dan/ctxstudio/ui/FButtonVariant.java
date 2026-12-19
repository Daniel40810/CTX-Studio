package com.dan.ctxstudio.ui;

import java.awt.Color;

/** Erscheinungsvarianten für {@link FButton}. */
public enum FButtonVariant {
    PRIMARY(new Color(0x00B5AD), new Color(0x8B0024)),
    GHOST(new Color(0x243040), new Color(0x161D27)),
    DANGER(new Color(0xE04058), new Color(0x4D0010)),
    SUCCESS(new Color(0x2ECC8F), new Color(0x0B4A3A));

    public final Color top;
    public final Color bottom;

    FButtonVariant(Color top, Color bottom) {
        this.top = top;
        this.bottom = bottom;
    }
}
