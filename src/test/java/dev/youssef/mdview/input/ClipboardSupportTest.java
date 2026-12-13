package dev.youssef.mdview.input;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ClipboardSupportTest {
    @Test
    void detectsKittyOsc52() {
        ClipboardSupport.Detection result =
                ClipboardSupport.detect(Map.of("TERM", "xterm-kitty", "KITTY_WINDOW_ID", "1"), Set.of(), "Linux");

        assertThat(result.osc52()).isEqualTo(ClipboardSupport.Osc52.SUPPORTED);
        assertThat(result.note()).isEmpty();
    }

    @Test
    void marksVteOsc52Unsupported() {
        ClipboardSupport.Detection result =
                ClipboardSupport.detect(Map.of("TERM", "xterm-256color", "VTE_VERSION", "5000"), Set.of(), "Linux");

        assertThat(result.osc52()).isEqualTo(ClipboardSupport.Osc52.UNSUPPORTED);
        assertThat(result.note()).contains("wl-copy").contains("xclip");
    }

    @Test
    void treatsUnknownTerminalAsUnverified() {
        ClipboardSupport.Detection result =
                ClipboardSupport.detect(Map.of("TERM", "xterm-256color"), Set.of(), "Linux");

        assertThat(result.osc52()).isEqualTo(ClipboardSupport.Osc52.UNKNOWN);
        assertThat(result.note()).contains("unverified");
    }

    @Test
    void prefersNativeClipboardHelpers() {
        ClipboardSupport.Detection result = ClipboardSupport.detect(
                Map.of("TERM", "xterm-256color", "DISPLAY", ":0", "WAYLAND_DISPLAY", "wayland-0"),
                Set.of("wl-copy", "xclip"),
                "Linux");

        assertThat(result.nativeAvailable()).isTrue();
        assertThat(result.helpers()).extracting(ClipboardSupport.Helper::name).containsExactly("wl-copy", "xclip");
        assertThat(result.note()).isEmpty();
    }

    @Test
    void usesPlatformSpecificHelpers() {
        ClipboardSupport.Detection mac =
                ClipboardSupport.detect(Map.of("TERM", "xterm-256color"), Set.of("pbcopy"), "Mac OS X");
        ClipboardSupport.Detection wsl = ClipboardSupport.detect(
                Map.of("TERM", "xterm-256color", "WSL_DISTRO_NAME", "Ubuntu"), Set.of("clip.exe"), "Linux");

        assertThat(mac.helpers()).extracting(ClipboardSupport.Helper::name).containsExactly("pbcopy");
        assertThat(wsl.helpers()).extracting(ClipboardSupport.Helper::name).containsExactly("clip.exe");
    }

    @Test
    void distinguishesScreenAndTmux() {
        ClipboardSupport.Detection screen = ClipboardSupport.detect(Map.of("TERM", "screen-256color"), Set.of(), "Linux");
        ClipboardSupport.Detection tmux = ClipboardSupport.detect(
                Map.of("TERM", "screen-256color", "TMUX", "/tmp/tmux,1,0"), Set.of(), "Linux");

        assertThat(screen.osc52()).isEqualTo(ClipboardSupport.Osc52.UNSUPPORTED);
        assertThat(tmux.osc52()).isEqualTo(ClipboardSupport.Osc52.UNKNOWN);
    }
}
