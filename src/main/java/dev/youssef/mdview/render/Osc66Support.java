package dev.youssef.mdview.render;

import java.util.Locale;
import java.util.Map;

public final class Osc66Support {
    public enum Confidence {
        SUPPORTED,
        UNSUPPORTED,
        UNKNOWN
    }

    public record Detection(boolean enabled, Confidence confidence, String reason) {}

    private Osc66Support() {}

    public static Detection detect() {
        return detect(System.getenv());
    }

    public static Detection detect(Map<String, String> environment) {
        String term = value(environment, "TERM");
        String program = value(environment, "TERM_PROGRAM");

        // tmux and GNU screen drop unknown OSC sequences, and OSC 66 carries the heading text
        // inside the escape, so headings would vanish. KITTY_WINDOW_ID and TERM_PROGRAM leak
        // into multiplexer panes from the outer terminal, so check this first.
        if (!value(environment, "TMUX").isEmpty() || term.startsWith("tmux")) {
            return unsupported("tmux does not pass OSC 66 text sizing through");
        }
        if (!value(environment, "STY").isEmpty() || term.startsWith("screen")) {
            return unsupported("GNU screen does not pass OSC 66 text sizing through");
        }
        // Same leak for terminals started from inside kitty: nvim's :terminal, vim's :terminal,
        // gnome-terminal and other VTE terminals, etc. They inherit KITTY_WINDOW_ID but drop
        // OSC 66 (and the heading text inside it), so they must win over the kitty check.
        String nested = nestedEmulator(environment, program);
        if (nested != null) {
            return unsupported(nested + " does not support OSC 66 text sizing");
        }
        if (!value(environment, "KITTY_WINDOW_ID").isEmpty()) {
            return supported("kitty environment");
        }
        if (term.startsWith("xterm-kitty") || term.startsWith("kitty")) {
            return supported("TERM=" + term);
        }
        if (program.equals("ghostty")) {
            return supported("TERM_PROGRAM=ghostty");
        }
        if (term.startsWith("foot")) {
            return unsupported("foot supports OSC 66 width only, not scale");
        }
        if (term.equals("dumb")
                || term.equals("linux")
                || term.equals("vt100")
                || term.equals("vt220")
                || term.equals("ansi")
                || term.equals("cons25")) {
            return unsupported("TERM=" + term + " does not support OSC 66 scale");
        }
        return unsupported("OSC 66 scale support is not advertised");
    }

    private static String nestedEmulator(Map<String, String> environment, String program) {
        if (!value(environment, "NVIM").isEmpty() || !value(environment, "NVIM_LISTEN_ADDRESS").isEmpty()) {
            return "Neovim :terminal";
        }
        if (!value(environment, "VIM_TERMINAL").isEmpty()) {
            return "Vim :terminal";
        }
        if (!value(environment, "VTE_VERSION").isEmpty()) {
            return "VTE terminal (gnome-terminal and similar)";
        }
        if (!value(environment, "KONSOLE_VERSION").isEmpty()) {
            return "Konsole";
        }
        if (!value(environment, "WEZTERM_EXECUTABLE").isEmpty()) {
            return "WezTerm";
        }
        if (!value(environment, "ALACRITTY_WINDOW_ID").isEmpty()) {
            return "Alacritty";
        }
        if (!program.isEmpty() && !program.equals("kitty") && !program.equals("ghostty")) {
            return "TERM_PROGRAM=" + program;
        }
        return null;
    }

    private static Detection supported(String reason) {
        return new Detection(true, Confidence.SUPPORTED, reason);
    }

    private static Detection unsupported(String reason) {
        return new Detection(false, Confidence.UNSUPPORTED, reason);
    }

    private static String value(Map<String, String> environment, String key) {
        String value = environment.get(key);
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
