package dev.youssef.mdview.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ThemeTest {
    @Test
    void parsesPaletteNames() {
        assertThat(Theme.Palette.parse("DARK")).isEqualTo(Theme.Palette.DARK);
        assertThat(Theme.Palette.parse(" light ")).isEqualTo(Theme.Palette.LIGHT);
        assertThat(Theme.Palette.parse("mono")).isEqualTo(Theme.Palette.MONO);
        assertThat(Theme.Palette.parse("auto")).isEqualTo(Theme.Palette.AUTO);
        assertThat(Theme.Palette.parse("neon")).isNull();
        assertThat(Theme.Palette.parse(" ")).isNull();
    }

    @Test
    void detectsLightBackgroundFromColorFgbg() {
        assertThat(Theme.Palette.AUTO.resolve(Map.of("COLORFGBG", "0;15"))).isEqualTo(Theme.Palette.LIGHT);
        assertThat(Theme.Palette.AUTO.resolve(Map.of("COLORFGBG", "0;231"))).isEqualTo(Theme.Palette.LIGHT);
        assertThat(Theme.Palette.AUTO.resolve(Map.of("COLORFGBG", "15;0"))).isEqualTo(Theme.Palette.DARK);
        assertThat(Theme.Palette.AUTO.resolve(Map.of())).isEqualTo(Theme.Palette.DARK);
    }

    @Test
    void forcesMonoWhenColorIsDisabled() {
        assertThat(new Theme(false, Theme.Palette.LIGHT).palette()).isEqualTo(Theme.Palette.MONO);
        assertThat(new Theme(true, Theme.Palette.MONO).palette()).isEqualTo(Theme.Palette.MONO);
    }

    @Test
    void usesRequestedPaletteWhenColorIsEnabled() {
        assertThat(new Theme(true, Theme.Palette.LIGHT).palette()).isEqualTo(Theme.Palette.LIGHT);
        assertThat(new Theme(true, Theme.Palette.AUTO).palette()).isIn(Theme.Palette.DARK, Theme.Palette.LIGHT);
    }
}
