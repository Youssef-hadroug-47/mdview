package dev.youssef.mdview.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class Osc66SupportTest {
    @Test
    void enablesKittyWindow() {
        assertThat(Osc66Support.detect(Map.of("TERM", "xterm-256color", "KITTY_WINDOW_ID", "1")).enabled())
                .isTrue();
    }

    @Test
    void enablesKittyTerm() {
        assertThat(Osc66Support.detect(Map.of("TERM", "xterm-kitty")).enabled()).isTrue();
    }

    @Test
    void disablesLinuxConsole() {
        Osc66Support.Detection result = Osc66Support.detect(Map.of("TERM", "linux"));
        assertThat(result.enabled()).isFalse();
        assertThat(result.confidence()).isEqualTo(Osc66Support.Confidence.UNSUPPORTED);
    }

    @Test
    void disablesFootScaleSupport() {
        Osc66Support.Detection result = Osc66Support.detect(Map.of("TERM", "foot"));
        assertThat(result.enabled()).isFalse();
    }

    @Test
    void disablesUnknownTerminal() {
        assertThat(Osc66Support.detect(Map.of("TERM", "xterm-256color")).enabled()).isFalse();
    }

    @Test
    void disablesKittyInsideTmux() {
        Osc66Support.Detection result = Osc66Support.detect(
                Map.of("TERM", "tmux-256color", "TMUX", "/tmp/tmux-1000/default,1,0", "KITTY_WINDOW_ID", "1"));

        assertThat(result.enabled()).isFalse();
        assertThat(result.reason()).contains("tmux");
    }

    @Test
    void disablesKittyInsideScreen() {
        Osc66Support.Detection result = Osc66Support.detect(
                Map.of("TERM", "screen-256color", "STY", "1234.pts-0.host", "KITTY_WINDOW_ID", "1"));

        assertThat(result.enabled()).isFalse();
        assertThat(result.reason()).contains("screen");
    }

    @Test
    void disablesKittyLeakIntoNeovimTerminal() {
        Osc66Support.Detection result = Osc66Support.detect(Map.of(
                "TERM", "xterm-256color", "KITTY_WINDOW_ID", "3", "NVIM", "/run/user/1000/nvim.1.0"));

        assertThat(result.enabled()).isFalse();
        assertThat(result.reason()).contains("Neovim");
    }

    @Test
    void disablesKittyLeakIntoVteTerminal() {
        Osc66Support.Detection result = Osc66Support.detect(Map.of(
                "TERM", "xterm-256color", "KITTY_WINDOW_ID", "3", "VTE_VERSION", "7600"));

        assertThat(result.enabled()).isFalse();
        assertThat(result.reason()).contains("VTE");
    }
}
