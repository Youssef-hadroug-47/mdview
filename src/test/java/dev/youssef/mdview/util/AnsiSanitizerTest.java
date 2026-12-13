package dev.youssef.mdview.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AnsiSanitizerTest {
    @Test
    void stripsEscapeAndControlCharacters() {
        String cleaned = AnsiSanitizer.sanitize("a\u001b[31mb\u0007c\u009bd");

        assertThat(cleaned).isEqualTo("abcd");
    }

    @Test
    void keepsNewlineAndTab() {
        assertThat(AnsiSanitizer.sanitize("a\nb\tc")).isEqualTo("a\nb\tc");
    }

    @Test
    void stripsBidiControls() {
        assertThat(AnsiSanitizer.sanitize("a\u202eb")).isEqualTo("ab");
    }

    @Test
    void widthsHandleCombiningAndCjk() {
        assertThat(TextWidth.of("abc")).isEqualTo(3);
        assertThat(TextWidth.of("你")).isEqualTo(2);
        assertThat(TextWidth.of("e\u0301")).isEqualTo(1);
        assertThat(TextWidth.of("🚀")).isEqualTo(2);
    }
}
