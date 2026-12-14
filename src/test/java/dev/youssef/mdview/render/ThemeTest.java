package dev.youssef.mdview.render;

import static org.assertj.core.api.Assertions.assertThat;

import dev.youssef.mdview.doc.Style;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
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

    @Test
    void givesEveryHeadingLevelItsOwnColor() {
        for (Theme.Palette palette : new Theme.Palette[] {Theme.Palette.DARK, Theme.Palette.LIGHT}) {
            Theme theme = new Theme(true, palette);
            Set<String> colors = new HashSet<>();
            for (int level = 1; level <= 6; level++) {
                colors.add(theme.style(Style.NORMAL.withHeading(level)).toAnsi());
            }
            assertThat(colors).as(palette.name()).hasSize(6);
        }
    }

    @Test
    void accentsTopHeadingsOnlyWhenAsked() {
        Theme plain = new Theme(true, Theme.Palette.DARK);
        Theme accented = new Theme(true, Theme.Palette.DARK, true);
        Theme mono = new Theme(false, Theme.Palette.DARK, true);

        assertThat(plain.style(Style.NORMAL.withHeading(1)).toAnsi()).doesNotContain("46");
        assertThat(plain.style(Style.NORMAL.withHeading(2)).toAnsi()).doesNotMatch(".*(^|;)4(;|$).*");
        assertThat(accented.style(Style.NORMAL.withHeading(1)).toAnsi()).contains("30").contains("46");
        assertThat(accented.style(Style.NORMAL.withHeading(2)).toAnsi()).matches(".*(^|;)4(;|$).*");
        assertThat(mono.style(Style.NORMAL.withHeading(1)).toAnsi()).matches(".*(^|;)7(;|$).*");
        assertThat(accented.style(Style.NORMAL.withHeading(3)).toAnsi())
                .isEqualTo(plain.style(Style.NORMAL.withHeading(3)).toAnsi());
    }
}
