package dev.youssef.mdview.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class Osc8SupportTest {
    @Test
    void enablesKitty() {
        assertThat(Osc8Support.detect(Map.of("TERM", "xterm-kitty", "KITTY_WINDOW_ID", "1")).enabled())
                .isTrue();
    }

    @Test
    void enablesWezTerm() {
        assertThat(Osc8Support.detect(Map.of("TERM", "xterm-256color", "TERM_PROGRAM", "WezTerm")).enabled())
                .isTrue();
    }

    @Test
    void disablesLinuxConsole() {
        Osc8Support.Detection result = Osc8Support.detect(Map.of("TERM", "linux"));
        assertThat(result.enabled()).isFalse();
        assertThat(result.confidence()).isEqualTo(Osc8Support.Confidence.UNSUPPORTED);
    }

    @Test
    void disablesAppleTerminal() {
        assertThat(Osc8Support.detect(Map.of("TERM", "xterm-256color", "TERM_PROGRAM", "Apple_Terminal")).enabled())
                .isFalse();
    }

    @Test
    void checksVteVersion() {
        assertThat(Osc8Support.detect(Map.of("TERM", "xterm-256color", "VTE_VERSION", "5000")).enabled())
                .isTrue();
        assertThat(Osc8Support.detect(Map.of("TERM", "xterm-256color", "VTE_VERSION", "4900")).enabled())
                .isFalse();
    }

    @Test
    void keepsUnknownTerminalsEnabled() {
        Osc8Support.Detection result = Osc8Support.detect(Map.of("TERM", "st-256color"));
        assertThat(result.enabled()).isTrue();
        assertThat(result.confidence()).isEqualTo(Osc8Support.Confidence.UNKNOWN);
    }

    @Test
    void disablesBareScreen() {
        assertThat(Osc8Support.detect(Map.of("TERM", "screen-256color")).enabled()).isFalse();
    }

    @Test
    void keepsTmuxEnabledButUnknown() {
        Osc8Support.Detection result =
                Osc8Support.detect(Map.of("TERM", "screen-256color", "TMUX", "/tmp/tmux-1000/default,1,0"));
        assertThat(result.enabled()).isTrue();
        assertThat(result.confidence()).isEqualTo(Osc8Support.Confidence.UNKNOWN);
    }
}
