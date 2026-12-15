package dev.youssef.mdview.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextWidthTest {
    @Test
    void countsEmojiGraphemeClustersAsTwoColumns() {
        assertThat(TextWidth.of("\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66")).isEqualTo(2);
        assertThat(TextWidth.of("\uD83C\uDDFA\uD83C\uDDF8")).isEqualTo(2);
        assertThat(TextWidth.of("\uD83D\uDC4D\uD83C\uDFFD")).isEqualTo(2);
    }

    @Test
    void keepsCombiningMarksOnTheirBaseCharacter() {
        assertThat(TextWidth.of("e\u0301")).isEqualTo(1);
    }

    @Test
    void truncatesWithoutSplittingGraphemeClusters() {
        String family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66";

        assertThat(TextWidth.truncate("a" + family + "b", 3)).isEqualTo("a" + family);
        assertThat(TextWidth.truncate(family, 1)).isEmpty();
    }

    @Test
    void countsEmojiPresentationSymbolsAsTwoColumns() {
        assertThat(TextWidth.of("✅")).isEqualTo(2);
        assertThat(TextWidth.of("⭐")).isEqualTo(2);
        assertThat(TextWidth.of("⚡")).isEqualTo(2);
        assertThat(TextWidth.of("❌")).isEqualTo(2);
        assertThat(TextWidth.of("⌛")).isEqualTo(2);
    }

    @Test
    void followsVariationSelectors() {
        assertThat(TextWidth.of("❤")).isEqualTo(1);
        assertThat(TextWidth.of("❤\uFE0F")).isEqualTo(2);
        assertThat(TextWidth.of("⚠\uFE0F")).isEqualTo(2);
        assertThat(TextWidth.of("☔\uFE0E")).isEqualTo(1);
        assertThat(TextWidth.of("1\uFE0F\u20E3")).isEqualTo(2);
    }

    @Test
    void keepsTextSymbolsAndBoxDrawingNarrow() {
        assertThat(TextWidth.of("─│╭┼")).isEqualTo(4);
        assertThat(TextWidth.of("•→✓★")).isEqualTo(4);
        assertThat(TextWidth.of("\uD83C\uDF21")).isEqualTo(1); // thermometer, text presentation
    }

    @Test
    void countsCjkAndFullwidthAsTwoColumns() {
        assertThat(TextWidth.of("日本語")).isEqualTo(6);
        assertThat(TextWidth.of("한국")).isEqualTo(4);
        assertThat(TextWidth.of("ＡＢ")).isEqualTo(4);
        assertThat(TextWidth.of("\u1100\u1161\u11A8")).isEqualTo(2); // conjoining jamo syllable
    }
}
