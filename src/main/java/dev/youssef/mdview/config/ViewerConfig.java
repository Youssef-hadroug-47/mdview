package dev.youssef.mdview.config;

import dev.youssef.mdview.markdown.TableStyle;
import dev.youssef.mdview.render.Theme;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

public record ViewerConfig(
        String zoom,
        Boolean wrap,
        Boolean mouse,
        Boolean altScreen,
        Boolean color,
        Boolean osc8,
        Boolean osc66,
        String theme,
        String tableStyle,
        Boolean fade,
        String background,
        Boolean watch) {
    public record LoadResult(ViewerConfig config, List<String> warnings) {
        public LoadResult {
            warnings = List.copyOf(warnings);
        }
    }

    private static final ViewerConfig EMPTY =
            new ViewerConfig(null, null, null, null, null, null, null, null, null, null, null, null);
    private static final LoadResult EMPTY_RESULT = new LoadResult(EMPTY, List.of());
    private static final Set<String> KEYS = Set.of(
            "zoom",
            "wrap",
            "mouse",
            "alt-screen",
            "color",
            "osc8",
            "osc66",
            "theme",
            "table-style",
            "fade",
            "background",
            "watch");

    public static ViewerConfig empty() {
        return EMPTY;
    }

    public static LoadResult emptyResult() {
        return EMPTY_RESULT;
    }

    public static Path defaultPath() {
        String xdg = System.getenv("XDG_CONFIG_HOME");
        Path base = xdg != null && !xdg.isBlank()
                ? Path.of(xdg)
                : Path.of(System.getProperty("user.home", "."), ".config");
        return base.resolve("mdview").resolve("config.properties");
    }

    public static ViewerConfig load(Path path) throws IOException {
        return loadDetailed(path).config();
    }

    public static LoadResult loadDetailed(Path path) throws IOException {
        if (path == null || !Files.isRegularFile(path)) {
            return EMPTY_RESULT;
        }
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        List<String> warnings = new ArrayList<>();
        for (String property : properties.stringPropertyNames()) {
            String key = property.strip();
            if (!KEYS.contains(key)) {
                warnings.add("unknown key: " + printable(key));
            }
        }
        ViewerConfig config = new ViewerConfig(
                zoom(properties.getProperty("zoom"), warnings),
                bool("wrap", properties.getProperty("wrap"), warnings),
                bool("mouse", properties.getProperty("mouse"), warnings),
                bool("alt-screen", properties.getProperty("alt-screen"), warnings),
                bool("color", properties.getProperty("color"), warnings),
                bool("osc8", properties.getProperty("osc8"), warnings),
                bool("osc66", properties.getProperty("osc66"), warnings),
                theme(properties.getProperty("theme"), warnings),
                tableStyle(properties.getProperty("table-style"), warnings),
                bool("fade", properties.getProperty("fade"), warnings),
                background(properties.getProperty("background"), warnings),
                bool("watch", properties.getProperty("watch"), warnings));
        Collections.sort(warnings);
        return new LoadResult(config, warnings);
    }

    private static String zoom(String value, List<String> warnings) {
        if (value == null) {
            return null;
        }
        String normalized = value.strip().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "narrow", "normal", "wide", "full" -> normalized;
            default -> {
                warnings.add("invalid value for zoom: " + printable(value));
                yield null;
            }
        };
    }

    private static String theme(String value, List<String> warnings) {
        if (value == null) {
            return null;
        }
        String normalized = value.strip().toLowerCase(Locale.ROOT);
        String theme = normalized.isEmpty() ? null : themeName(normalized);
        if (theme == null) {
            warnings.add("invalid value for theme: " + printable(value));
        }
        return theme;
    }

    private static String tableStyle(String value, List<String> warnings) {
        if (value == null) {
            return null;
        }
        TableStyle style = TableStyle.parse(value);
        if (style == null) {
            warnings.add("invalid value for table-style: " + printable(value)
                    + " (choose from " + TableStyle.names() + ")");
            return null;
        }
        return style.id();
    }

    private static String themeName(String value) {
        return Theme.Palette.parse(value) == null ? null : value;
    }

    private static Boolean bool(String key, String value, List<String> warnings) {
        if (value == null) {
            return null;
        }
        return switch (value.strip().toLowerCase(Locale.ROOT)) {
            case "true", "yes", "on", "1" -> true;
            case "false", "no", "off", "0" -> false;
            default -> {
                warnings.add("invalid value for " + key + ": " + printable(value));
                yield null;
            }
        };
    }

    private static String background(String value, List<String> warnings) {
        if (value == null) {
            return null;
        }
        String normalized = value.strip().toLowerCase(Locale.ROOT);
        if (dev.youssef.mdview.render.FadeEffect.parseColor(normalized) == null && !normalized.equals("auto")) {
            warnings.add("invalid value for background: " + printable(value));
            return null;
        }
        return normalized;
    }

    private static String printable(String value) {
        String stripped = value.strip();
        return stripped.isEmpty() ? "<empty>" : stripped;
    }
}
