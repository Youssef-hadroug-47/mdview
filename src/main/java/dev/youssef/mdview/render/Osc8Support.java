package dev.youssef.mdview.render;

import java.util.Locale;
import java.util.Map;

public final class Osc8Support {
    public enum Confidence {
        SUPPORTED,
        UNSUPPORTED,
        UNKNOWN
    }

    public record Detection(boolean enabled, Confidence confidence, String reason) {}

    private Osc8Support() {}

    public static Detection detect() {
        return detect(System.getenv());
    }

    public static Detection detect(Map<String, String> environment) {
        String term = value(environment, "TERM");
        String program = value(environment, "TERM_PROGRAM");
        String emulator = value(environment, "TERMINAL_EMULATOR");

        if (!value(environment, "KITTY_WINDOW_ID").isEmpty()) {
            return supported("kitty environment");
        }
        if (!value(environment, "WEZTERM_EXECUTABLE").isEmpty() || program.contains("wezterm")) {
            return supported("WezTerm environment");
        }
        if (!value(environment, "WT_SESSION").isEmpty()) {
            return supported("Windows Terminal environment");
        }
        if (!value(environment, "ITERM_SESSION_ID").isEmpty() || program.equals("iterm.app")) {
            return supported("iTerm2 environment");
        }
        if (program.equals("apple_terminal")) {
            return unsupported("Apple Terminal does not support OSC 8");
        }
        if (program.equals("vscode")
                || program.equals("hyper")
                || program.equals("warpterminal")
                || program.equals("tabby")
                || program.equals("ghostty")
                || program.equals("mintty")) {
            return supported("TERM_PROGRAM=" + program);
        }
        if (emulator.contains("jetbrains") || emulator.contains("jediterm")) {
            return supported("JetBrains terminal environment");
        }

        String vte = value(environment, "VTE_VERSION");
        if (!vte.isEmpty()) {
            try {
                int version = Integer.parseInt(vte);
                return version >= 5000
                        ? supported("VTE " + vte + " supports OSC 8")
                        : unsupported("VTE " + vte + " predates OSC 8 support");
            } catch (NumberFormatException e) {
                return unknown("unrecognized VTE_VERSION=" + vte);
            }
        }
        if (!value(environment, "KONSOLE_VERSION").isEmpty()) {
            return supported("Konsole environment");
        }

        if (term.equals("dumb")
                || term.equals("linux")
                || term.equals("vt100")
                || term.equals("vt220")
                || term.equals("ansi")
                || term.equals("cons25")) {
            return unsupported("TERM=" + term + " does not support OSC 8");
        }
        if (term.startsWith("screen") || term.startsWith("tmux")) {
            return value(environment, "TMUX").isEmpty()
                    ? unsupported("GNU screen does not advertise OSC 8")
                    : unknown("tmux; OSC 8 passthrough depends on terminal and tmux config");
        }
        if (term.startsWith("xterm-kitty")
                || term.startsWith("kitty")
                || term.startsWith("wezterm")
                || term.startsWith("foot")
                || term.startsWith("alacritty")
                || term.startsWith("ghostty")
                || term.startsWith("mintty")
                || term.startsWith("contour")
                || term.startsWith("konsole")
                || term.startsWith("rio")) {
            return supported("TERM=" + term);
        }
        if (term.startsWith("xterm")) {
            return supported("TERM=" + term);
        }
        return unknown("unknown terminal; OSC 8 enabled by default");
    }

    private static Detection supported(String reason) {
        return new Detection(true, Confidence.SUPPORTED, reason);
    }

    private static Detection unsupported(String reason) {
        return new Detection(false, Confidence.UNSUPPORTED, reason);
    }

    private static Detection unknown(String reason) {
        return new Detection(true, Confidence.UNKNOWN, reason);
    }

    private static String value(Map<String, String> environment, String key) {
        String value = environment.get(key);
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
