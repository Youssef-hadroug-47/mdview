package dev.youssef.mdview.layout;

import dev.youssef.mdview.doc.Style;

public record Cell(String text, Style style, int width) {
    public Cell {
        if (width < 0) {
            throw new IllegalArgumentException("width must be >= 0");
        }
    }
}
