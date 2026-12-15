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
        int base = -1;
        boolean keycap = false;
        boolean emojiPresentation = false;
        boolean textPresentation = false;
        for (int i = 0; i < cluster.length(); ) {
            int codePoint = cluster.codePointAt(i);
            if (base < 0) {
                base = codePoint;
            }
            switch (codePoint) {
                case 0x20E3 -> keycap = true;
                case 0xFE0F -> emojiPresentation = true;
                case 0xFE0E -> textPresentation = true;
                default -> { }
            }
            width = Math.max(width, of(codePoint));
            i += Character.charCount(codePoint);
        }
        if (width == 0) {
            return 0;
        }
        if (keycap) {
            // Keycaps (1️⃣) are drawn as one emoji glyph.
            return Math.max(2, width);
        }
        if (emojiPresentation && base >= 0x00A9) {
            // VS16 asks for the colour emoji glyph (❤️ ⚠️ ✔️), which terminals draw two columns wide.
            return 2;
        }
        if (textPresentation && width == 2 && !isEastAsianIdeographic(base)) {
            // VS15 asks for the monochrome text glyph (☔︎), which is one column.
            return 1;
        }
        return width;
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
        if (codePoint == 0x200B || codePoint == 0xFEFF || codePoint == 0x200D || codePoint == 0x2060) {
            return 0;
        }
        if ((codePoint >= 0xFE00 && codePoint <= 0xFE0F) || (codePoint >= 0xE0100 && codePoint <= 0xE01EF)) {
            return 0;
        }
        if (codePoint >= 0xE0020 && codePoint <= 0xE007F) {
            return 0; // emoji tag characters (subdivision flags)
        }
        if (codePoint >= 0x1160 && codePoint <= 0x11FF) {
            return 0; // Hangul medial vowels and final consonants join the leading consonant
        }
        if (codePoint == 0x00AD) {
            return 1; // soft hyphen: terminals still give it a column
        }
        int type = Character.getType(codePoint);
        if (type == Character.NON_SPACING_MARK
                || type == Character.ENCLOSING_MARK
                || type == Character.COMBINING_SPACING_MARK
                || type == Character.FORMAT) {
            return 0;
        }
        if (isWide(codePoint)) {
            return 2;
        }
        return 1;
    }

    private static boolean isEastAsianIdeographic(int cp) {
        return cp < 0x1F000 && !(cp >= 0x2300 && cp <= 0x2BFF);
    }

    /**
     * Unicode East_Asian_Width W and F ranges (Unicode 15.1), the table terminals use via wcwidth,
     * plus regional indicators so a flag pair occupies two columns.
     */
    private static final int[] WIDE = {
        0x1100, 0x115F, 0x231A, 0x231B, 0x2329, 0x232A, 0x23E9, 0x23EC, 0x23F0, 0x23F0,
        0x23F3, 0x23F3, 0x25FD, 0x25FE, 0x2614, 0x2615, 0x2648, 0x2653, 0x267F, 0x267F,
        0x2693, 0x2693, 0x26A1, 0x26A1, 0x26AA, 0x26AB, 0x26BD, 0x26BE, 0x26C4, 0x26C5,
        0x26CE, 0x26CE, 0x26D4, 0x26D4, 0x26EA, 0x26EA, 0x26F2, 0x26F3, 0x26F5, 0x26F5,
        0x26FA, 0x26FA, 0x26FD, 0x26FD, 0x2705, 0x2705, 0x270A, 0x270B, 0x2728, 0x2728,
        0x274C, 0x274C, 0x274E, 0x274E, 0x2753, 0x2755, 0x2757, 0x2757, 0x2795, 0x2797,
        0x27B0, 0x27B0, 0x27BF, 0x27BF, 0x2B1B, 0x2B1C, 0x2B50, 0x2B50, 0x2B55, 0x2B55,
        0x2E80, 0x2E99, 0x2E9B, 0x2EF3, 0x2F00, 0x2FD5, 0x2FF0, 0x303E, 0x3041, 0x3096,
        0x3099, 0x30FF, 0x3105, 0x312F, 0x3131, 0x318E, 0x3190, 0x31E3, 0x31EF, 0x321E,
        0x3220, 0x3247, 0x3250, 0xA48C, 0xA490, 0xA4C6, 0xA960, 0xA97C, 0xAC00, 0xD7A3,
        0xF900, 0xFAFF, 0xFE10, 0xFE19, 0xFE30, 0xFE52, 0xFE54, 0xFE66, 0xFE68, 0xFE6B,
        0xFF01, 0xFF60, 0xFFE0, 0xFFE6,
        0x16FE0, 0x16FE4, 0x16FF0, 0x16FF1, 0x17000, 0x187F7, 0x18800, 0x18CD5,
        0x18D00, 0x18D08, 0x1AFF0, 0x1AFF3, 0x1AFF5, 0x1AFFB, 0x1AFFD, 0x1AFFE,
        0x1B000, 0x1B122, 0x1B132, 0x1B132, 0x1B150, 0x1B152, 0x1B155, 0x1B155,
        0x1B164, 0x1B167, 0x1B170, 0x1B2FB,
        0x1F004, 0x1F004, 0x1F0CF, 0x1F0CF, 0x1F18E, 0x1F18E, 0x1F191, 0x1F19A,
        0x1F1E6, 0x1F1FF, 0x1F200, 0x1F202, 0x1F210, 0x1F23B, 0x1F240, 0x1F248,
        0x1F250, 0x1F251, 0x1F260, 0x1F265, 0x1F300, 0x1F320, 0x1F32D, 0x1F335,
        0x1F337, 0x1F37C, 0x1F37E, 0x1F393, 0x1F3A0, 0x1F3CA, 0x1F3CF, 0x1F3D3,
        0x1F3E0, 0x1F3F0, 0x1F3F4, 0x1F3F4, 0x1F3F8, 0x1F43E, 0x1F440, 0x1F440,
        0x1F442, 0x1F4FC, 0x1F4FF, 0x1F53D, 0x1F54B, 0x1F54E, 0x1F550, 0x1F567,
        0x1F57A, 0x1F57A, 0x1F595, 0x1F596, 0x1F5A4, 0x1F5A4, 0x1F5FB, 0x1F64F,
        0x1F680, 0x1F6C5, 0x1F6CC, 0x1F6CC, 0x1F6D0, 0x1F6D2, 0x1F6D5, 0x1F6D7,
        0x1F6DC, 0x1F6DF, 0x1F6EB, 0x1F6EC, 0x1F6F4, 0x1F6FC, 0x1F7E0, 0x1F7EB,
        0x1F7F0, 0x1F7F0, 0x1F90C, 0x1F93A, 0x1F93C, 0x1F945, 0x1F947, 0x1F9FF,
        0x1FA70, 0x1FA7C, 0x1FA80, 0x1FA89, 0x1FA8F, 0x1FAC6, 0x1FACE, 0x1FADC,
        0x1FADF, 0x1FAE9, 0x1FAF0, 0x1FAF8,
        0x20000, 0x2FFFD, 0x30000, 0x3FFFD,
    };

    private static boolean isWide(int cp) {
        if (cp < WIDE[0]) {
            return false;
        }
        int low = 0;
        int high = WIDE.length / 2 - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (cp < WIDE[2 * mid]) {
                high = mid - 1;
            } else if (cp > WIDE[2 * mid + 1]) {
                low = mid + 1;
            } else {
                return true;
            }
        }
        return false;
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
