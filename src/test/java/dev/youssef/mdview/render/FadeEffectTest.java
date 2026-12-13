package dev.youssef.mdview.render;

import static org.assertj.core.api.Assertions.assertThat;

import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStyle;
import org.junit.jupiter.api.Test;

class FadeEffectTest {

    @Test
    void preservesTextContentAndLength() {
        AttributedString original = new AttributedString("Hello, markdown viewer!");
        AttributedString faded = FadeEffect.fade(original, 0.5, Theme.Palette.DARK);

        assertThat(faded.toString()).isEqualTo(original.toString());
        assertThat(faded.length()).isEqualTo(original.length());
    }

    @Test
    void returnsSameInstanceWhenFactorIsOneOrAbove() {
        AttributedString original = new AttributedString("Sample text");
        assertThat(FadeEffect.fade(original, 1.0, Theme.Palette.DARK)).isSameAs(original);
        assertThat(FadeEffect.fade(original, 1.5, Theme.Palette.DARK)).isSameAs(original);
    }

    @Test
    void handlesEmptyOrNullText() {
        assertThat(FadeEffect.fade(null, 0.5, Theme.Palette.DARK)).isNull();
        AttributedString empty = new AttributedString("");
        assertThat(FadeEffect.fade(empty, 0.5, Theme.Palette.DARK)).isSameAs(empty);
    }

    @Test
    void preservesTextFormattingAttributes() {
        AttributedStyle style = AttributedStyle.DEFAULT.bold().italic().underline();
        AttributedString original = new AttributedString("Styled text", style);

        AttributedString faded = FadeEffect.fade(original, 0.5, Theme.Palette.DARK);
        AttributedStyle fadedStyle = faded.styleAt(0);

        long raw = fadedStyle.getStyle();
        // Bold (0x1), Italic (0x4), Underline (0x8)
        assertThat(raw & 0x1L).isNotZero();
        assertThat(raw & 0x4L).isNotZero();
        assertThat(raw & 0x8L).isNotZero();
    }

    @Test
    void fadesColorsFromBlackInDarkTheme() {
        AttributedStyle style = AttributedStyle.DEFAULT.foregroundRgb(0x00FF00); // Pure green
        AttributedString original = new AttributedString("Green text", style);

        AttributedString stepLow = FadeEffect.fade(original, 0.2, Theme.Palette.DARK);
        AttributedString stepHigh = FadeEffect.fade(original, 0.8, Theme.Palette.DARK);

        long rawLow = stepLow.styleAt(0).getStyle();
        long rawHigh = stepHigh.styleAt(0).getStyle();

        int rgbLow = (int) ((rawLow >>> 15) & 0xFFFFFFL);
        int rgbHigh = (int) ((rawHigh >>> 15) & 0xFFFFFFL);

        int greenLow = (rgbLow >> 8) & 0xFF;
        int greenHigh = (rgbHigh >> 8) & 0xFF;

        assertThat(greenLow).isLessThan(greenHigh);
        assertThat(greenLow).isGreaterThan(0);
        assertThat(greenHigh).isLessThan(255);
    }

    @Test
    void fadesColorsFromWhiteInLightTheme() {
        AttributedStyle style = AttributedStyle.DEFAULT.foreground(AttributedStyle.RED);
        AttributedString original = new AttributedString("Red text", style);

        AttributedString stepLow = FadeEffect.fade(original, 0.1, Theme.Palette.LIGHT);
        AttributedString stepHigh = FadeEffect.fade(original, 0.9, Theme.Palette.LIGHT);

        long rawLow = stepLow.styleAt(0).getStyle();
        long rawHigh = stepHigh.styleAt(0).getStyle();

        int rgbLow = (int) ((rawLow >>> 15) & 0xFFFFFFL);
        int rgbHigh = (int) ((rawHigh >>> 15) & 0xFFFFFFL);

        // In light theme, at low factor, color should be closer to background (white 255, 255, 255)
        // Red component in RED is high, but green and blue start near 255 and decrease toward target
        int blueLow = rgbLow & 0xFF;
        int blueHigh = rgbHigh & 0xFF;
        assertThat(blueLow).isGreaterThan(blueHigh);
    }

    @Test
    void fadesStyleWithExplicitBackground() {
        AttributedStyle style = AttributedStyle.DEFAULT.foregroundRgb(0xFFFFFF).backgroundRgb(0x808080);
        AttributedStyle faded = FadeEffect.fadeStyle(style, 0.5, Theme.Palette.DARK);

        long raw = faded.getStyle();
        assertThat(raw & 0x00000800L).isNotZero(); // Has background RGB
        assertThat(raw & 0x00000200L).isNotZero(); // Has foreground RGB
    }

    @Test
    void rowFactorCascadesTopToBottom() {
        // At progress 0.5, top row should be further along than bottom row
        double top = FadeEffect.rowFactor(0, 24, 0.5);
        double mid = FadeEffect.rowFactor(12, 24, 0.5);
        double bottom = FadeEffect.rowFactor(23, 24, 0.5);

        assertThat(top).isGreaterThan(mid);
        assertThat(mid).isGreaterThan(bottom);
        assertThat(bottom).isGreaterThanOrEqualTo(0.0);
    }

    @Test
    void rowFactorReachesOneForEntireScreenAtFullProgress() {
        for (int row = 0; row < 24; row++) {
            assertThat(FadeEffect.rowFactor(row, 24, 1.0)).isEqualTo(1.0);
        }
    }

    @Test
    void rowFactorZeroAtStart() {
        for (int row = 0; row < 24; row++) {
            assertThat(FadeEffect.rowFactor(row, 24, 0.0)).isEqualTo(0.0);
        }
    }

    @Test
    void parsesNamedHexAndShortColors() {
        assertThat(FadeEffect.parseColor("#102030")).isEqualTo(0x102030);
        assertThat(FadeEffect.parseColor("102030")).isEqualTo(0x102030);
        assertThat(FadeEffect.parseColor("0x102030")).isEqualTo(0x102030);
        assertThat(FadeEffect.parseColor("#abc")).isEqualTo(0xAABBCC);
        assertThat(FadeEffect.parseColor("dracula")).isEqualTo(0x282A36);
        assertThat(FadeEffect.parseColor("solarized-light")).isEqualTo(0xFDF6E3);
    }

    @Test
    void rejectsInvalidColors() {
        assertThat(FadeEffect.parseColor("not-a-color")).isNull();
        assertThat(FadeEffect.parseColor("#12")).isNull();
        assertThat(FadeEffect.parseColor("  ")).isNull();
        assertThat(FadeEffect.parseColor(null)).isNull();
    }

    @Test
    void detectsExplicitBackgroundWithoutTerminal() {
        assertThat(FadeEffect.detectBackgroundColor(null, Theme.Palette.DARK, "#112233"))
                .isEqualTo(0x112233);
        assertThat(FadeEffect.detectBackgroundColor(null, Theme.Palette.DARK, "nord"))
                .isEqualTo(0x2E3440);
    }

    @Test
    void fadesDefaultForegroundTowardTerminalForeground() {
        AttributedString original = new AttributedString("plain");
        AttributedString faded = FadeEffect.fade(original, 0.5, 0x000000, 0x00FF00, Theme.Palette.DARK);

        int rgb = (int) ((faded.styleAt(0).getStyle() >>> 15) & 0xFFFFFFL);
        assertThat((rgb >> 16) & 0xFF).isLessThan(5);
        assertThat((rgb >> 8) & 0xFF).isBetween(120, 135);
        assertThat(rgb & 0xFF).isLessThan(5);
    }

    @Test
    void faintTextFadesTowardFullForegroundWithoutPreDimming() {
        AttributedStyle style = AttributedStyle.DEFAULT.faint();
        AttributedString original = new AttributedString("dim", style);

        AttributedString faded = FadeEffect.fade(original, 0.5, 0x000000, 0xFFFFFF, Theme.Palette.DARK);

        int rgb = (int) ((faded.styleAt(0).getStyle() >>> 15) & 0xFFFFFFL);
        assertThat((rgb >> 16) & 0xFF).isBetween(120, 135);
    }
}
