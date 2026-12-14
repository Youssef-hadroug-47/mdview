package dev.youssef.mdview.cli;

import dev.youssef.mdview.app.Tty;
import dev.youssef.mdview.app.ViewerApp;
import dev.youssef.mdview.config.ViewerConfig;
import dev.youssef.mdview.doc.MarkdownDocument;
import dev.youssef.mdview.markdown.MarkdownService;
import dev.youssef.mdview.markdown.TableStyle;
import dev.youssef.mdview.render.Osc8Support;
import dev.youssef.mdview.render.Osc66Support;
import dev.youssef.mdview.render.Theme;
import dev.youssef.mdview.render.DumpPrinter;
import dev.youssef.mdview.render.FadeEffect;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;
import picocli.CommandLine.Model.CommandSpec;

@Command(
        name = "mdview",
        mixinStandardHelpOptions = true,
        version = "mdview 0.1.0-SNAPSHOT",
        description = "Interactive terminal viewer for Markdown files.",
        footer = {
            "Run 'mdview --doctor' to inspect terminal capabilities.",
            "",
            "Config file: $XDG_CONFIG_HOME/mdview/config.properties",
            "Keys: zoom, wrap, mouse, alt-screen, color, osc8, osc66, theme, table-style, fade, background, watch",
            "Format: key=value, one per line; CLI options override config values."
        })
public final class ViewerCommand implements Callable<Integer> {
    @Spec
    private CommandSpec spec;

    @Parameters(index = "0", arity = "0..1", paramLabel = "FILE", description = "Markdown file, or - for stdin.")
    private String file;

    @Option(names = {"-d", "--dump"}, description = "Render plain text to stdout and exit.")
    private boolean dump;

    @Option(names = "--doctor", description = "Print terminal capabilities and exit.")
    private boolean doctor;

    @Option(names = "--clipboard-test", description = "With --doctor, emit an OSC 52 clipboard probe.")
    private boolean clipboardTest;

    @Option(names = {"-w", "--width"}, defaultValue = "0", paramLabel = "COLS", description = "Dump width; 0 means no wrapping.")
    private int width;

    @Option(
            names = {"-z", "--zoom"},
            paramLabel = "PRESET",
            description = "Reading width: narrow, normal, wide, full.")
    private String zoom;

    @Option(names = "--wrap", negatable = true, description = "Soft-wrap long lines.")
    private Boolean wrap;

    @Option(
            names = "--mouse",
            negatable = true,
            description = "Capture mouse for app scroll/selection; off leaves wheel/selection to the terminal.")
    private Boolean mouse;

    @Option(names = "--alt-screen", negatable = true, description = "Use the alternate screen.")
    private Boolean altScreen;

    @Option(names = "--color", negatable = true, description = "Use terminal colors.")
    private Boolean color;

    @Option(names = "--osc8", negatable = true, description = "Render links with OSC 8 hyperlinks (auto-detected; --no-osc8 disables).")
    private Boolean osc8;

    @Option(names = "--osc66", negatable = true, description = "Render headings with OSC 66 text sizing (auto-detected; --no-osc66 disables).")
    private Boolean osc66;

    @Option(names = "--theme", paramLabel = "THEME", description = "Color palette: auto, dark, light, mono.")
    private String theme;

    @Option(
            names = "--table-style",
            paramLabel = "STYLE",
            description = "Table border style: rounded, sharp, heavy, double, heavy-head, minimal, markdown, ascii.")
    private String tableStyle;

    @Option(names = "--preview-table-styles", description = "Print a sample table in every table style and exit.")
    private boolean previewTableStyles;

    @Option(
            names = "--fade",
            negatable = true,
            description = "Enable the launch fade-in effect (disabled by default).")
    private Boolean fade;

    @Option(
            names = "--background",
            paramLabel = "COLOR",
            description = "Fade-in background color used with --fade: auto, a named color, or #RRGGBB.")
    private String background;

    @Option(
            names = "--watch",
            negatable = true,
            description = "Reload automatically when the file changes (default: on; r reloads manually).")
    private Boolean watch;

    @Option(
            names = "--config",
            paramLabel = "PATH",
            description = "Config file (default: $XDG_CONFIG_HOME/mdview/config.properties).")
    private Path config;

    @Option(names = "--debug-input", paramLabel = "PATH", description = "Append decoded input events to a file.")
    private Path debugInput;

    @Override
    public Integer call() {
        if (doctor) {
            return CapabilityReport.run(clipboardTest);
        }

        try {
            ViewerConfig.LoadResult loadedConfig = loadConfig();
            for (String warning : loadedConfig.warnings()) {
                System.err.println("mdview: config: " + warning);
            }
            ViewerConfig viewerConfig = loadedConfig.config();
            String tableStyleName = coalesce(tableStyle, viewerConfig.tableStyle(), TableStyle.DEFAULT.id());
            TableStyle resolvedTableStyle = TableStyle.parse(tableStyleName);
            if (resolvedTableStyle == null) {
                System.err.println("mdview: invalid table style: " + tableStyleName
                        + " (choose from " + TableStyle.names() + ")");
                return 2;
            }
            if (previewTableStyles) {
                TableStylePreview.print(resolvedTableStyle, System.out);
                return 0;
            }

            boolean interactive = Tty.isInteractive();
            if (file == null && interactive) {
                System.err.println("mdview: missing FILE (use '-' to read stdin)");
                return 2;
            }

            Path path = null;
            String markdown;
            if (file == null || file.equals("-")) {
                markdown = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
            } else {
                path = Path.of(file);
                markdown = Files.readString(path, StandardCharsets.UTF_8);
            }

            String title = path == null ? "<stdin>" : path.getFileName().toString();
            MarkdownDocument document = new MarkdownService(resolvedTableStyle).parse(markdown, title);

            if (dump || !interactive) {
                DumpPrinter.print(document, effectiveDumpWidth(), System.out);
                return 0;
            }

            String resolvedZoom = coalesce(zoom, viewerConfig.zoom(), "normal");
            boolean resolvedWrap = coalesce(wrap, viewerConfig.wrap(), true);
            boolean resolvedMouse = coalesce(mouse, viewerConfig.mouse(), true);
            boolean resolvedAltScreen = coalesce(altScreen, viewerConfig.altScreen(), true);
            boolean resolvedColor = coalesce(color, viewerConfig.color(), true);
            boolean resolvedOsc8 = coalesce(osc8, viewerConfig.osc8(), Osc8Support.detect().enabled());
            boolean resolvedOsc66 = coalesce(osc66, viewerConfig.osc66(), Osc66Support.detect().enabled());
            String resolvedTheme = coalesce(theme, viewerConfig.theme(), "auto");
            boolean resolvedFade = coalesce(fade, viewerConfig.fade(), false);
            String resolvedBackground = coalesce(background, viewerConfig.background(), "auto");
            boolean resolvedWatch = coalesce(watch, viewerConfig.watch(), true) && path != null;
            Theme.Palette palette = Theme.Palette.parse(resolvedTheme);
            if (palette == null) {
                System.err.println("mdview: invalid theme: " + resolvedTheme);
                return 2;
            }
            if (!resolvedBackground.equals("auto") && FadeEffect.parseColor(resolvedBackground) == null) {
                System.err.println("mdview: invalid background: " + resolvedBackground);
                return 2;
            }

            new ViewerApp(
                            document,
                            path,
                            resolvedZoom,
                            resolvedWrap,
                            resolvedMouse,
                            resolvedAltScreen,
                            resolvedColor,
                            resolvedOsc8,
                            resolvedOsc66,
                            palette,
                            debugInput,
                            resolvedFade,
                            resolvedBackground,
                            resolvedWatch,
                            resolvedTableStyle)
                    .run();
            return 0;
        } catch (IOException e) {
            System.err.println("mdview: " + e.getMessage());
            return 1;
        } catch (RuntimeException e) {
            System.err.println("mdview: " + e.getMessage());
            return 1;
        }
    }

    private ViewerConfig.LoadResult loadConfig() throws IOException {
        if (config != null) {
            if (!Files.isRegularFile(config)) {
                throw new IOException("config not found: " + config);
            }
            return ViewerConfig.loadDetailed(config);
        }
        try {
            return ViewerConfig.loadDetailed(ViewerConfig.defaultPath());
        } catch (IOException e) {
            return ViewerConfig.emptyResult();
        }
    }

    private static <T> T coalesce(T explicit, T configured, T fallback) {
        if (explicit != null) {
            return explicit;
        }
        return configured != null ? configured : fallback;
    }

    private int effectiveDumpWidth() {
        if (width > 0) {
            return width;
        }
        if (zoom != null && spec.commandLine().getParseResult().hasMatchedOption("--zoom")) {
            return switch (zoom.toLowerCase(java.util.Locale.ROOT)) {
                case "narrow" -> 60;
                case "normal" -> 80;
                case "wide" -> 100;
                default -> 0;
            };
        }
        return 0;
    }
}
