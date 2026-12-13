package dev.youssef.mdview.input;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ClipboardSupport {
    public enum Osc52 {
        SUPPORTED,
        UNSUPPORTED,
        UNKNOWN
    }

    public record Helper(String name, List<String> command) {
        public Helper {
            command = List.copyOf(command);
        }
    }

    public record Detection(Osc52 osc52, String reason, List<Helper> helpers) {
        public Detection {
            helpers = List.copyOf(helpers);
        }

        public boolean nativeAvailable() {
            return !helpers.isEmpty();
        }

        public boolean canCopy() {
            return nativeAvailable() || osc52 != Osc52.UNSUPPORTED;
        }

        public String note() {
            if (nativeAvailable() || osc52 == Osc52.SUPPORTED) {
                return "";
            }
            if (osc52 == Osc52.UNKNOWN) {
                return "clipboard: OSC 52 unverified; install wl-copy or xclip for reliable copy";
            }
            return "clipboard unavailable: install wl-copy or xclip";
        }

        public String shortNote() {
            if (nativeAvailable() || osc52 == Osc52.SUPPORTED) {
                return "";
            }
            return osc52 == Osc52.UNKNOWN ? "clipboard unverified" : "clipboard unavailable";
        }
    }

    private ClipboardSupport() {}

    public static Detection detect() {
        return detect(System.getenv(), commandsOnPath(), System.getProperty("os.name", ""));
    }

    static Detection detect(Map<String, String> environment, Set<String> commands, String osName) {
        List<Helper> helpers = new ArrayList<>();
        boolean wayland = present(environment, "WAYLAND_DISPLAY")
                || "wayland".equalsIgnoreCase(environment.get("XDG_SESSION_TYPE"));
        boolean x11 = present(environment, "DISPLAY")
                || "x11".equalsIgnoreCase(environment.get("XDG_SESSION_TYPE"));
        if (wayland && commands.contains("wl-copy")) {
            helpers.add(new Helper("wl-copy", List.of("wl-copy")));
        }
        if (x11 && commands.contains("xclip")) {
            helpers.add(new Helper("xclip", List.of("xclip", "-selection", "clipboard", "-in")));
        }
        if (x11 && commands.contains("xsel")) {
            helpers.add(new Helper("xsel", List.of("xsel", "--clipboard", "--input")));
        }
        if (osName.toLowerCase(Locale.ROOT).contains("mac") && commands.contains("pbcopy")) {
            helpers.add(new Helper("pbcopy", List.of("pbcopy")));
        }
        if ((present(environment, "WSL_DISTRO_NAME") || present(environment, "WSL_INTEROP"))
                && commands.contains("clip.exe")) {
            helpers.add(new Helper("clip.exe", List.of("clip.exe")));
        }

        Osc52 osc52 = osc52(environment);
        return new Detection(osc52, osc52Reason(environment), helpers);
    }

    private static Osc52 osc52(Map<String, String> environment) {
        String term = lower(environment.get("TERM"));
        String program = lower(environment.get("TERM_PROGRAM"));
        if (term.equals("dumb") || term.equals("linux") || program.equals("apple_terminal")) {
            return Osc52.UNSUPPORTED;
        }
        if (present(environment, "VTE_VERSION")) {
            return Osc52.UNSUPPORTED;
        }
        if (program.contains("wezterm") || present(environment, "WEZTERM_EXECUTABLE")
                || term.equals("xterm-kitty") || present(environment, "KITTY_WINDOW_ID")
                || program.contains("iterm")) {
            return Osc52.SUPPORTED;
        }
        if (term.startsWith("screen") || term.startsWith("tmux")) {
            return present(environment, "TMUX") ? Osc52.UNKNOWN : Osc52.UNSUPPORTED;
        }
        return Osc52.UNKNOWN;
    }

    private static String osc52Reason(Map<String, String> environment) {
        String term = lower(environment.get("TERM"));
        String program = lower(environment.get("TERM_PROGRAM"));
        if (term.equals("linux")) {
            return "linux console has no OSC 52 clipboard";
        }
        if (term.equals("dumb")) {
            return "dumb terminal has no OSC 52 clipboard";
        }
        if (program.equals("apple_terminal")) {
            return "Apple Terminal does not support OSC 52";
        }
        if (present(environment, "VTE_VERSION")) {
            return "VTE terminals such as GNOME Terminal do not support OSC 52";
        }
        if (program.contains("wezterm") || present(environment, "WEZTERM_EXECUTABLE")) {
            return "WezTerm supports OSC 52";
        }
        if (term.equals("xterm-kitty") || present(environment, "KITTY_WINDOW_ID")) {
            return "kitty supports OSC 52";
        }
        if (program.contains("iterm")) {
            return "iTerm2 supports OSC 52";
        }
        if (term.startsWith("screen") || term.startsWith("tmux")) {
            return present(environment, "TMUX")
                    ? "tmux OSC 52 requires set-clipboard on and passthrough"
                    : "screen has no OSC 52 clipboard";
        }
        return "terminal OSC 52 support is unverified";
    }

    private static Set<String> commandsOnPath() {
        Set<String> commands = new HashSet<>();
        String path = System.getenv("PATH");
        if (path == null) {
            return commands;
        }
        for (String entry : path.split(File.pathSeparator)) {
            if (entry.isBlank()) {
                continue;
            }
            Path directory = Path.of(entry);
            for (String name : List.of("wl-copy", "xclip", "xsel", "pbcopy", "clip.exe")) {
                if (Files.isExecutable(directory.resolve(name))) {
                    commands.add(name);
                }
            }
        }
        return commands;
    }

    private static boolean present(Map<String, String> environment, String key) {
        String value = environment.get(key);
        return value != null && !value.isBlank();
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
