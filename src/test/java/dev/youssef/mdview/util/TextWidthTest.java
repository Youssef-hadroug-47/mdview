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
}
