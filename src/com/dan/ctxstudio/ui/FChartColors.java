package com.dan.ctxstudio.ui;

import java.awt.Color;

/** Reihenfarben für Charts: unterscheidbar auf dunklem Grund, beginnend mit Türkis und Magenta. */
public final class FChartColors {

    private static final Color[] SERIES = {
        FTheme.TEAL, FTheme.MAGENTA, FTheme.INFO, FTheme.WARN, FTheme.SYN_NUMBER, FTheme.OK,
        FTheme.SYN_STRING, FTheme.SYN_CTX, FTheme.TEAL_LIGHT, new Color(0x9AA8B8), new Color(0x6B8CFF), new Color(0xD08040)
    };

    private FChartColors() { }

    public static Color series(int i) {
        return SERIES[Math.floorMod(i, SERIES.length)];
    }
}
