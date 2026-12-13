package dev.youssef.mdview.cli;

import dev.youssef.mdview.config.ViewerConfig;
import dev.youssef.mdview.input.ClipboardSupport;
import dev.youssef.mdview.render.Osc66Support;
import dev.youssef.mdview.render.Osc8Support;
import dev.youssef.mdview.render.Theme;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.InfoCmp.Capability;

public final class CapabilityReport {
    private CapabilityReport() {}

    public static int run(boolean clipboardTest) {
        System.out.println("mdview doctor");
        System.out.println("  version: " + version());
        System.out.println("  java: " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")");
        System.out.println("  os: " + System.getProperty("os.name") + " " + System.getProperty("os.version"));
        System.out.println();
        System.out.println("environment");
        printEnv("TERM");
        printEnv("COLORTERM");
        printEnv("TERM_PROGRAM");
        printEnv("KITTY_WINDOW_ID");
        printEnv("WEZTERM_EXECUTABLE");
        printEnv("TMUX");
        printEnv("SSH_TTY");
        printEnv("WAYLAND_DISPLAY");
        printEnv("DISPLAY");
        System.out.println();

        Terminal terminal = null;
        try {
            terminal = TerminalBuilder.builder()
                    .name("mdview-doctor")
                    .system(true)
                    .build();
            System.out.println("terminal");
            System.out.println("  name: " + terminal.getName());
            System.out.println("  type: " + terminal.getType());
            System.out.println("  provider: " + terminal.getClass().getName());
            System.out.println("  size: " + terminal.getSize().getColumns() + "x" + terminal.getSize().getRows());
            Integer colors = terminal.getNumericCapability(Capability.max_colors);
            System.out.println("  colors: " + (colors == null ? "unknown" : colors));
            System.out.println("  ansi: " + (colors != null && colors >= 8 ? "yes" : "no/unknown"));
            System.out.println("  mouse tracking: " + (terminal.hasMouseSupport() ? "supported" : "not supported"));
            System.out.println("  mouse sequence: "
                    + (terminal.getStringCapability(Capability.key_mouse) != null ? "available" : "unknown"));
        } catch (IOException e) {
            System.out.println("terminal: unavailable (" + e.getMessage() + ")");
        } finally {
            if (terminal != null) {
                try {
                    terminal.close();
                } catch (IOException ignored) {
                }
            }
        }

        System.out.println();
        System.out.println("config");
        Path configPath = ViewerConfig.defaultPath();
        System.out.println("  path: " + configPath);
        System.out.println("  file: " + (Files.isRegularFile(configPath) ? "present" : "absent"));
        try {
            ViewerConfig.LoadResult loaded = ViewerConfig.loadDetailed(configPath);
            System.out.println("  theme: " + (loaded.config().theme() == null ? "auto" : loaded.config().theme()));
            for (String warning : loaded.warnings()) {
                System.out.println("  warning: " + warning);
            }
        } catch (IOException e) {
            System.out.println("  error: " + e.getMessage());
        }

        System.out.println();
        System.out.println("theme");
        System.out.println("  auto palette: " + Theme.Palette.AUTO.resolve().name().toLowerCase());
        System.out.println("  modes: auto, dark, light, mono");

        System.out.println();
        ClipboardSupport.Detection clipboard = ClipboardSupport.detect();
        System.out.println("clipboard");
        System.out.println("  osc52: " + clipboard.osc52().name().toLowerCase());
        System.out.println("  reason: " + clipboard.reason());
        System.out.println("  native helpers: " + helperNames(clipboard));
        System.out.println("  method: " + clipboardMethod(clipboard));
        System.out.println("  note: " + clipboardNote(clipboard));

        Osc66Support.Detection osc66 = Osc66Support.detect();
        System.out.println();
        System.out.println("text sizing");
        System.out.println("  osc66: " + (osc66.enabled() ? "auto-on" : "auto-off"));
        System.out.println("  confidence: " + osc66.confidence().name().toLowerCase());
        System.out.println("  reason: " + osc66.reason());

        Osc8Support.Detection osc8 = Osc8Support.detect();
        System.out.println();
        System.out.println("hyperlinks");
        System.out.println("  osc8: " + (osc8.enabled() ? "auto-on" : "auto-off"));
        System.out.println("  confidence: " + osc8.confidence().name().toLowerCase());
        System.out.println("  reason: " + osc8.reason());

        if (clipboardTest) {
            String probe = "mdview clipboard probe\n";
            String encoded = Base64.getEncoder().encodeToString(probe.getBytes(StandardCharsets.UTF_8));
            System.out.println();
            System.out.println("osc52 probe length: " + encoded.length());
            System.out.print("\033]52;c;" + encoded + "\007");
            System.out.flush();
        }
        return 0;
    }

    private static void printEnv(String name) {
        String value = System.getenv(name);
        if (value != null && !value.isBlank()) {
            System.out.println("  " + name + "=" + value);
        }
    }

    private static String helperNames(ClipboardSupport.Detection detection) {
        if (detection.helpers().isEmpty()) {
            return "none";
        }
        StringBuilder found = new StringBuilder();
        for (ClipboardSupport.Helper helper : detection.helpers()) {
            if (found.length() > 0) {
                found.append(", ");
            }
            found.append(helper.name());
        }
        return found.toString();
    }

    private static String clipboardMethod(ClipboardSupport.Detection detection) {
        if (detection.nativeAvailable()) {
            return "native helper";
        }
        return switch (detection.osc52()) {
            case SUPPORTED -> "OSC 52";
            case UNKNOWN -> "OSC 52 (unverified)";
            case UNSUPPORTED -> "unavailable";
        };
    }

    private static String clipboardNote(ClipboardSupport.Detection detection) {
        if (detection.nativeAvailable()) {
            return "native helper selected; OSC 52 fallback is not used";
        }
        if (detection.osc52() == ClipboardSupport.Osc52.SUPPORTED) {
            return "OSC 52 supported; kitty may ask permission";
        }
        return detection.note();
    }

    private static String version() {
        String implementation = CapabilityReport.class.getPackage().getImplementationVersion();
        return implementation == null ? "0.1.0-SNAPSHOT" : implementation;
    }
}
