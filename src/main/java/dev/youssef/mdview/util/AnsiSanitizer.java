package dev.youssef.mdview.util;

public final class AnsiSanitizer {
    private AnsiSanitizer() {}

    public static String sanitize(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); ) {
            int cp = input.codePointAt(i);
            i += Character.charCount(cp);

            if (cp == 0x1B) {
                i = skipEscape(input, i);
                continue;
            }
            if (cp == '\n' || cp == '\t') {
                out.appendCodePoint(cp);
                continue;
            }
            if (cp == '\r') {
                continue;
            }
            if (cp < 0x20 || cp == 0x7F) {
                continue;
            }
            if (cp >= 0x80 && cp <= 0x9F) {
                continue;
            }
            if (cp == 0x2028 || cp == 0x2029) {
                out.append(' ');
                continue;
            }
            if ((cp >= 0x202A && cp <= 0x202E) || (cp >= 0x2066 && cp <= 0x2069)) {
                continue;
            }
            if (cp == 0x200B || cp == 0xFEFF) {
                continue;
            }
            out.appendCodePoint(cp);
        }
        return out.toString();
    }

    private static int skipEscape(String input, int index) {
        if (index >= input.length()) {
            return index;
        }
        char next = input.charAt(index);
        if (next == '[') {
            return skipCsi(input, index + 1);
        }
        if (next == ']') {
            return skipOsc(input, index + 1);
        }
        if (next == 'P' || next == 'X' || next == '^' || next == '_') {
            return skipStringTerminated(input, index + 1);
        }
        return index + 1;
    }

    private static int skipCsi(String input, int index) {
        int i = index;
        while (i < input.length()) {
            char c = input.charAt(i);
            i++;
            if (c >= 0x40 && c <= 0x7E) {
                break;
            }
        }
        return i;
    }

    private static int skipOsc(String input, int index) {
        int i = index;
        while (i < input.length()) {
            char c = input.charAt(i);
            if (c == 0x07) {
                return i + 1;
            }
            if (c == 0x1B && i + 1 < input.length() && input.charAt(i + 1) == '\\') {
                return i + 2;
            }
            if (c == 0x9C) {
                return i + 1;
            }
            i++;
        }
        return i;
    }

    private static int skipStringTerminated(String input, int index) {
        int i = index;
        while (i < input.length()) {
            char c = input.charAt(i);
            if (c == 0x1B && i + 1 < input.length() && input.charAt(i + 1) == '\\') {
                return i + 2;
            }
            if (c == 0x9C) {
                return i + 1;
            }
            i++;
        }
        return i;
    }
}
