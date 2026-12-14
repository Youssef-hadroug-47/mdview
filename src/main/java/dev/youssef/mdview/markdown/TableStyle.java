package dev.youssef.mdview.markdown;

import java.util.Locale;

/**
 * Characters used to draw Markdown tables. Each rule (top, header separator, bottom) is
 * {@code left + fill… + junction + fill… + right}; rows are {@code vertical} between cells.
 * An empty {@code top}/{@code bottom} means that border is not drawn; {@code outer == false}
 * drops the left and right edges entirely.
 */
public enum TableStyle {
    ROUNDED("rounded", "Rounded corners, light lines (default)", true,
            "╭─┬╮", "├─┼┤", "╰─┴╯", "│"),
    SHARP("sharp", "Square corners, light lines", true,
            "┌─┬┐", "├─┼┤", "└─┴┘", "│"),
    HEAVY("heavy", "Thick lines", true,
            "┏━┳┓", "┣━╋┫", "┗━┻┛", "┃"),
    DOUBLE("double", "Double lines", true,
            "╔═╦╗", "╠═╬╣", "╚═╩╝", "║"),
    HEAVY_HEAD("heavy-head", "Light frame with a thick header rule", true,
            "┌─┬┐", "┝━┿┥", "└─┴┘", "│"),
    MINIMAL("minimal", "No outer frame, inner lines only", false,
            "", "─┼", "", "│"),
    MARKDOWN("markdown", "Pipe table, as written in Markdown", true,
            "", "|-||", "", "|"),
    ASCII("ascii", "Plain ASCII for terminals without box drawing", true,
            "+-++", "+-++", "+-++", "|");

    public static final TableStyle DEFAULT = ROUNDED;

    private final String id;
    private final String description;
    private final boolean outer;
    private final String top;
    private final String middle;
    private final String bottom;
    private final String vertical;

    /**
     * Rules are given as {@code left fill junction right} (4 chars) for framed styles, or
     * {@code fill junction} (2 chars) when {@code outer} is false.
     */
    TableStyle(String id, String description, boolean outer, String top, String middle, String bottom,
            String vertical) {
        this.id = id;
        this.description = description;
        this.outer = outer;
        this.top = top;
        this.middle = middle;
        this.bottom = bottom;
        this.vertical = vertical;
    }

    public String id() {
        return id;
    }

    public String description() {
        return description;
    }

    public static TableStyle parse(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.strip().toLowerCase(Locale.ROOT).replace('_', '-');
        for (TableStyle style : values()) {
            if (style.id.equals(normalized)) {
                return style;
            }
        }
        return null;
    }

    public static String names() {
        StringBuilder names = new StringBuilder();
        for (TableStyle style : values()) {
            if (!names.isEmpty()) {
                names.append(", ");
            }
            names.append(style.id);
        }
        return names.toString();
    }

    /** Text before the first cell of a row. */
    String rowStart() {
        return outer ? vertical + " " : "";
    }

    /** Text between two cells of a row. */
    String rowSeparator() {
        return " " + vertical + " ";
    }

    /** Text after the last cell of a row. */
    String rowEnd() {
        return outer ? " " + vertical : "";
    }

    String topRule(int[] widths) {
        return rule(top, widths);
    }

    String headerRule(int[] widths) {
        return rule(middle, widths);
    }

    String bottomRule(int[] widths) {
        return rule(bottom, widths);
    }

    /** A rule lined up with the rows, or null when this style draws no such rule. */
    private String rule(String chars, int[] widths) {
        if (chars.isEmpty()) {
            return null;
        }
        String left = outer ? chars.substring(0, 1) : "";
        String fill = outer ? chars.substring(1, 2) : chars.substring(0, 1);
        String junction = outer ? chars.substring(2, 3) : chars.substring(1, 2);
        String right = outer ? chars.substring(3, 4) : "";
        StringBuilder line = new StringBuilder(left);
        for (int column = 0; column < widths.length; column++) {
            if (column > 0) {
                line.append(junction);
            }
            // Each cell is padded by one space on every side that touches a vertical line.
            int padding = (outer || column > 0 ? 1 : 0) + (outer || column < widths.length - 1 ? 1 : 0);
            line.append(fill.repeat(Math.max(1, widths[column] + padding)));
        }
        return line.append(right).toString();
    }
}
