package dev.youssef.mdview.util;

import java.text.BreakIterator;
import java.util.Locale;

public final class TextWidth {
    private TextWidth() {}

    public static int of(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        BreakIterator iterator = BreakIterator.getCharacterInstance(Locale.ROOT);
        iterator.setText(text);
        int width = 0;
        for (int start = iterator.first(), end = iterator.next(); end != BreakIterator.DONE; start = end, end = iterator.next()) {
            width += ofCluster(text.substring(start, end));
        }
        return width;
    }

    private static int ofCluster(String cluster) {
        int width = 0;
        boolean keycap = false;
        for (int i = 0; i < cluster.length(); ) {
            int codePoint = cluster.codePointAt(i);
            if (codePoint == 0x20E3) {
                keycap = true;
            }
            width = Math.max(width, of(codePoint));
            i += Character.charCount(codePoint);
        }
        return keycap ? Math.max(2, width) : width;
    }

    public static int ofGrapheme(String grapheme) {
        return ofCluster(grapheme);
    }

    public static int of(int codePoint) {
        if (codePoint == '\t') {
            return 4;
        }
        if (codePoint == '\n' || codePoint == '\r') {
            return 0;
        }
        if (codePoint == 0x200B || codePoint == 0xFEFF || codePoint == 0x200D) {
            return 0;
        }
        if (codePoint >= 0xFE00 && codePoint <= 0xFE0F) {
            return 0;
        }
        int type = Character.getType(codePoint);
        if (type == Character.NON_SPACING_MARK
                || type == Character.ENCLOSING_MARK
                || type == Character.COMBINING_SPACING_MARK) {
            return 0;
        }
        if (isWide(codePoint)) {
            return 2;
        }
        return 1;
    }

    private static boolean isWide(int cp) {
        return (cp >= 0x1100 && cp <= 0x115F)
                || cp == 0x2329
                || cp == 0x232A
                || (cp >= 0x2E80 && cp <= 0xA4CF && cp != 0x303F)
                || (cp >= 0xAC00 && cp <= 0xD7A3)
                || (cp >= 0xF900 && cp <= 0xFAFF)
                || (cp >= 0xFE10 && cp <= 0xFE19)
                || (cp >= 0xFE30 && cp <= 0xFE6F)
                || (cp >= 0xFF00 && cp <= 0xFF60)
                || (cp >= 0xFFE0 && cp <= 0xFFE6)
                || (cp >= 0x1F000 && cp <= 0x1F02F)
                || (cp >= 0x1F0A0 && cp <= 0x1F0FF)
                || (cp >= 0x1F1E6 && cp <= 0x1F1FF)
                || (cp >= 0x1F300 && cp <= 0x1F64F)
                || (cp >= 0x1F680 && cp <= 0x1F6FF)
                || (cp >= 0x1F900 && cp <= 0x1F9FF)
                || (cp >= 0x1FA70 && cp <= 0x1FAFF)
                || (cp >= 0x20000 && cp <= 0x3FFFD);
    }

    public static String truncate(String text, int maxColumns) {
        if (maxColumns <= 0) {
            return "";
        }
        BreakIterator iterator = BreakIterator.getCharacterInstance(Locale.ROOT);
        iterator.setText(text);
        StringBuilder sb = new StringBuilder();
        int used = 0;
        for (int start = iterator.first(), end = iterator.next(); end != BreakIterator.DONE; start = end, end = iterator.next()) {
            String cluster = text.substring(start, end);
            int width = ofCluster(cluster);
            if (used + width > maxColumns) {
                break;
            }
            sb.append(cluster);
            used += width;
        }
        return sb.toString();
    }

    public static String fit(String text, int columns) {
        String truncated = truncate(text, columns);
        int width = of(truncated);
        if (width >= columns) {
            return truncated;
        }
        return truncated + " ".repeat(columns - width);
    }
}
