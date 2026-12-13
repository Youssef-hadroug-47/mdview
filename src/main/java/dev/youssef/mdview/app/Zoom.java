package dev.youssef.mdview.app;

import java.util.Locale;

public enum Zoom {
    NARROW("narrow", 60),
    NORMAL("normal", 80),
    WIDE("wide", 100),
    FULL("full", 0);

    private final String id;
    private final int columns;

    Zoom(String id, int columns) {
        this.id = id;
        this.columns = columns;
    }

    public String id() {
        return id;
    }

    public int contentWidth(int terminalColumns) {
        int max = Math.max(10, terminalColumns - 2);
        return columns == 0 ? max : Math.min(columns, max);
    }

    public Zoom next() {
        Zoom[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public Zoom zoomIn() {
        return this == FULL ? WIDE : this == WIDE ? NORMAL : NARROW;
    }

    public Zoom zoomOut() {
        return this == NARROW ? NORMAL : this == NORMAL ? WIDE : FULL;
    }

    public static Zoom from(String value) {
        if (value == null || value.isBlank()) {
            return NORMAL;
        }
        String normalized = value.toLowerCase(Locale.ROOT);
        for (Zoom zoom : values()) {
            if (zoom.id.equals(normalized)) {
                return zoom;
            }
        }
        return NORMAL;
    }

    public static Zoom forDumpWidth(int width) {
        if (width <= 0) {
            return FULL;
        }
        if (width <= 60) {
            return NARROW;
        }
        if (width <= 80) {
            return NORMAL;
        }
        if (width <= 100) {
            return WIDE;
        }
        return FULL;
    }
}
