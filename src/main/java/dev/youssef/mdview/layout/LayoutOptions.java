package dev.youssef.mdview.layout;

/**
 * @param textSizing   scale H1/H2 with OSC 66 (extra rows are reserved for the scaled text)
 * @param headingPadding pad unscaled H1 with a space on each side, for its background pill
 */
public record LayoutOptions(int width, boolean wrap, boolean textSizing, boolean headingPadding) {
    public LayoutOptions(int width, boolean wrap) {
        this(width, wrap, false, false);
    }

    public LayoutOptions(int width, boolean wrap, boolean textSizing) {
        this(width, wrap, textSizing, false);
    }

    public LayoutOptions {
        if (width < 0) {
            throw new IllegalArgumentException("width must be >= 0");
        }
    }
}
