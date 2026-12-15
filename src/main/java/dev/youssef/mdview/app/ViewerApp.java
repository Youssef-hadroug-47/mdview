package dev.youssef.mdview.app;

import dev.youssef.mdview.doc.Heading;
import dev.youssef.mdview.doc.LinkRef;
import dev.youssef.mdview.doc.MarkdownDocument;
import dev.youssef.mdview.doc.Style;
import dev.youssef.mdview.input.Clipboard;
import dev.youssef.mdview.input.InputDecoder;
import dev.youssef.mdview.input.InputEvent;
import dev.youssef.mdview.input.Selection;
import dev.youssef.mdview.markdown.MarkdownService;
import dev.youssef.mdview.markdown.TableStyle;
import dev.youssef.mdview.layout.Cell;
import dev.youssef.mdview.layout.LayoutDocument;
import dev.youssef.mdview.layout.LayoutEngine;
import dev.youssef.mdview.layout.LayoutLine;
import dev.youssef.mdview.layout.LayoutOptions;
import dev.youssef.mdview.render.FadeEffect;
import dev.youssef.mdview.render.Osc66Support;
import dev.youssef.mdview.render.Theme;
import dev.youssef.mdview.search.SearchHit;
import dev.youssef.mdview.search.SearchIndex;
import dev.youssef.mdview.util.SafeLink;
import dev.youssef.mdview.util.TextWidth;
import java.awt.Desktop;
import java.io.BufferedWriter;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.jline.terminal.MouseEvent;
import org.jline.terminal.Size;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;
import org.jline.utils.InfoCmp.Capability;
import org.jline.utils.NonBlockingReader;

public final class ViewerApp {
    private static final String[] HELP_LINES = {
        "mdview — keyboard and mouse",
        "",
        "  j / k, ↑ / ↓        move cursor one line",
        "  d / u, Ctrl+d/u     move cursor half page",
        "  Space / b, PgDn/PgUp, Ctrl+f/b  page down / up",
        "  Ctrl+e / Ctrl+y     scroll one line down / up",
        "  Ctrl+↑/↓            move cursor one line; view follows",
        "  Ctrl+← / Ctrl+→     move cursor horizontally; view follows",
        "  H / M / L           cursor to top / middle / bottom of screen",
        "  g / G               first / last line",
        "  Home / End, 0 / $   line start / end",
        "  h / l, ← / →        move cursor one cell (horizontal scroll)",
        "  z, +, -             cycle / narrower / wider reading width (in: no wrap)",
        "  w                   toggle soft wrap",
        "  f                   fold/unfold heading at cursor",
        "  r                   reload file (auto-reload follows --watch)",
        "  v / Shift+arrows    select from cursor",
        "  t                   outline",
        "  o                   links",
        "  /                   search",
        "  n / N               next / previous match",
        "  ?                   close this help",
        "  q, Ctrl+C           quit",
        "",
        "  mouse wheel         scroll; cursor stays visible",
        "  mouse click         place cursor",
        "  mouse drag          select text",
        "  Ctrl+click          open link under mouse",
        "  y                   copy selection to clipboard",
        "  Y                   copy whole document",
        "  Esc                 clear selection, then search",
        "  F2                  toggle mouse capture (terminal-native selection)"
    };

    private static final int STATUS_ROWS = 1;
    private static final int HORIZONTAL_SCROLL_STEP = 8;
    private static final long WATCH_POLL_MILLIS = 200;
    private static final long WATCH_SETTLE_MILLIS = 150;

    private MarkdownDocument document;
    private List<Heading> headings;
    private MarkdownDocument viewDocument;
    private List<Heading> visibleHeadings;
    private List<LinkRef> linkRefs;
    private final Set<Integer> foldedHeadings = new HashSet<>();
    private List<Integer> visibleToOriginal = List.of();
    private Map<Integer, Integer> originalToVisible = Map.of();
    private final Path sourcePath;
    private final boolean mouseRequested;
    private final boolean altScreen;
    private final boolean colorRequested;
    private final boolean osc8;
    private final boolean osc66;
    private final TableStyle tableStyle;
    private final Theme.Palette themePalette;
    private final Path debugInputPath;

    private Terminal terminal;
    private Theme theme;
    private Clipboard clipboard;
    private final LayoutEngine layoutEngine = new LayoutEngine();
    private LayoutDocument layout;
    private Zoom zoom;
    private boolean wrap;
    private boolean mouseEnabled;
    private int topLine;
    private int leftColumn;
    private int contentWidth;
    private int lastRows = -1;
    private int lastColumns = -1;
    private int terminalRows = -1;
    private int terminalColumns = -1;
    private LayoutDocument maxWidthLayout;
    private int maxWidth;
    private List<String> paintedRows = List.of();
    private final Map<Integer, ScreenRow> contentRowCache = new HashMap<>();
    private LayoutDocument cachedRowLayout;
    private int cachedRowLeft = -1;
    private int cachedRowLeftColumn = -1;
    private int cachedRowWidth = -1;
    private int cachedRowColumns = -1;
    private Selection cachedRowSelection;
    private int cachedRowSelectionStartLine = -1;
    private int cachedRowSelectionStartColumn = -1;
    private int cachedRowSelectionEndLine = -1;
    private int cachedRowSelectionEndColumn = -1;
    private List<SearchHit> cachedRowSearchHits = List.of();
    private int cachedRowSearchIndex = -1;
    private boolean autoWrapDisabled;
    private Selection selection;
    private final Cursor cursor = new Cursor();
    private int mousePressLine = -1;
    private int mousePressColumn;
    private boolean cursorShown;
    private int savedCursorLine;
    private int savedCursorColumn;
    private Selection savedSearchSelection;
    private boolean help;
    private boolean toc;
    private int tocSelection;
    private int tocTop;
    private boolean linkOverlay;
    private int linkSelection;
    private int linkTop;
    private boolean searchPrompt;
    private final StringBuilder searchInput = new StringBuilder();
    private String searchQuery = "";
    private List<SearchHit> searchHits = List.of();
    private int searchIndex = -1;
    private String savedSearchQuery = "";
    private List<SearchHit> savedSearchHits = List.of();
    private int savedSearchIndex = -1;
    private int savedSearchTop;
    private String savedSearchMessage = "";
    private long savedSearchMessageUntil;
    private volatile boolean running = true;
    private volatile boolean resized;
    private boolean dirty = true;
    private boolean keepViewport;
    private String message = "";
    private long messageUntil;
    private BufferedWriter debugLog;
    private final boolean fadeRequested;
    private final String background;
    private int fadeBaseColor;
    private int fadeForeground = -1;
    private boolean firstRender = true;
    private final boolean watch;
    private FileStamp observedStamp;
    private boolean changePending;
    private long changeSeenAt;
    private long nextWatchPoll;
    private boolean sourceMissing;
    private final Semaphore inputSignal = new Semaphore(0);

    public ViewerApp(
            MarkdownDocument document,
            Path sourcePath,
            String zoom,
            boolean wrap,
            boolean mouse,
            boolean altScreen,
            boolean color,
            boolean osc8,
            boolean osc66,
            Theme.Palette themePalette,
            Path debugInputPath) {
        this(
                document,
                sourcePath,
                zoom,
                wrap,
                mouse,
                altScreen,
                color,
                osc8,
                osc66,
                themePalette,
                debugInputPath,
                false,
                "auto",
                false,
                TableStyle.DEFAULT);
    }

    public ViewerApp(
            MarkdownDocument document,
            Path sourcePath,
            String zoom,
            boolean wrap,
            boolean mouse,
            boolean altScreen,
            boolean color,
            boolean osc8,
            boolean osc66,
            Theme.Palette themePalette,
            Path debugInputPath,
            boolean fade,
            String background,
            boolean watch,
            TableStyle tableStyle) {
        this.document = document;
        this.tableStyle = tableStyle == null ? TableStyle.DEFAULT : tableStyle;
        this.headings = document.headings();
        this.viewDocument = document;
        this.visibleHeadings = headings;
        this.linkRefs = List.of();
        rebuildView();
        this.sourcePath = sourcePath;
        this.zoom = Zoom.from(zoom);
        this.wrap = wrap;
        this.mouseRequested = mouse;
        this.altScreen = altScreen;
        this.colorRequested = color;
        this.osc8 = osc8;
        this.osc66 = osc66;
        this.themePalette = themePalette;
        this.debugInputPath = debugInputPath;
        this.fadeRequested = fade;
        this.background = background;
        this.watch = watch && sourcePath != null;
        this.observedStamp = this.watch ? FileStamp.of(sourcePath) : null;
    }

    public void run() throws IOException {
        try {
            openDebugLog();
            terminal = TerminalBuilder.builder().name("mdview").system(true).build();
            if (Terminal.TYPE_DUMB.equals(terminal.getType())) {
                throw new IOException("interactive mode requires a real terminal (use --dump for plain output)");
            }
            terminal.enterRawMode();
            terminal.handle(Terminal.Signal.WINCH, signal -> resized = true);
            terminal.handle(Terminal.Signal.INT, signal -> running = false);

            boolean colorSupported = false;
            Integer colors = terminal.getNumericCapability(Capability.max_colors);
            if (colors != null && colors >= 8) {
                colorSupported = true;
            }
            theme = new Theme(colorRequested && colorSupported, themePalette, !osc66);
            if (fadeRequested && theme.color()) {
                fadeBaseColor = FadeEffect.detectBackgroundColor(terminal, theme.palette(), background);
                try {
                    fadeForeground = terminal.getDefaultForegroundColor();
                } catch (RuntimeException ignored) {
                    fadeForeground = -1;
                }
            } else {
                // Skip the OSC 10/11 probes (each waits up to 50 ms) when no fade will run.
                fadeBaseColor = FadeEffect.detectBackgroundColor(null, theme.palette(), background);
            }
            clipboard = new Clipboard(terminal);
            String capabilityNote = capabilityNote();
            if (!capabilityNote.isEmpty()) {
                setMessage(capabilityNote, 6000);
            }

            if (altScreen) {
                terminal.puts(Capability.enter_ca_mode);
            }
            terminal.puts(Capability.cursor_invisible);
            disableAutoWrap();
            terminal.flush();

            if (mouseRequested && terminal.hasMouseSupport()) {
                mouseEnabled = terminal.trackMouse(Terminal.MouseTracking.Button);
                if (!mouseEnabled) {
                    setMessage("mouse tracking unavailable");
                }
            }

            BlockingQueue<InputEvent> inputQueue = new LinkedBlockingQueue<>();
            Thread.ofPlatform()
                    .daemon()
                    .name("mdview-input")
                    .start(() -> readInput(inputQueue));

            render(inputQueue);
            while (running) {
                pollWatchedFile(System.currentTimeMillis());
                if (resized) {
                    resized = false;
                    lastRows = -1;
                    lastColumns = -1;
                    dirty = true;
                }
                if (!message.isEmpty() && System.currentTimeMillis() > messageUntil) {
                    message = "";
                    dirty = true;
                }
                if (dirty) {
                    // Repaint state changes that arrive outside the input queue
                    // (resize, message expiry) before blocking on the next event.
                    render();
                }

                InputEvent event;
                try {
                    event = inputQueue.poll(100, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    running = false;
                    break;
                }
                if (event != null) {
                    logEvent(event);
                    handle(event);
                    for (int i = 0; i < 256 && running; i++) {
                        InputEvent pending = inputQueue.poll();
                        if (pending == null) {
                            break;
                        }
                        logEvent(pending);
                        handle(pending);
                    }
                }
                if (dirty && running) {
                    render();
                }
            }
        } finally {
            restoreTerminal();
            closeDebugLog();
        }
    }

    private void readInput(BlockingQueue<InputEvent> queue) {
        NonBlockingReader reader = terminal.reader();
        try {
            while (running) {
                InputEvent event = InputDecoder.read(reader, 100);
                if (event != null) {
                    enqueue(queue, event);
                    if (event instanceof InputEvent.Key key && key.name().equals("eof")) {
                        return;
                    }
                }
            }
        } catch (IOException e) {
            enqueue(queue, new InputEvent.Key("eof", -1));
        }
    }

    private void enqueue(BlockingQueue<InputEvent> queue, InputEvent event) {
        queue.offer(event);
        inputSignal.release();
    }

    private void handle(InputEvent event) throws IOException {
        if (event instanceof InputEvent.Mouse mouse) {
            handleMouse(mouse.event());
            return;
        }
        InputEvent.Key key = (InputEvent.Key) event;
        String name = key.name();
        message = "";

        if (help) {
            help = false;
            if (name.equals("q") || name.equals("ctrl-c") || name.equals("eof")) {
                running = false;
            }
            dirty = true;
            return;
        }
        if (searchPrompt) {
            handleSearchPrompt(name);
            return;
        }
        if (toc) {
            handleToc(name);
            return;
        }
        if (linkOverlay) {
            handleLinks(name);
            return;
        }

        switch (name) {
            case "q", "ctrl-c", "eof" -> running = false;
            case "?" -> {
                help = true;
                dirty = true;
            }
            case "t" -> openToc();
            case "o" -> openLinks();
            case "/" -> openSearch();
            case "n" -> nextSearch(1);
            case "N" -> nextSearch(-1);
            case "j", "down" -> moveCursorVertical(1);
            case "k", "up" -> moveCursorVertical(-1);
            case "d", "ctrl-d" -> moveCursorVertical(Math.max(1, contentRows() / 2));
            case "u", "ctrl-u" -> moveCursorVertical(-Math.max(1, contentRows() / 2));
            case " ", "page-down", "ctrl-f" -> moveCursorVertical(Math.max(1, contentRows()));
            case "b", "page-up", "ctrl-b" -> moveCursorVertical(-Math.max(1, contentRows()));
            case "ctrl-e" -> scrollViewport(1);
            case "ctrl-y" -> scrollViewport(-1);
            case "ctrl-down" -> moveCursorVertical(1);
            case "ctrl-up" -> moveCursorVertical(-1);
            case "ctrl-right" -> moveCursorHorizontal(HORIZONTAL_SCROLL_STEP);
            case "ctrl-left" -> moveCursorHorizontal(-HORIZONTAL_SCROLL_STEP);
            case "H" -> moveCursorToViewport(0);
            case "M" -> moveCursorToViewport(1);
            case "L" -> moveCursorToViewport(2);
            case "g" -> moveCursorDocumentStart();
            case "G" -> moveCursorDocumentEnd();
            case "home", "0" -> moveCursorLineStart();
            case "end", "$" -> moveCursorLineEnd();
            // Zoom only changes the reading width; soft wrap is left alone so text reflows to it.
            case "z" -> {
                zoom = zoom.next();
                horizontalReset();
                setMessage("reading width: " + zoom.id());
                dirty = true;
            }
            case "+", "=" -> {
                zoom = zoom.zoomIn();
                horizontalReset();
                setMessage("reading width: " + zoom.id());
                dirty = true;
            }
            case "-", "_" -> {
                zoom = zoom.zoomOut();
                horizontalReset();
                setMessage("reading width: " + zoom.id());
                dirty = true;
            }
            case "w" -> {
                wrap = !wrap;
                horizontalReset();
                setMessage(wrap ? "soft wrap: on" : "soft wrap: off");
                dirty = true;
            }
            case "f" -> toggleFoldAtCursor();
            case "h", "left" -> moveCursorHorizontal(-1);
            case "l", "right" -> moveCursorHorizontal(1);
            case "shift-left" -> extendSelectionHorizontal(-1);
            case "shift-right" -> extendSelectionHorizontal(1);
            case "shift-up" -> extendSelectionVertical(-1);
            case "shift-down" -> extendSelectionVertical(1);
            case "v" -> toggleSelection();
            case "y" -> copySelection();
            case "Y" -> copyAll();
            case "escape" -> {
                if (selection != null) {
                    selection = null;
                    setMessage("selection cleared");
                } else if (!searchQuery.isEmpty()) {
                    clearSearch("search cleared");
                }
                dirty = true;
            }
            case "f2" -> toggleMouse();
            case "r" -> reload(false);
            default -> {
            }
        }
    }

    private void handleMouse(MouseEvent event) {
        if (!mouseEnabled || layout == null || help || toc || linkOverlay || searchPrompt) {
            return;
        }
        message = "";
        if (event.getType() == MouseEvent.Type.Wheel) {
            if (event.getButton() == MouseEvent.Button.WheelUp) {
                scrollViewport(-3);
            } else if (event.getButton() == MouseEvent.Button.WheelDown) {
                scrollViewport(3);
            }
            return;
        }
        if (event.getButton() != MouseEvent.Button.Button1
                && event.getType() != MouseEvent.Type.Released) {
            return;
        }

        int row = event.getY();
        int rows = contentRows();
        if (row < 0 || row >= rows) {
            mousePressLine = -1;
            return;
        }
        int absoluteLine = topLine + row;
        if (absoluteLine < 0 || absoluteLine >= layout.lineCount()) {
            mousePressLine = -1;
            return;
        }
        int column = Math.max(0, event.getX() - contentLeft());
        int lineWidth = layout.lines().get(absoluteLine).width();
        column = Math.min(column + leftColumn, Math.max(0, lineWidth));
        column = layout.lines().get(absoluteLine).cellStartAt(column);

        if (event.getType() == MouseEvent.Type.Released) {
            if (selection != null && mousePressLine >= 0) {
                selection.extendTo(absoluteLine, column);
            }
            cursor.moveTo(absoluteLine, column);
            cursor.clampTo(layout, this::isPlaceholder);
            mousePressLine = -1;
            dirty = true;
            return;
        }

        if (event.getType() == MouseEvent.Type.Pressed
                && event.getModifiers().contains(MouseEvent.Modifier.Control)) {
            Cell linkCell = cellAt(absoluteLine, column);
            if (linkCell != null && openCellLink(linkCell)) {
                cursor.moveTo(absoluteLine, column);
                cursor.clampTo(layout, this::isPlaceholder);
                dirty = true;
                return;
            }
        }

        cursor.moveTo(absoluteLine, column);
        cursor.clampTo(layout, this::isPlaceholder);
        if (event.getType() == MouseEvent.Type.Pressed) {
            mousePressLine = absoluteLine;
            mousePressColumn = column;
            selection = null;
        } else if (event.getType() == MouseEvent.Type.Dragged && mousePressLine >= 0) {
            if (selection == null) {
                selection = new Selection(mousePressLine, mousePressColumn);
            }
            selection.extendTo(absoluteLine, column);
        }
        dirty = true;
    }

    private void handleSearchPrompt(String name) {
        dirty = true;
        switch (name) {
            case "escape", "ctrl-c" -> cancelSearch();
            case "eof" -> running = false;
            case "enter" -> applySearch();
            case "backspace" -> {
                if (!searchInput.isEmpty()) {
                    searchInput.deleteCharAt(searchInput.length() - 1);
                }
                updateSearchPreview();
            }
            case "ctrl-u" -> {
                searchInput.setLength(0);
                updateSearchPreview();
            }
            default -> {
                if (name.length() == 1 && name.charAt(0) >= 32 && name.charAt(0) != 127) {
                    searchInput.append(name);
                    updateSearchPreview();
                }
            }
        }
    }

    private void openSearch() {
        searchPrompt = true;
        searchInput.setLength(0);
        savedSearchQuery = searchQuery;
        savedSearchHits = searchHits;
        savedSearchIndex = searchIndex;
        savedSearchTop = topLine;
        savedSearchMessage = message;
        savedSearchMessageUntil = messageUntil;
        savedCursorLine = cursor.line();
        savedCursorColumn = cursor.column();
        savedSearchSelection = selection;
        selection = null;
        searchQuery = "";
        searchHits = List.of();
        searchIndex = -1;
        message = "";
        dirty = true;
    }

    private void cancelSearch() {
        searchPrompt = false;
        searchInput.setLength(0);
        searchQuery = savedSearchQuery;
        searchHits = savedSearchHits;
        searchIndex = savedSearchIndex;
        cursor.moveTo(savedCursorLine, savedCursorColumn);
        cursor.clampTo(layout, this::isPlaceholder);
        topLine = clamp(savedSearchTop, 0, maxTop());
        selection = savedSearchSelection;
        message = savedSearchMessage;
        messageUntil = savedSearchMessageUntil;
        rebuildSearch();
        dirty = true;
    }

    private void updateSearchPreview() {
        String query = searchInput.toString().strip();
        if (query.isEmpty()) {
            searchQuery = "";
            searchHits = List.of();
            searchIndex = -1;
            restoreSavedSearchCursor();
            return;
        }
        searchQuery = query;
        searchHits = layout == null ? List.of() : SearchIndex.find(layout, query);
        if (searchHits.isEmpty()) {
            searchIndex = -1;
            restoreSavedSearchCursor();
            return;
        }
        searchIndex = hitAtOrAfter(savedCursorLine);
        moveCursorToHit(searchHits.get(searchIndex));
    }

    private void applySearch() {
        searchPrompt = false;
        String query = searchInput.toString().strip();
        searchInput.setLength(0);
        if (query.isEmpty()) {
            restoreSavedSearchCursor();
            clearSearch("search cleared");
            return;
        }
        searchQuery = query;
        searchHits = layout == null ? List.of() : SearchIndex.find(layout, query);
        if (searchHits.isEmpty()) {
            searchIndex = -1;
            restoreSavedSearchCursor();
            setMessage("no matches: " + searchQuery);
        } else {
            searchIndex = hitAtOrAfter(savedCursorLine);
            moveCursorToHit(searchHits.get(searchIndex));
            message = "";
        }
        dirty = true;
    }

    private void rebuildSearch() {
        if (searchQuery.isEmpty() || layout == null) {
            searchHits = List.of();
            searchIndex = -1;
            return;
        }
        searchHits = SearchIndex.find(layout, searchQuery);
        if (searchHits.isEmpty()) {
            searchIndex = -1;
        } else if (searchIndex < 0 || searchIndex >= searchHits.size()) {
            searchIndex = 0;
        }
    }

    private void nextSearch(int direction) {
        if (searchQuery.isEmpty()) {
            setMessage("no search (press /)");
            dirty = true;
            return;
        }
        if (searchHits.isEmpty()) {
            setMessage("no matches: " + searchQuery);
            dirty = true;
            return;
        }
        if (searchIndex < 0) {
            searchIndex = direction > 0 ? 0 : searchHits.size() - 1;
        } else {
            searchIndex = Math.floorMod(searchIndex + direction, searchHits.size());
        }
        moveCursorToHit(searchHits.get(searchIndex));
        message = "";
        dirty = true;
    }

    private void moveCursorToHit(SearchHit hit) {
        cursor.moveTo(hit.line(), hit.startColumn());
        cursor.clampTo(layout, this::isPlaceholder);
    }

    private void restoreSavedSearchCursor() {
        if (layout == null) {
            return;
        }
        cursor.moveTo(savedCursorLine, savedCursorColumn);
        cursor.clampTo(layout, this::isPlaceholder);
        topLine = clamp(savedSearchTop, 0, maxTop());
    }

    private int hitAtOrAfter(int line) {
        for (int i = 0; i < searchHits.size(); i++) {
            if (searchHits.get(i).line() >= line) {
                return i;
            }
        }
        return 0;
    }

    private void clearSearch(String text) {
        searchQuery = "";
        searchHits = List.of();
        searchIndex = -1;
        setMessage(text);
    }

    private void moveCursorVertical(int delta) {
        if (layout == null) {
            return;
        }
        if (!cursor.moveVertical(layout, delta, this::isPlaceholder)) {
            return;
        }
        updateSelectionFromCursor();
        dirty = true;
    }

    private void moveCursorHorizontal(int delta) {
        if (layout == null) {
            return;
        }
        cursor.moveHorizontal(layout, delta);
        updateSelectionFromCursor();
        dirty = true;
    }

    private void extendSelectionVertical(int delta) {
        if (selection == null) {
            toggleSelection();
        }
        moveCursorVertical(delta);
    }

    private void extendSelectionHorizontal(int delta) {
        if (selection == null) {
            toggleSelection();
        }
        moveCursorHorizontal(delta);
    }

    private void toggleSelection() {
        if (layout == null) {
            return;
        }
        if (selection != null) {
            selection = null;
            setMessage("selection cleared");
        } else {
            selection = new Selection(cursor.line(), cursor.column());
            setMessage("selection started");
        }
        dirty = true;
    }

    private void updateSelectionFromCursor() {
        if (selection != null) {
            selection.extendTo(cursor.line(), cursor.column());
        }
    }

    private void moveCursorDocumentStart() {
        if (layout == null) {
            return;
        }
        cursor.moveTo(0, 0);
        cursor.clampTo(layout, this::isPlaceholder);
        updateSelectionFromCursor();
        dirty = true;
    }

    private void moveCursorDocumentEnd() {
        if (layout == null) {
            return;
        }
        cursor.moveTo(lastRealLine(), 0);
        cursor.clampTo(layout, this::isPlaceholder);
        updateSelectionFromCursor();
        dirty = true;
    }

    private void moveCursorLineStart() {
        if (layout == null) {
            return;
        }
        cursor.moveLineStart();
        updateSelectionFromCursor();
        dirty = true;
    }

    private void moveCursorLineEnd() {
        if (layout == null) {
            return;
        }
        cursor.moveLineEnd(layout);
        updateSelectionFromCursor();
        dirty = true;
    }

    private void ensureCursorVisible() {
        if (layout == null || layout.lineCount() == 0) {
            return;
        }
        cursor.clampTo(layout, this::isPlaceholder);
        int rows = contentRows();
        if (rows > 0) {
            if (cursor.line() < topLine) {
                topLine = cursor.line();
            } else if (cursor.line() >= topLine + rows) {
                topLine = cursor.line() - rows + 1;
            }
            topLine = clamp(topLine, 0, maxTop());
            topLine = normalizeTopLine(topLine);
            if (cursor.line() < topLine) {
                topLine = cursor.line();
            } else if (cursor.line() >= topLine + rows) {
                topLine = Math.max(0, cursor.line() - rows + 1);
            }
        }
        int width = Math.max(1, contentWidth);
        if (cursor.column() < leftColumn) {
            leftColumn = cursor.column();
        } else if (cursor.column() >= leftColumn + width) {
            leftColumn = cursor.column() - width + 1;
        }
        leftColumn = clamp(leftColumn, 0, maxLeft());
    }

    private int normalizeTopLine(int line) {
        if (layout == null) {
            return 0;
        }
        int result = clamp(line, 0, maxTop());
        int candidate = result;
        while (candidate < layout.lineCount() && isPlaceholder(candidate)) {
            candidate++;
        }
        if (candidate >= layout.lineCount()) {
            candidate = result;
            while (candidate > 0 && isPlaceholder(candidate)) {
                candidate--;
            }
        }
        return clamp(candidate, 0, maxTop());
    }

    private boolean isPlaceholder(int visualLine) {
        if (!osc66 || layout == null || visualLine < 0 || visualLine >= layout.lineCount()) {
            return false;
        }
        int docLine = layout.documentLineForVisualLine(visualLine);
        int scale = LayoutEngine.textScale(viewDocument.lines().get(docLine));
        if (scale <= 1) {
            return false;
        }
        int end = layout.visualLineEndForDocumentLine(docLine);
        return visualLine >= end - (scale - 1);
    }

    private int lastRealLine() {
        if (layout == null || layout.lineCount() == 0) {
            return 0;
        }
        int line = layout.lineCount() - 1;
        while (line > 0 && isPlaceholder(line)) {
            line--;
        }
        return line;
    }

    private void moveCursorToViewport(int position) {
        if (layout == null || layout.lineCount() == 0) {
            return;
        }
        int rows = Math.max(1, contentRows());
        int start = clamp(topLine, 0, maxTop());
        int end = Math.min(layout.lineCount() - 1, start + rows - 1);
        int target = switch (position) {
            case 1 -> start + (end - start) / 2;
            case 2 -> end;
            default -> start;
        };
        while (target <= end && isPlaceholder(target)) {
            target++;
        }
        if (target > end) {
            target = end;
            while (target > start && isPlaceholder(target)) {
                target--;
            }
        }
        cursor.moveTo(target, cursor.column());
        cursor.clampTo(layout, this::isPlaceholder);
        updateSelectionFromCursor();
        dirty = true;
    }

    private void scrollViewport(int delta) {
        if (layout == null) {
            dirty = true;
            return;
        }
        topLine = clamp(topLine + delta, 0, maxTop());
        topLine = normalizeTopLine(topLine);
        keepCursorInViewport();
        dirty = true;
    }

    private void keepCursorInViewport() {
        if (layout == null) {
            return;
        }
        int rows = contentRows();
        if (rows <= 0) {
            return;
        }
        if (cursor.line() < topLine) {
            cursor.moveTo(topLine, cursor.column());
        } else if (cursor.line() >= topLine + rows) {
            cursor.moveTo(topLine + rows - 1, cursor.column());
        }
        cursor.clampTo(layout, this::isPlaceholder);
        updateSelectionFromCursor();
    }

    private void openToc() {
        if (visibleHeadings.isEmpty()) {
            setMessage("no headings");
            dirty = true;
            return;
        }
        toc = true;
        int originalLine = cursorOriginalLine();
        tocSelection = 0;
        for (int i = 0; i < visibleHeadings.size(); i++) {
            if (visibleHeadings.get(i).lineIndex() <= originalLine) {
                tocSelection = i;
            }
        }
        tocTop = 0;
        ensureTocVisible(Math.max(1, contentRows() - 1));
        linkOverlay = false;
        message = "";
        dirty = true;
    }

    private void handleToc(String name) {
        int rows = Math.max(1, contentRows() - 1);
        switch (name) {
            case "q", "escape", "t" -> toc = false;
            case "ctrl-c", "eof" -> running = false;
            case "j", "down" -> tocSelection++;
            case "k", "up" -> tocSelection--;
            case "d", "ctrl-d" -> tocSelection += Math.max(1, rows / 2);
            case "u", "ctrl-u" -> tocSelection -= Math.max(1, rows / 2);
            case " " -> toggleTocFold();
            case "page-down" -> tocSelection += rows;
            case "b", "page-up" -> tocSelection -= rows;
            case "g", "home" -> tocSelection = 0;
            case "G", "end" -> tocSelection = Math.max(0, visibleHeadings.size() - 1);
            case "enter" -> jumpToHeading();
            default -> {
            }
        }
        tocSelection = clamp(tocSelection, 0, Math.max(0, visibleHeadings.size() - 1));
        ensureTocVisible(rows);
        dirty = true;
    }

    private void jumpToHeading() {
        if (visibleHeadings.isEmpty()) {
            toc = false;
            return;
        }
        tocSelection = clamp(tocSelection, 0, visibleHeadings.size() - 1);
        Heading heading = visibleHeadings.get(tocSelection);
        Integer visibleLine = originalToVisible.get(heading.lineIndex());
        int line = layout == null || visibleLine == null
                ? 0
                : layout.visualLineForDocumentLine(visibleLine);
        cursor.moveTo(line, 0);
        if (layout != null) {
            cursor.clampTo(layout, this::isPlaceholder);
            topLine = clamp(line, 0, maxTop());
            ensureCursorVisible();
        }
        selection = null;
        toc = false;
        setMessage("heading: " + heading.text());
        dirty = true;
    }

    private void ensureTocVisible(int rows) {
        if (tocSelection < tocTop) {
            tocTop = tocSelection;
        } else if (tocSelection >= tocTop + rows) {
            tocTop = tocSelection - rows + 1;
        }
        tocTop = clamp(tocTop, 0, Math.max(0, visibleHeadings.size() - rows));
    }

    private void toggleTocFold() {
        if (visibleHeadings.isEmpty()) {
            return;
        }
        tocSelection = clamp(tocSelection, 0, visibleHeadings.size() - 1);
        Heading heading = visibleHeadings.get(tocSelection);
        toggleFold(heading.lineIndex());
    }

    private void toggleFoldAtCursor() {
        if (layout == null || visibleToOriginal.isEmpty()) {
            setMessage("no heading to fold");
            dirty = true;
            return;
        }
        Heading heading = headingAtOrBefore(cursorOriginalLine());
        if (heading == null) {
            setMessage("no heading at cursor");
            dirty = true;
            return;
        }
        toggleFold(heading.lineIndex());
    }

    private int cursorOriginalLine() {
        if (layout == null || visibleToOriginal.isEmpty()) {
            return 0;
        }
        int visibleLine = layout.documentLineForVisualLine(cursor.line());
        visibleLine = clamp(visibleLine, 0, visibleToOriginal.size() - 1);
        return visibleToOriginal.get(visibleLine);
    }

    private void toggleFold(int headingLine) {
        boolean folded;
        if (foldedHeadings.remove(headingLine)) {
            folded = false;
        } else {
            foldedHeadings.add(headingLine);
            folded = true;
        }
        refreshView(headingLine);
        Heading heading = headingAtLine(headingLine);
        if (heading != null) {
            setMessage((folded ? "folded: " : "unfolded: ") + heading.text());
        }
        dirty = true;
    }

    private Heading headingAtLine(int line) {
        for (Heading heading : headings) {
            if (heading.lineIndex() == line) {
                return heading;
            }
        }
        return null;
    }

    private Heading headingAtOrBefore(int line) {
        Heading result = null;
        for (Heading heading : headings) {
            if (heading.lineIndex() > line) {
                break;
            }
            result = heading;
        }
        return result;
    }

    private boolean hasChildren(Heading heading) {
        for (Heading other : headings) {
            if (other.lineIndex() > heading.lineIndex()) {
                return other.level() > heading.level();
            }
        }
        return false;
    }

    private void refreshView(int focusOriginalLine) {
        CursorAnchor cursorAnchor = cursorAnchor();
        ViewportAnchor viewportAnchor = viewportAnchor();
        rebuildView();
        if (layout != null) {
            layout = layoutEngine.layout(viewDocument, new LayoutOptions(Math.max(1, contentWidth), wrap, osc66, !osc66));
            restoreViewport(viewportAnchor);
            if (cursorAnchor != null) {
                restoreCursor(cursorAnchor);
            } else {
                Integer focusVisible = originalToVisible.get(focusOriginalLine);
                int line = focusVisible == null ? 0 : layout.visualLineForDocumentLine(focusVisible);
                cursor.moveTo(line, 0);
            }
            cursor.clampTo(layout, this::isPlaceholder);
            topLine = normalizeTopLine(clamp(topLine, 0, maxTop()));
            leftColumn = clamp(leftColumn, 0, maxLeft());
            keepViewport = true;
            selection = null;
            rebuildSearch();
        }
    }

    private void rebuildView() {
        boolean[] hidden = new boolean[document.lines().size()];
        for (Heading folded : headings) {
            if (!foldedHeadings.contains(folded.lineIndex())) {
                continue;
            }
            int end = document.lines().size();
            for (Heading other : headings) {
                if (other.lineIndex() > folded.lineIndex() && other.level() <= folded.level()) {
                    end = other.lineIndex();
                    break;
                }
            }
            for (int i = folded.lineIndex() + 1; i < end; i++) {
                hidden[i] = true;
            }
        }

        List<dev.youssef.mdview.doc.DocLine> visibleLines = new ArrayList<>();
        List<Integer> originals = new ArrayList<>();
        Map<Integer, Integer> toVisible = new HashMap<>();
        for (int i = 0; i < document.lines().size(); i++) {
            if (hidden[i]) {
                continue;
            }
            toVisible.put(i, visibleLines.size());
            visibleLines.add(document.lines().get(i));
            originals.add(i);
        }
        viewDocument = new MarkdownDocument(document.title(), document.source(), visibleLines);
        visibleToOriginal = List.copyOf(originals);
        originalToVisible = Map.copyOf(toVisible);
        visibleHeadings = headings.stream()
                .filter(heading -> originalToVisible.containsKey(heading.lineIndex()))
                .toList();
        linkRefs = viewDocument.links();
    }

    private void openLinks() {
        if (linkRefs.isEmpty()) {
            setMessage("no links");
            dirty = true;
            return;
        }
        linkOverlay = true;
        linkSelection = 0;
        linkTop = 0;
        toc = false;
        message = "";
        dirty = true;
    }

    private void handleLinks(String name) {
        int rows = Math.max(1, contentRows() - 1);
        switch (name) {
            case "q", "escape", "o" -> linkOverlay = false;
            case "ctrl-c", "eof" -> running = false;
            case "j", "down" -> linkSelection++;
            case "k", "up" -> linkSelection--;
            case "d", "ctrl-d" -> linkSelection += Math.max(1, rows / 2);
            case "u", "ctrl-u" -> linkSelection -= Math.max(1, rows / 2);
            case " ", "page-down" -> linkSelection += rows;
            case "b", "page-up" -> linkSelection -= rows;
            case "g", "home" -> linkSelection = 0;
            case "G", "end" -> linkSelection = linkRefs.size() - 1;
            case "enter" -> activateLink();
            case "y" -> copyLink();
            default -> {
            }
        }
        linkSelection = clamp(linkSelection, 0, Math.max(0, linkRefs.size() - 1));
        ensureLinksVisible(rows);
        dirty = true;
    }

    private void activateLink() {
        LinkRef link = linkRefs.get(linkSelection);
        openDestination(link.destination(), link.label(), true);
    }

    private void copyLink() {
        LinkRef link = linkRefs.get(linkSelection);
        Path local = SafeLink.resolveLocal(link.destination(), sourcePath);
        if (local != null) {
            copyDestination(local.toString(), link.label(), "local link");
        } else {
            copyDestination(link.destination(), link.label(), "link");
        }
    }

    private Cell cellAt(int lineIndex, int column) {
        int current = 0;
        for (Cell cell : layout.lines().get(lineIndex).cells()) {
            int end = current + cell.width();
            if (column >= current && column < end) {
                return cell;
            }
            current = end;
        }
        return null;
    }

    private boolean openCellLink(Cell cell) {
        String destination = cell.style().linkDestination();
        if (destination == null) {
            return false;
        }
        selection = null;
        openDestination(destination, cellLabel(destination, cell.text()), false);
        return true;
    }

    private String cellLabel(String destination, String fallback) {
        for (LinkRef link : linkRefs) {
            if (link.destination().equals(destination)) {
                return link.label();
            }
        }
        String label = fallback.strip();
        return label.isEmpty() ? destination : label;
    }

    private void openDestination(String destination, String label, boolean closeOverlay) {
        URI uri = SafeLink.parse(destination);
        if (uri == null) {
            Path local = SafeLink.resolveLocal(destination, sourcePath);
            if (local != null) {
                if (closeOverlay) {
                    linkOverlay = false;
                }
                copyDestination(local.toString(), label, "local link");
                return;
            }
            copyDestination(destination, label, "unsupported link");
            return;
        }
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri);
                if (closeOverlay) {
                    linkOverlay = false;
                }
                setMessage("opened: " + label);
            } else {
                copyDestination(destination, label, "opener unavailable");
                return;
            }
        } catch (IOException | RuntimeException e) {
            copyDestination(destination, label, "open failed");
            return;
        }
        dirty = true;
    }

    private void copyDestination(String destination, String label, String context) {
        Clipboard.Result result = clipboard.copy(destination);
        if (result.copied()) {
            setMessage(context + "; " + result.message() + ": " + label);
        } else {
            setMessage(context + "; " + result.message());
        }
        dirty = true;
    }

    private void ensureLinksVisible(int rows) {
        if (linkSelection < linkTop) {
            linkTop = linkSelection;
        } else if (linkSelection >= linkTop + rows) {
            linkTop = linkSelection - rows + 1;
        }
        linkTop = clamp(linkTop, 0, Math.max(0, linkRefs.size() - rows));
    }

    private void render() {
        render(null);
    }

    private void render(BlockingQueue<InputEvent> inputQueue) {
        Size size = terminal.getSize();
        int rows = Math.max(1, size.getRows());
        int columns = Math.max(1, size.getColumns());
        terminalRows = rows;
        terminalColumns = columns;

        int rowsForContent = Math.max(0, rows - STATUS_ROWS);
        int desiredWidth = Math.min(zoom.contentWidth(columns), Math.max(1, columns));
        if (layout == null || layout.width() != desiredWidth || layout.wrap() != wrap) {
            relayout(desiredWidth, rowsForContent);
        }
        contentWidth = desiredWidth;
        topLine = normalizeTopLine(clamp(topLine, 0, maxTop()));
        if (keepViewport) {
            keepViewport = false;
        } else {
            ensureCursorVisible();
        }
        leftColumn = clamp(leftColumn, 0, maxLeft());

        List<ScreenRow> screen = new ArrayList<>(rows);
        if (help) {
            renderHelp(screen, rowsForContent, columns);
        } else if (toc) {
            renderToc(screen, rowsForContent, columns);
        } else if (linkOverlay) {
            renderLinks(screen, rowsForContent, columns);
        } else {
            renderContent(screen, rowsForContent, columns);
        }
        screen.add(statusLine(columns));
        boolean shouldFade = fadeRequested && firstRender && theme.color();
        firstRender = false;
        boolean painted = true;
        if (shouldFade) {
            painted = playFadeIn(screen, rows, columns, inputQueue);
        } else {
            paint(screen, rows, columns);
        }
        if (painted) {
            positionCursor(rows, columns);
            dirty = false;
        } else {
            dirty = running;
        }
    }

    private boolean playFadeIn(
            List<ScreenRow> screen, int rows, int columns, BlockingQueue<InputEvent> inputQueue) {
        if (!running) {
            return false;
        }
        if (terminal == null || Terminal.TYPE_DUMB.equals(terminal.getType())) {
            paint(screen, rows, columns);
            return true;
        }
        setCursorVisible(false);
        long frameNanos = FadeEffect.DEFAULT_FRAME_DELAY_MS * 1_000_000L;
        long nextFrameAt = System.nanoTime();
        for (int frame = 0; frame < FadeEffect.DEFAULT_FRAMES; frame++) {
            if (!running) {
                return false;
            }
            if (resized) {
                return false;
            }
            if (inputQueue != null && !inputQueue.isEmpty()) {
                break;
            }
            double progress = (double) frame / FadeEffect.DEFAULT_FRAMES;
            paint(fadeScreen(screen, progress), rows, columns);
            nextFrameAt += frameNanos;
            long waitNanos = nextFrameAt - System.nanoTime();
            if (waitNanos > 0) {
                try {
                    if (inputSignal.tryAcquire(waitNanos, TimeUnit.NANOSECONDS)) {
                        break;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            } else {
                nextFrameAt = System.nanoTime();
            }
        }
        if (!running) {
            return false;
        }
        if (resized) {
            return false;
        }
        paint(screen, rows, columns);
        return true;
    }

    private List<ScreenRow> fadeScreen(List<ScreenRow> screen, double progress) {
        if (progress >= 1.0) {
            return screen;
        }
        int totalRows = screen.size();
        List<ScreenRow> faded = new ArrayList<>(totalRows);
        for (int r = 0; r < totalRows; r++) {
            ScreenRow row = screen.get(r);
            if (row.placeholder() || row.text().length() == 0) {
                faded.add(row);
                continue;
            }
            double factor = FadeEffect.rowFactor(r, totalRows, progress);
            if (factor >= 1.0) {
                faded.add(row);
                continue;
            }
            AttributedString fadedText =
                    FadeEffect.fade(row.text(), factor, fadeBaseColor, fadeForeground, theme.palette());
            faded.add(new ScreenRow(fadedText, row.links(), row.textScale(), row.placeholder()));
        }
        return faded;
    }

    private void positionCursor(int rows, int columns) {
        boolean show = !help && !toc && !linkOverlay && !searchPrompt
                && layout != null && layout.lineCount() > 0
                && terminal.getStringCapability(Capability.cursor_address) != null;
        if (show) {
            int row = cursor.line() - topLine;
            int column = contentLeft() + (cursor.column() - leftColumn);
            int contentRows = Math.max(0, rows - STATUS_ROWS);
            show = row >= 0 && row < contentRows
                    && column >= 0 && column < columns
                    && !isPlaceholder(cursor.line());
            if (show) {
                setCursorVisible(true);
                terminal.puts(Capability.cursor_address, row, column);
                terminal.flush();
                return;
            }
        }
        setCursorVisible(false);
    }

    private void setCursorVisible(boolean visible) {
        if (terminal == null || cursorShown == visible) {
            return;
        }
        terminal.puts(visible ? Capability.cursor_visible : Capability.cursor_invisible);
        cursorShown = visible;
        terminal.flush();
    }

    private void paint(List<ScreenRow> screen, int rows, int columns) {
        if (rows != lastRows || columns != lastColumns || paintedRows.isEmpty()) {
            terminal.puts(Capability.clear_screen);
            lastRows = rows;
            lastColumns = columns;
            paintedRows = List.of();
        }
        List<String> next = new ArrayList<>(screen.size());
        for (ScreenRow row : screen) {
            next.add(renderRow(row));
        }
        boolean hasClearLine = terminal.getStringCapability(Capability.clr_eol) != null;
        for (int row = 0; row < next.size(); row++) {
            ScreenRow source = row < screen.size() ? screen.get(row) : null;
            if (source != null && source.placeholder()) {
                continue;
            }
            boolean clearBlock = source != null && source.textScale() > 1 && blockNeedsClear(screen, row, source.textScale());
            boolean same = row < paintedRows.size() && next.get(row).equals(paintedRows.get(row));
            if (same && !clearBlock) {
                continue;
            }
            if (clearBlock) {
                clearBlockRows(screen, row, source.textScale(), hasClearLine);
            }
            terminal.puts(Capability.cursor_address, row, 0);
            if (hasClearLine) {
                terminal.puts(Capability.clr_eol);
            } else {
                terminal.writer().write("\033[K");
            }
            terminal.writer().write(next.get(row));
        }
        paintedRows = List.copyOf(next);
        parkCursor(rows, columns);
        terminal.flush();
    }

    private void parkCursor(int rows, int columns) {
        if (terminal == null || terminal.getStringCapability(Capability.cursor_address) == null) {
            return;
        }
        int targetRow = 0;
        int targetCol = 0;
        if (!help && !toc && !linkOverlay && !searchPrompt && layout != null && layout.lineCount() > 0) {
            targetRow = clamp(cursor.line() - topLine, 0, Math.max(0, rows - 1));
            targetCol = clamp(contentLeft() + (cursor.column() - leftColumn), 0, Math.max(0, columns - 1));
        }
        terminal.puts(Capability.cursor_address, targetRow, targetCol);
    }

    private boolean blockNeedsClear(List<ScreenRow> screen, int row, int scale) {
        for (int i = 1; i < scale && row + i < screen.size(); i++) {
            if (!screen.get(row + i).placeholder()) {
                return false;
            }
            if (row + i >= paintedRows.size() || !paintedRows.get(row + i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void clearBlockRows(List<ScreenRow> screen, int row, int scale, boolean hasClearLine) {
        for (int i = 1; i < scale && row + i < screen.size(); i++) {
            if (!screen.get(row + i).placeholder()) {
                return;
            }
            terminal.puts(Capability.cursor_address, row + i, 0);
            if (hasClearLine) {
                terminal.puts(Capability.clr_eol);
            } else {
                terminal.writer().write("\033[K");
            }
        }
    }

    private void renderContent(List<ScreenRow> screen, int rowsForContent, int columns) {
        int left = contentLeft();
        prepareContentRowCache(columns, left);
        int scaledRowsRemaining = 0;
        for (int row = 0; row < rowsForContent; row++) {
            int index = topLine + row;
            if (index < 0 || index >= layout.lineCount()) {
                screen.add(blankRow(columns));
                continue;
            }
            if (scaledRowsRemaining > 0) {
                screen.add(new ScreenRow(new AttributedString(""), List.of(), 0, true));
                scaledRowsRemaining--;
                continue;
            }
            ScreenRow content = contentRowCache.get(index);
            if (content == null) {
                content = contentRow(layout.lines().get(index), index, columns, left);
                contentRowCache.put(index, content);
            }
            screen.add(content);
            if (content.textScale() > 1) {
                scaledRowsRemaining = content.textScale() - 1;
            }
        }
    }

    private void prepareContentRowCache(int columns, int left) {
        boolean selectionChanged = selection != null
                && (cachedRowSelectionStartLine != selection.startLine()
                        || cachedRowSelectionStartColumn != selection.startColumn()
                        || cachedRowSelectionEndLine != selection.endLine()
                        || cachedRowSelectionEndColumn != selection.endColumn());
        if (cachedRowLayout == layout
                && cachedRowLeft == left
                && cachedRowLeftColumn == leftColumn
                && cachedRowWidth == contentWidth
                && cachedRowColumns == columns
                && cachedRowSelection == selection
                && !selectionChanged
                && cachedRowSearchHits == searchHits
                && cachedRowSearchIndex == searchIndex) {
            return;
        }
        contentRowCache.clear();
        cachedRowLayout = layout;
        cachedRowLeft = left;
        cachedRowLeftColumn = leftColumn;
        cachedRowWidth = contentWidth;
        cachedRowColumns = columns;
        cachedRowSelection = selection;
        if (selection != null) {
            cachedRowSelectionStartLine = selection.startLine();
            cachedRowSelectionStartColumn = selection.startColumn();
            cachedRowSelectionEndLine = selection.endLine();
            cachedRowSelectionEndColumn = selection.endColumn();
        } else {
            cachedRowSelectionStartLine = -1;
            cachedRowSelectionStartColumn = -1;
            cachedRowSelectionEndLine = -1;
            cachedRowSelectionEndColumn = -1;
        }
        cachedRowSearchHits = searchHits;
        cachedRowSearchIndex = searchIndex;
    }

    private ScreenRow contentRow(LayoutLine line, int absoluteLine, int columns, int left) {
        AttributedStringBuilder sb = new AttributedStringBuilder();
        List<LinkRun> links = new ArrayList<>();
        if (left > 0) {
            sb.append(" ".repeat(left));
        }
        int limit = leftColumn + contentWidth;
        int column = 0;
        int charPosition = sb.length();
        int used = 0;
        for (Cell cell : line.cells()) {
            int end = column + cell.width();
            if (end <= leftColumn) {
                column = end;
                continue;
            }
            if (column >= limit || end > limit) {
                break;
            }
            if (column < leftColumn) {
                // A wide glyph cut by the left edge can't be half drawn: blank its visible part
                // so the cells after it stay in their columns.
                int visible = end - leftColumn;
                sb.style(AttributedStyle.DEFAULT).append(" ".repeat(visible));
                charPosition += visible;
                used += visible;
                column = end;
                continue;
            }
            AttributedStyle style = theme.style(cell.style());
            if (selectionIntersects(absoluteLine, column, end)) {
                style = theme.selection(style);
            }
            style = searchStyle(style, absoluteLine, column, end);
            sb.style(style).append(cell.text());
            addLinkRun(links, cell, charPosition);
            charPosition += cell.text().length();
            used += cell.width();
            column = end;
        }
        sb.style(AttributedStyle.DEFAULT);
        if (used < contentWidth) {
            sb.append(" ".repeat(contentWidth - used));
        }
        int right = Math.max(0, columns - left - contentWidth);
        if (right > 0) {
            sb.append(" ".repeat(right));
        }
        int textScale = 0;
        if (osc66) {
            int docLine = layout.documentLineForVisualLine(absoluteLine);
            textScale = LayoutEngine.textScale(viewDocument.lines().get(docLine));
        }
        return new ScreenRow(sb.toAttributedString(), List.copyOf(links), textScale, false);
    }

    private void addLinkRun(List<LinkRun> links, Cell cell, int start) {
        if (!osc8 || cell.text().isEmpty()) {
            return;
        }
        String destination = cell.style().linkDestination();
        if (destination == null || SafeLink.parse(destination) == null) {
            return;
        }
        int end = start + cell.text().length();
        if (!links.isEmpty()) {
            LinkRun last = links.get(links.size() - 1);
            if (last.end() == start && last.destination().equals(destination)) {
                links.set(links.size() - 1, new LinkRun(last.start(), end, destination));
                return;
            }
        }
        links.add(new LinkRun(start, end, destination));
    }

    private String renderRow(ScreenRow row) {
        if (row.placeholder()) {
            return "";
        }
        if (!osc8 || row.links().isEmpty()) {
            if (osc66 && row.textScale() > 1) {
                return scaledText(row);
            }
            return row.text().toAnsi(terminal);
        }
        StringBuilder out = new StringBuilder();
        int cursor = 0;
        for (LinkRun link : row.links()) {
            if (link.start() < cursor || link.end() > row.text().length()) {
                continue;
            }
            if (link.start() > cursor) {
                out.append(row.text().subSequence(cursor, link.start()).toAnsi(terminal));
            }
            out.append("\033]8;;")
                    .append(link.destination())
                    .append("\033\\")
                    .append(row.text().subSequence(link.start(), link.end()).toAnsi(terminal))
                    .append("\033]8;;\033\\");
            cursor = link.end();
        }
        if (cursor < row.text().length()) {
            out.append(row.text().subSequence(cursor, row.text().length()).toAnsi(terminal));
        }
        return out.toString();
    }

    private String scaledText(ScreenRow row) {
        AttributedString text = row.text();
        String raw = text.toString();
        int start = 0;
        while (start < raw.length() && raw.charAt(start) == ' ') {
            start++;
        }
        int end = raw.length();
        while (end > start && raw.charAt(end - 1) == ' ') {
            end--;
        }
        if (start >= end) {
            return text.toAnsi(terminal);
        }
        AttributedStyle style = text.styleAt(start);
        String sgr = style.toAnsi();
        String prefixStyle = sgr.isEmpty() ? "" : "\033[" + sgr + "m";
        return text.subSequence(0, start).toAnsi(terminal)
                + prefixStyle
                + "\033]66;s=" + row.textScale() + ";"
                + text.subSequence(start, end).toString()
                + "\033\\"
                + "\033[0m"
                + text.subSequence(end, raw.length()).toAnsi(terminal);
    }

    private AttributedStyle searchStyle(AttributedStyle base, int line, int startColumn, int endColumn) {
        boolean matched = false;
        for (int i = 0; i < searchHits.size(); i++) {
            SearchHit hit = searchHits.get(i);
            if (hit.intersects(line, startColumn, endColumn)) {
                if (i == searchIndex) {
                    return theme.searchCurrent(base);
                }
                matched = true;
            }
        }
        return matched ? theme.searchMatch(base) : base;
    }

    private void renderHelp(List<ScreenRow> screen, int rowsForContent, int columns) {
        int left = Math.max(0, (columns - Math.min(88, columns)) / 2);
        for (int row = 0; row < rowsForContent; row++) {
            AttributedStringBuilder sb = new AttributedStringBuilder();
            if (left > 0) {
                sb.append(" ".repeat(left));
            }
            String text = row < HELP_LINES.length ? HELP_LINES[row] : "";
            AttributedStyle style = row == 0 ? theme.helpTitle() : theme.helpBody();
            sb.style(style).append(TextWidth.truncate(text, Math.max(0, columns - left)));
            sb.style(AttributedStyle.DEFAULT);
            int used = left + TextWidth.of(TextWidth.truncate(text, Math.max(0, columns - left)));
            if (used < columns) {
                sb.append(" ".repeat(columns - used));
            }
            screen.add(ScreenRow.plain(sb.toAttributedString()));
        }
    }

    private void renderToc(List<ScreenRow> screen, int rowsForContent, int columns) {
        int left = Math.max(0, (columns - Math.min(88, columns)) / 2);
        int width = Math.max(0, columns - left);
        int visible = Math.max(0, rowsForContent - 1);
        tocTop = clamp(tocTop, 0, Math.max(0, visibleHeadings.size() - visible));
        for (int row = 0; row < rowsForContent; row++) {
            AttributedStringBuilder sb = new AttributedStringBuilder();
            if (left > 0) {
                sb.append(" ".repeat(left));
            }
            String text;
            AttributedStyle style;
            boolean fill;
            if (row == 0) {
                text = "Outline  —  Enter:jump  Space:fold  Esc:close";
                style = theme.helpTitle();
                fill = true;
            } else {
                int index = tocTop + row - 1;
                if (index >= 0 && index < visibleHeadings.size()) {
                    Heading heading = visibleHeadings.get(index);
                    String marker = foldedHeadings.contains(heading.lineIndex())
                            ? "▸ "
                            : hasChildren(heading) ? "▾ " : "  ";
                    text = "  ".repeat(Math.max(0, heading.level() - 1)) + marker + heading.text();
                    fill = index == tocSelection;
                    style = fill ? theme.selection(theme.helpBody()) : theme.helpBody();
                } else {
                    text = "";
                    style = theme.helpBody();
                    fill = false;
                }
            }
            String clipped = TextWidth.truncate(text, width);
            String shown = fill ? TextWidth.fit(clipped, width) : clipped;
            sb.style(style).append(shown);
            sb.style(AttributedStyle.DEFAULT);
            int used = left + TextWidth.of(shown);
            if (used < columns) {
                sb.append(" ".repeat(columns - used));
            }
            screen.add(ScreenRow.plain(sb.toAttributedString()));
        }
    }

    private void renderLinks(List<ScreenRow> screen, int rowsForContent, int columns) {
        int left = Math.max(0, (columns - Math.min(88, columns)) / 2);
        int width = Math.max(0, columns - left);
        int visible = Math.max(0, rowsForContent - 1);
        linkTop = clamp(linkTop, 0, Math.max(0, linkRefs.size() - visible));
        for (int row = 0; row < rowsForContent; row++) {
            AttributedStringBuilder sb = new AttributedStringBuilder();
            if (left > 0) {
                sb.append(" ".repeat(left));
            }
            String text;
            AttributedStyle style;
            boolean fill;
            if (row == 0) {
                text = "Links  —  Enter:open  y:copy  Esc:close";
                style = theme.helpTitle();
                fill = true;
            } else {
                int index = linkTop + row - 1;
                if (index >= 0 && index < linkRefs.size()) {
                    LinkRef link = linkRefs.get(index);
                    Path local = SafeLink.resolveLocal(link.destination(), sourcePath);
                    String destination = local == null ? link.destination() : local.toString();
                    text = "  " + link.label() + "  —  " + destination;
                    fill = index == linkSelection;
                    style = fill ? theme.selection(theme.helpBody()) : theme.helpBody();
                } else {
                    text = "";
                    style = theme.helpBody();
                    fill = false;
                }
            }
            String clipped = TextWidth.truncate(text, width);
            String shown = fill ? TextWidth.fit(clipped, width) : clipped;
            sb.style(style).append(shown);
            sb.style(AttributedStyle.DEFAULT);
            int used = left + TextWidth.of(shown);
            if (used < columns) {
                sb.append(" ".repeat(columns - used));
            }
            screen.add(ScreenRow.plain(sb.toAttributedString()));
        }
    }

    private ScreenRow statusLine(int columns) {
        if (searchPrompt) {
            String count = searchInput.isEmpty()
                    ? ""
                    : searchHits.isEmpty()
                            ? "  0/0"
                            : "  " + (searchIndex + 1) + "/" + searchHits.size();
            String prompt = " /" + searchInput + count + "  Enter:search  Esc:cancel";
            return ScreenRow.plain(new AttributedString(TextWidth.fit(prompt, columns), theme.status()));
        }
        int contentRows = contentRows();
        int percent;
        if (layout == null || layout.lineCount() <= contentRows) {
            percent = 100;
        } else {
            percent = (int) Math.round(100.0 * topLine / Math.max(1, layout.lineCount() - contentRows));
        }
        String file = sourcePath == null ? "<stdin>" : sourcePath.getFileName().toString();
        String selectionInfo = selection != null ? "  sel" : "";
        String cursorInfo = layout == null ? "" : "  cur:" + (cursor.line() + 1) + ":" + (cursor.column() + 1);
        int leftLimit = maxLeft();
        String horizontal = leftLimit > 0 ? "  x:" + leftColumn + "/" + leftLimit : "";
        String search = "";
        if (!searchQuery.isEmpty()) {
            search = "  /" + searchQuery
                    + (searchHits.isEmpty() ? " 0/0" : " " + (searchIndex + 1) + "/" + searchHits.size());
        }
        String base = " mdview  " + file
                + "  " + percent + "%"
                + "  " + zoom.id();
        String status;
        if (!message.isEmpty()) {
            status = base + "  " + message;
        } else {
            status = base
                    + cursorInfo
                    + "  wrap:" + (wrap ? "on" : "off")
                    + horizontal
                    + "  mouse:" + (mouseEnabled ? "on" : "off")
                    + (toc ? "  outline" : "")
                    + (linkOverlay ? "  links" : "")
                    + selectionInfo
                    + search
                    + "  ?:help q:quit";
        }
        return ScreenRow.plain(new AttributedString(TextWidth.fit(status, columns), theme.status()));
    }

    private ScreenRow blankRow(int columns) {
        return ScreenRow.plain(new AttributedString(" ".repeat(Math.max(0, columns))));
    }

    private void relayout(int width, int rowsForContent) {
        CursorAnchor anchor = layout == null ? null : cursorAnchor();
        layout = layoutEngine.layout(viewDocument, new LayoutOptions(width, wrap, osc66, !osc66));
        contentWidth = width;
        selection = null;
        restoreCursor(anchor);
        leftColumn = clamp(leftColumn, 0, maxLeft());
        rebuildSearch();
    }

    private ViewportAnchor viewportAnchor() {
        if (layout == null || layout.lineCount() == 0 || visibleToOriginal.isEmpty()) {
            return null;
        }
        int docLine = clamp(layout.documentLineForVisualLine(topLine), 0, visibleToOriginal.size() - 1);
        int sourceLine = visibleToOriginal.get(docLine);
        int start = layout.visualLineForDocumentLine(docLine);
        return new ViewportAnchor(sourceLine, topLine - start);
    }

    private void restoreViewport(ViewportAnchor anchor) {
        if (layout == null || layout.lineCount() == 0) {
            topLine = 0;
            return;
        }
        if (anchor == null) {
            topLine = normalizeTopLine(clamp(topLine, 0, maxTop()));
            return;
        }
        Integer visibleLine = originalToVisible.get(anchor.sourceLine());
        if (visibleLine == null) {
            topLine = normalizeTopLine(clamp(topLine, 0, maxTop()));
            return;
        }
        int start = layout.visualLineForDocumentLine(visibleLine);
        int end = layout.visualLineEndForDocumentLine(visibleLine);
        int offset = clamp(anchor.visualOffset(), 0, Math.max(0, end - start - 1));
        topLine = normalizeTopLine(clamp(start + offset, 0, maxTop()));
    }

    private CursorAnchor cursorAnchor() {
        return anchorAt(cursor.line(), cursor.column());
    }

    private CursorAnchor anchorAt(int visualLine, int column) {
        if (layout == null || layout.lineCount() == 0 || visibleToOriginal.isEmpty()) {
            return null;
        }
        int line = clamp(visualLine, 0, layout.lineCount() - 1);
        int docLine = clamp(layout.documentLineForVisualLine(line), 0, visibleToOriginal.size() - 1);
        int sourceLine = visibleToOriginal.get(docLine);
        int start = layout.visualLineForDocumentLine(docLine);
        return new CursorAnchor(sourceLine, line - start, column);
    }

    private void restoreCursor(CursorAnchor anchor) {
        Cursor resolved = resolveAnchor(anchor);
        cursor.moveTo(resolved.line(), resolved.column());
    }

    /** Resolves a source-line anchor to a clamped visual position in the current layout. */
    private Cursor resolveAnchor(CursorAnchor anchor) {
        Cursor resolved = new Cursor();
        if (layout == null || layout.lineCount() == 0) {
            return resolved;
        }
        if (anchor == null) {
            resolved.clampTo(layout, this::isPlaceholder);
            return resolved;
        }
        Integer visibleLine = originalToVisible.get(anchor.sourceLine());
        if (visibleLine == null) {
            Heading heading = headingAtOrBefore(anchor.sourceLine());
            if (heading != null) {
                visibleLine = originalToVisible.get(heading.lineIndex());
            }
        }
        int docLine = visibleLine == null ? 0 : visibleLine;
        int start = layout.visualLineForDocumentLine(docLine);
        int end = layout.visualLineEndForDocumentLine(docLine);
        int target = Math.min(start + Math.max(0, anchor.visualOffset()), Math.max(start, end - 1));
        while (target > start && isPlaceholder(target)) {
            target--;
        }
        resolved.moveTo(target, anchor.column());
        resolved.clampTo(layout, this::isPlaceholder);
        return resolved;
    }

    private int maxTop() {
        if (layout == null) {
            return 0;
        }
        return Math.max(0, layout.lineCount() - contentRows());
    }

    private int maxLeft() {
        if (layout == null) {
            return 0;
        }
        if (maxWidthLayout != layout) {
            maxWidthLayout = layout;
            maxWidth = layout.maxLineWidth();
        }
        return Math.max(0, maxWidth - Math.max(1, contentWidth));
    }

    private void horizontalReset() {
        leftColumn = 0;
        selection = null;
    }

    private int contentRows() {
        if (terminalRows > 0) {
            return Math.max(0, terminalRows - STATUS_ROWS);
        }
        Size size = terminal.getSize();
        return Math.max(0, size.getRows() - STATUS_ROWS);
    }

    private int contentLeft() {
        int columns = terminalColumns > 0 ? terminalColumns : Math.max(1, terminal.getSize().getColumns());
        return Math.max(0, (columns - Math.max(1, contentWidth)) / 2);
    }

    private boolean selectionIntersects(int line, int startColumn, int endColumn) {
        if (selection == null || layout == null) {
            return false;
        }
        int startLine = selection.startLine();
        int endLine = selection.endLine();
        if (line < startLine || line > endLine) {
            return false;
        }
        int from = line == startLine ? selection.startColumn() : 0;
        int to;
        if (line == endLine) {
            LayoutLine end = layout.lines().get(endLine);
            to = end.cellEndAt(selection.endColumn());
        } else {
            to = Integer.MAX_VALUE;
        }
        return startColumn < to && endColumn > from;
    }

    private void copySelection() throws IOException {
        if (layout == null || selection == null || selection.isEmpty()) {
            setMessage("nothing selected");
            dirty = true;
            return;
        }
        int endLine = selection.endLine();
        int endColumn = layout.lines().get(endLine).cellEndAt(selection.endColumn());
        String text = layout.textInRange(
                selection.startLine(),
                selection.startColumn(),
                endLine,
                endColumn);
        if (text.isEmpty()) {
            setMessage("nothing selected");
            dirty = true;
            return;
        }
        Clipboard.Result result = clipboard.copy(text);
        if (result.copied()) {
            setMessage("selection; " + result.message() + " (" + result.chars() + " chars)");
        } else {
            setMessage("selection; " + result.message());
        }
        dirty = true;
    }

    private void copyAll() throws IOException {
        String text = layout == null ? "" : layout.allText();
        Clipboard.Result result = clipboard.copy(text);
        if (result.copied()) {
            setMessage("document; " + result.message() + " (" + result.chars() + " chars)");
        } else {
            setMessage("document; " + result.message());
        }
        dirty = true;
    }

    private void toggleMouse() {
        if (mouseEnabled) {
            terminal.trackMouse(Terminal.MouseTracking.Off);
            mouseEnabled = false;
            setMessage("mouse capture: off (terminal selection available)");
        } else if (terminal.hasMouseSupport()) {
            mouseEnabled = terminal.trackMouse(Terminal.MouseTracking.Button);
            setMessage(mouseEnabled ? "mouse capture: on" : "mouse tracking unavailable");
        } else {
            setMessage("mouse tracking unavailable");
        }
        dirty = true;
    }

    private String capabilityNote() {
        List<String> notes = new ArrayList<>();
        if (!osc66 && !Osc66Support.detect().enabled()) {
            notes.add("no OSC 66 sizing");
        }
        String clipboardNote = clipboard.shortNote();
        if (!clipboardNote.isEmpty()) {
            notes.add(clipboardNote);
        }
        return String.join("; ", notes);
    }

    private void setMessage(String text) {
        setMessage(text, 2_500);
    }

    private void setMessage(String text, long durationMillis) {
        message = text == null ? "" : text;
        messageUntil = System.currentTimeMillis() + durationMillis;
    }

    private void restoreTerminal() {
        if (terminal == null) {
            return;
        }
        try {
            if (mouseEnabled) {
                terminal.trackMouse(Terminal.MouseTracking.Off);
            }
            restoreAutoWrap();
            terminal.puts(Capability.cursor_visible);
            cursorShown = false;
            if (altScreen) {
                terminal.puts(Capability.exit_ca_mode);
            }
            terminal.flush();
        } catch (RuntimeException ignored) {
        }
        try {
            terminal.close();
        } catch (IOException ignored) {
        }
    }

    private void disableAutoWrap() {
        if (terminal.getStringCapability(Capability.exit_am_mode) != null) {
            terminal.puts(Capability.exit_am_mode);
            autoWrapDisabled = true;
        }
    }

    private void restoreAutoWrap() {
        if (!autoWrapDisabled) {
            return;
        }
        if (terminal.getStringCapability(Capability.enter_am_mode) != null) {
            terminal.puts(Capability.enter_am_mode);
        }
        autoWrapDisabled = false;
    }

    private void openDebugLog() throws IOException {
        if (debugInputPath == null) {
            return;
        }
        Path parent = debugInputPath.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        debugLog = Files.newBufferedWriter(
                debugInputPath,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE);
    }

    private void logEvent(InputEvent event) {
        if (debugLog == null) {
            return;
        }
        try {
            debugLog.write(Long.toString(System.currentTimeMillis()));
            debugLog.write(' ');
            debugLog.write(event.toString());
            debugLog.newLine();
            debugLog.flush();
        } catch (IOException ignored) {
        }
    }

    private void closeDebugLog() {
        if (debugLog == null) {
            return;
        }
        try {
            debugLog.close();
        } catch (IOException ignored) {
        }
    }

    private void pollWatchedFile(long now) {
        if (!watch || now < nextWatchPoll) {
            return;
        }
        nextWatchPoll = now + WATCH_POLL_MILLIS;
        FileStamp current = FileStamp.of(sourcePath);
        if (!current.equals(observedStamp)) {
            // Editors often save in several steps (truncate+write, or write+rename): wait until
            // the file stops changing before reloading.
            observedStamp = current;
            changePending = true;
            changeSeenAt = now;
            return;
        }
        if (changePending && now - changeSeenAt >= WATCH_SETTLE_MILLIS && !searchPrompt) {
            changePending = false;
            reload(true);
        }
    }

    private void reload(boolean automatic) {
        dirty = true;
        if (sourcePath == null) {
            setMessage("reload unavailable: document was read from stdin");
            return;
        }
        String markdown;
        try {
            markdown = Files.readString(sourcePath, StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            if (!automatic || !sourceMissing) {
                setMessage("file missing; showing last version", 6000);
            }
            sourceMissing = true;
            return;
        } catch (IOException | RuntimeException e) {
            setMessage("reload failed (" + e.getClass().getSimpleName() + "); showing last version", 6000);
            return;
        }
        boolean restored = sourceMissing;
        sourceMissing = false;
        if (automatic && markdown.equals(document.source())) {
            if (restored) {
                setMessage("file restored");
            }
            return;
        }
        applyDocument(new MarkdownService(tableStyle).parse(markdown, document.title()));
        setMessage(automatic ? "reloaded: file changed on disk" : "reloaded");
    }

    /**
     * Swaps in a reloaded document while keeping the reader's place: cursor, viewport, selection,
     * current search match and folds are carried over through source-line anchors.
     */
    private void applyDocument(MarkdownDocument next) {
        int[] lineMap = ReloadMapper.mapLines(lineTexts(document), lineTexts(next));
        CursorAnchor cursorAnchor = remap(cursorAnchor(), lineMap);
        ViewportAnchor viewportAnchor = viewportAnchor();
        if (viewportAnchor != null) {
            viewportAnchor = new ViewportAnchor(
                    mapLine(lineMap, viewportAnchor.sourceLine()), viewportAnchor.visualOffset());
        }
        CursorAnchor selectionAnchor = null;
        CursorAnchor selectionCursor = null;
        if (selection != null) {
            selectionAnchor = remap(anchorAt(selection.anchorLine(), selection.anchorColumn()), lineMap);
            selectionCursor = remap(anchorAt(selection.cursorLine(), selection.cursorColumn()), lineMap);
        }
        CursorAnchor hitAnchor = null;
        if (searchIndex >= 0 && searchIndex < searchHits.size()) {
            SearchHit hit = searchHits.get(searchIndex);
            hitAnchor = remap(anchorAt(hit.line(), hit.startColumn()), lineMap);
        }
        Set<Integer> folds = ReloadMapper.mapFolds(headings, foldedHeadings, next.headings(), lineMap);

        document = next;
        headings = next.headings();
        foldedHeadings.clear();
        foldedHeadings.addAll(folds);
        rebuildView();
        mousePressLine = -1;
        tocSelection = clamp(tocSelection, 0, Math.max(0, visibleHeadings.size() - 1));
        linkSelection = clamp(linkSelection, 0, Math.max(0, linkRefs.size() - 1));
        if (layout == null) {
            selection = null;
            return;
        }
        layout = layoutEngine.layout(viewDocument, new LayoutOptions(Math.max(1, contentWidth), wrap, osc66, !osc66));
        restoreViewport(viewportAnchor);
        restoreCursor(cursorAnchor);
        topLine = normalizeTopLine(clamp(topLine, 0, maxTop()));
        leftColumn = clamp(leftColumn, 0, maxLeft());
        if (selectionAnchor != null && selectionCursor != null) {
            Cursor anchor = resolveAnchor(selectionAnchor);
            Cursor end = resolveAnchor(selectionCursor);
            selection = new Selection(anchor.line(), anchor.column());
            selection.extendTo(end.line(), end.column());
        } else {
            selection = null;
        }
        searchHits = searchQuery.isEmpty() ? List.of() : SearchIndex.find(layout, searchQuery);
        if (searchHits.isEmpty()) {
            searchIndex = -1;
        } else if (hitAnchor != null) {
            Cursor target = resolveAnchor(hitAnchor);
            searchIndex = nearestHit(target.line(), target.column());
        } else {
            searchIndex = -1;
        }
        keepViewport = true;
        dirty = true;
    }

    private int nearestHit(int line, int column) {
        int best = 0;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 0; i < searchHits.size(); i++) {
            SearchHit hit = searchHits.get(i);
            long distance = Math.abs((long) hit.line() - line) * 100_000L + Math.abs(hit.startColumn() - column);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }

    private static List<String> lineTexts(MarkdownDocument source) {
        return source.lines().stream().map(dev.youssef.mdview.doc.DocLine::text).toList();
    }

    private static int mapLine(int[] lineMap, int line) {
        if (lineMap.length == 0) {
            return 0;
        }
        return lineMap[clamp(line, 0, lineMap.length - 1)];
    }

    private static CursorAnchor remap(CursorAnchor anchor, int[] lineMap) {
        if (anchor == null) {
            return null;
        }
        return new CursorAnchor(mapLine(lineMap, anchor.sourceLine()), anchor.visualOffset(), anchor.column());
    }

    /** Identity of the file on disk; any change (content, replace-by-rename, deletion) differs. */
    private record FileStamp(boolean exists, long modifiedNanos, long size, Object fileKey) {
        static FileStamp of(Path path) {
            try {
                BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class);
                return new FileStamp(
                        true,
                        attributes.lastModifiedTime().to(TimeUnit.NANOSECONDS),
                        attributes.size(),
                        attributes.fileKey());
            } catch (IOException | RuntimeException e) {
                return new FileStamp(false, 0, 0, null);
            }
        }
    }

    private record CursorAnchor(int sourceLine, int visualOffset, int column) {}

    private record ViewportAnchor(int sourceLine, int visualOffset) {}

    private record ScreenRow(AttributedString text, List<LinkRun> links, int textScale, boolean placeholder) {
        private static ScreenRow plain(AttributedString text) {
            return new ScreenRow(text, List.of(), 0, false);
        }

        private static ScreenRow plain(AttributedString text, int textScale) {
            return new ScreenRow(text, List.of(), textScale, false);
        }
    }

    private record LinkRun(int start, int end, String destination) {}

    private static int clamp(int value, int min, int max) {
        if (max < min) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}
