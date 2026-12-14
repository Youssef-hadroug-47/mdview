package dev.youssef.mdview.render;

import dev.youssef.mdview.doc.Style;
import java.util.Locale;
import java.util.Map;
import org.jline.utils.AttributedStyle;

public final class Theme {
    public enum Palette {
        AUTO,
        DARK,
        LIGHT,
        MONO;

        public static Palette parse(String value) {
            if (value == null || value.isBlank()) {
                return null;
            }
            return switch (value.strip().toLowerCase(Locale.ROOT)) {
                case "auto" -> AUTO;
                case "dark" -> DARK;
                case "light" -> LIGHT;
                case "mono" -> MONO;
                default -> null;
            };
        }

        public Palette resolve() {
            return resolve(System.getenv());
        }

        public Palette resolve(Map<String, String> environment) {
            if (this != AUTO) {
                return this;
            }
            String value = environment.get("COLORFGBG");
            if (value == null || value.isBlank()) {
                return DARK;
            }
            String[] parts = value.split(";");
            for (int i = parts.length - 1; i >= 0; i--) {
                try {
                    int background = Integer.parseInt(parts[i].strip());
                    return isLight(background) ? LIGHT : DARK;
                } catch (NumberFormatException ignored) {
                }
            }
            return DARK;
        }

        private static boolean isLight(int background) {
            return background == 7 || background == 15 || background >= 231;
        }
    }

    private final boolean color;
    private final Palette palette;
    private final boolean accentHeadings;

    public Theme(boolean color) {
        this(color, Palette.DARK);
    }

    public Theme(boolean color, Palette palette) {
        this(color, palette, false);
    }

    /**
     * @param accentHeadings set when headings cannot be scaled (no OSC 66): H1 becomes a coloured
     *     pill (glamour style) and H2 is underlined (Rich style), so the top levels still stand out.
     */
    public Theme(boolean color, Palette palette, boolean accentHeadings) {
        Palette requested = palette == null ? Palette.AUTO : palette;
        this.palette = color ? requested.resolve() : Palette.MONO;
        this.color = color && this.palette != Palette.MONO;
        this.accentHeadings = accentHeadings;
    }

    public Palette palette() {
        return palette;
    }

    public boolean color() {
        return color;
    }

    public AttributedStyle style(Style style) {
        AttributedStyle result = AttributedStyle.DEFAULT;
        if (style.bold() || style.heading() > 0) {
            result = result.bold();
        }
        if (style.italic()) {
            result = result.italic();
        }
        if (style.strike()) {
            result = result.crossedOut();
        }
        if (style.link()) {
            result = result.underline();
            if (color) {
                result = result.foreground(AttributedStyle.BLUE);
            }
        }
        if (style.code()) {
            result = color ? result.foreground(codeColor()) : result.inverse();
        }
        if (style.heading() > 0) {
            if (color) {
                result = result.foreground(headingColor(style.heading()));
            }
            if (style.heading() >= 4) {
                result = result.faint();
            }
            if (accentHeadings && style.heading() == 1) {
                result = color
                        ? result.foreground(pillForeground()).background(headingColor(1))
                        : result.inverse();
            } else if (accentHeadings && style.heading() == 2) {
                result = result.underline();
            }
        }
        if (style.quote() || style.dim()) {
            result = result.faint();
        }
        if (style.marker()) {
            if (color) {
                result = result.foreground(markerColor());
            } else {
                result = result.bold();
            }
        }
        return result;
    }

    public AttributedStyle selection(AttributedStyle base) {
        return base.inverse();
    }

    public AttributedStyle searchMatch(AttributedStyle base) {
        return base.underline();
    }

    public AttributedStyle searchCurrent(AttributedStyle base) {
        return base.inverse().bold();
    }

    public AttributedStyle status() {
        return AttributedStyle.DEFAULT.inverse();
    }

    public AttributedStyle helpTitle() {
        AttributedStyle style = AttributedStyle.DEFAULT.bold();
        return color ? style.foreground(helpTitleColor()) : style;
    }

    public AttributedStyle helpBody() {
        return AttributedStyle.DEFAULT;
    }

    private int headingColor(int level) {
        // One distinct colour per level, so levels are told apart without OSC 66 sizing.
        if (palette == Palette.LIGHT) {
            return switch (level) {
                case 1 -> AttributedStyle.BLUE;
                case 2 -> AttributedStyle.MAGENTA;
                case 3 -> AttributedStyle.GREEN;
                case 4 -> AttributedStyle.RED;
                case 5 -> AttributedStyle.CYAN;
                default -> AttributedStyle.BLACK;
            };
        }
        return switch (level) {
            case 1 -> AttributedStyle.CYAN;
            case 2 -> AttributedStyle.BLUE;
            case 3 -> AttributedStyle.GREEN;
            case 4 -> AttributedStyle.MAGENTA;
            case 5 -> AttributedStyle.YELLOW;
            default -> AttributedStyle.RED;
        };
    }

    private int pillForeground() {
        return palette == Palette.LIGHT ? AttributedStyle.WHITE : AttributedStyle.BLACK;
    }

    private int codeColor() {
        return palette == Palette.LIGHT ? AttributedStyle.MAGENTA : AttributedStyle.YELLOW;
    }

    private int markerColor() {
        return palette == Palette.LIGHT ? AttributedStyle.RED : AttributedStyle.MAGENTA;
    }

    private int helpTitleColor() {
        return palette == Palette.LIGHT ? AttributedStyle.BLUE : AttributedStyle.CYAN;
    }
}
