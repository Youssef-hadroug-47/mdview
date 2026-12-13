package dev.youssef.mdview.layout;

public record LayoutOptions(int width, boolean wrap, boolean textSizing) {
    public LayoutOptions(int width, boolean wrap) {
        this(width, wrap, false);
    }

    public LayoutOptions {
        if (width < 0) {
            throw new IllegalArgumentException("width must be >= 0");
        }
    }
}
