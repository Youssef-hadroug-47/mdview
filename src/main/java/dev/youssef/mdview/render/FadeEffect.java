package dev.youssef.mdview.render;

import java.util.Locale;
import java.util.Map;
import org.jline.terminal.Terminal;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;
import org.jline.utils.ColorPalette;

public final class FadeEffect {
    private static final long F_FOREGROUND_IND = 0x00000100L;
    private static final long F_FOREGROUND_RGB = 0x00000200L;
    private static final long F_BACKGROUND_IND = 0x00000400L;
    private static final long F_BACKGROUND_RGB = 0x00000800L;
    private static final int FG_COLOR_EXP = 15;
    private static final int BG_COLOR_EXP = 39;

    public static final int DEFAULT_FRAMES = 12;
    public static final long DEFAULT_FRAME_DELAY_MS = 25;
    public static final double CASCADE_SPREAD = 0.30;

    private static final Map<String, Integer> NAMED_BACKGROUNDS = Map.ofEntries(
            Map.entry("black", 0x000000),
            Map.entry("white", 0xFFFFFF),
            Map.entry("solarized", 0x002B36),
            Map.entry("solarized-dark", 0x002B36),
            Map.entry("solarized-light", 0xFDF6E3),
            Map.entry("dracula", 0x282A36),
            Map.entry("nord", 0x2E3440),
            Map.entry("gruvbox", 0x282828),
            Map.entry("gruvbox-dark", 0x282828),
            Map.entry("onedark", 0x282C34),
            Map.entry("one-dark", 0x282C34),
            Map.entry("catppuccin", 0x24273A),
            Map.entry("macchiato", 0x24273A),
            Map.entry("tokyonight", 0x1A1B26),
            Map.entry("tokyo-night", 0x1A1B26));

    private FadeEffect() {}

    public static Integer parseColor(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String s = value.strip().toLowerCase(Locale.ROOT);
        if (s.startsWith("#")) {
            s = s.substring(1);
        } else if (s.startsWith("0x")) {
            s = s.substring(2);
        }
        Integer named = NAMED_BACKGROUNDS.get(s);
        if (named != null) {
            return named;
        }
        if (s.length() == 3 || s.length() == 6) {
            try {
                if (s.length() == 3) {
                    char r = s.charAt(0);
                    char g = s.charAt(1);
                    char b = s.charAt(2);
                    s = "" + r + r + g + g + b + b;
                }
                return Integer.parseInt(s, 16);
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    public static int detectBackgroundColor(Terminal terminal, Theme.Palette palette, String explicitBackground) {
        Integer explicit = parseColor(explicitBackground);
        if (explicit != null) {
            return explicit;
        }
        if (terminal != null) {
            try {
                int termBg = terminal.getDefaultBackgroundColor();
                if (termBg != -1) {
                    return termBg & 0xFFFFFF;
                }
            } catch (Exception ignored) {
            }
        }
        String colorfgbg = System.getenv("COLORFGBG");
        if (colorfgbg != null && !colorfgbg.isBlank()) {
            String[] parts = colorfgbg.split(";");
            if (parts.length >= 2) {
                try {
                    int bgIdx = Integer.parseInt(parts[parts.length - 1].strip());
                    if (bgIdx >= 0 && bgIdx < 256) {
                        return ColorPalette.DEFAULT.getColor(bgIdx) & 0xFFFFFF;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return (palette == Theme.Palette.LIGHT) ? 0xFFFFFF : 0x000000;
    }

    public static double rowFactor(int row, int totalRows, double progress) {
        if (progress >= 1.0) {
            return 1.0;
        }
        if (progress <= 0.0) {
            return 0.0;
        }
        double rowOffset = CASCADE_SPREAD * (totalRows <= 1 ? 0.0 : (double) row / (totalRows - 1));
        double rawFactor = (progress - rowOffset) / (1.0 - CASCADE_SPREAD);
        double clamped = Math.max(0.0, Math.min(1.0, rawFactor));
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }

    public static AttributedString fade(AttributedString text, double factor, Theme.Palette palette) {
        int baseColor = (palette == Theme.Palette.LIGHT) ? 0xFFFFFF : 0x000000;
        return fade(text, factor, baseColor, palette);
    }

    public static AttributedString fade(AttributedString text, double factor, int baseColor, Theme.Palette palette) {
        return fade(text, factor, baseColor, -1, palette);
    }

    public static AttributedString fade(
            AttributedString text, double factor, int baseColor, int defaultForeground, Theme.Palette palette) {
        if (text == null || text.length() == 0 || factor >= 1.0) {
            return text;
        }
        AttributedStringBuilder sb = new AttributedStringBuilder(text.length());
        int runStart = 0;
        AttributedStyle currentStyle = text.styleAt(0);
        for (int i = 1; i <= text.length(); i++) {
            AttributedStyle nextStyle = (i < text.length()) ? text.styleAt(i) : null;
            if (i == text.length() || !currentStyle.equals(nextStyle)) {
                AttributedStyle fadedStyle =
                        fadeStyle(currentStyle, factor, baseColor, defaultForeground, palette);
                sb.style(fadedStyle);
                sb.append(text.subSequence(runStart, i).toString());
                runStart = i;
                currentStyle = nextStyle;
            }
        }
        return sb.toAttributedString();
    }

    public static AttributedStyle fadeStyle(AttributedStyle style, double factor, Theme.Palette palette) {
        int baseColor = (palette == Theme.Palette.LIGHT) ? 0xFFFFFF : 0x000000;
        return fadeStyle(style, factor, baseColor, -1, palette);
    }

    public static AttributedStyle fadeStyle(AttributedStyle style, double factor, int baseColor, Theme.Palette palette) {
        return fadeStyle(style, factor, baseColor, -1, palette);
    }

    public static AttributedStyle fadeStyle(
            AttributedStyle style, double factor, int baseColor, int defaultForeground, Theme.Palette palette) {
        if (style == null || factor >= 1.0) {
            return style;
        }
        double clampedFactor = Math.max(0.0, Math.min(1.0, factor));
        long s = style.getStyle();
        int bgR = (baseColor >> 16) & 0xFF;
        int bgG = (baseColor >> 8) & 0xFF;
        int bgB = baseColor & 0xFF;

        int targetFgR;
        int targetFgG;
        int targetFgB;

        if ((s & F_FOREGROUND_RGB) != 0) {
            int rgb = (int) ((s >>> FG_COLOR_EXP) & 0xFFFFFFL);
            targetFgR = (rgb >> 16) & 0xFF;
            targetFgG = (rgb >> 8) & 0xFF;
            targetFgB = rgb & 0xFF;
        } else if ((s & F_FOREGROUND_IND) != 0) {
            int index = (int) ((s >>> FG_COLOR_EXP) & 0xFFL);
            int rgb = ColorPalette.DEFAULT.getColor(index);
            targetFgR = (rgb >> 16) & 0xFF;
            targetFgG = (rgb >> 8) & 0xFF;
            targetFgB = rgb & 0xFF;
        } else {
            int target = defaultForeground >= 0
                    ? defaultForeground
                    : (palette == Theme.Palette.LIGHT ? 0x1E1E1E : 0xD7D7D7);
            targetFgR = (target >> 16) & 0xFF;
            targetFgG = (target >> 8) & 0xFF;
            targetFgB = target & 0xFF;
        }

        int fgR = clampColor((int) Math.round(bgR + clampedFactor * (targetFgR - bgR)));
        int fgG = clampColor((int) Math.round(bgG + clampedFactor * (targetFgG - bgG)));
        int fgB = clampColor((int) Math.round(bgB + clampedFactor * (targetFgB - bgB)));

        AttributedStyle result = style.foregroundRgb((fgR << 16) | (fgG << 8) | fgB);

        if ((s & F_BACKGROUND_RGB) != 0 || (s & F_BACKGROUND_IND) != 0) {
            int targetBgR;
            int targetBgG;
            int targetBgB;
            if ((s & F_BACKGROUND_RGB) != 0) {
                int rgb = (int) ((s >>> BG_COLOR_EXP) & 0xFFFFFFL);
                targetBgR = (rgb >> 16) & 0xFF;
                targetBgG = (rgb >> 8) & 0xFF;
                targetBgB = rgb & 0xFF;
            } else {
                int index = (int) ((s >>> BG_COLOR_EXP) & 0xFFL);
                int rgb = ColorPalette.DEFAULT.getColor(index);
                targetBgR = (rgb >> 16) & 0xFF;
                targetBgG = (rgb >> 8) & 0xFF;
                targetBgB = rgb & 0xFF;
            }
            int curBgR = clampColor((int) Math.round(bgR + clampedFactor * (targetBgR - bgR)));
            int curBgG = clampColor((int) Math.round(bgG + clampedFactor * (targetBgG - bgG)));
            int curBgB = clampColor((int) Math.round(bgB + clampedFactor * (targetBgB - bgB)));
            result = result.backgroundRgb((curBgR << 16) | (curBgG << 8) | curBgB);
        }

        return result;
    }

    private static int clampColor(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
