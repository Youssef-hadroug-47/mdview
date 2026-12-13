# mdview TODO

Last synced: 2026-12-13

Keep this file updated whenever a feature lands, changes scope, or is dropped.

## Current State

- M0 foundation and terminal viewer are complete.
- M2 reload is complete: `r` reload, automatic file watching (default on), and cursor/scroll/selection/search/fold preservation.
- M1 is in progress and implemented:
  - Heading outline/TOC with `t`.
  - Heading folding with `f` in content and `Space` in the outline.
  - Search prompt with `/`, `n`, `N`, and match highlighting.
  - Live search preview while typing, with `Esc` restoring the previous search and scroll position.
  - Heading-to-visual-line navigation.
  - Horizontal scrolling with soft wrap enabled.
  - Cursor-first navigation with a visible terminal cursor and automatic vertical/horizontal scrolling.
  - Cursor-driven folding, selection/copy, mouse click/drag, and wheel scrolling that keeps the cursor visible.
  - Folding and unfolding preserve the current viewport position instead of snapping the heading to the top.
  - OSC 66 headings use three sizes: H1=3x, H2=2x, H3-H6=1x; section text follows its heading indentation.
  - Modified arrow decoding for Shift+arrow selection and cursor movement.
  - Input reading runs on a background thread; pending events are coalesced per frame so held-arrow repeats stay responsive and stop when released.
  - Content rows, terminal size, and max line width are cached; cursor movement avoids redundant visibility work during input bursts.
  - Horizontal scroll state is part of the row-cache key so left/right arrows repaint shifted content.
  - Vim scrolling motions: `Ctrl+e`/`Ctrl+y` scroll one line, `Ctrl+f`/`Ctrl+b` page, `H`/`M`/`L` jump within the screen, and `0`/`$` go to line start/end.
  - Zooming in (`+`/`=`, and `z` when it narrows) turns soft wrap off so each source line stays on one row and overflows scroll horizontally; `w` restores wrapping.
  - `Ctrl+↑`/`Ctrl+↓` move the cursor one line and `Ctrl+←`/`Ctrl+→` move it eight cells; the viewport follows only when the cursor reaches an edge.
  - Launch fade-in is opt-in (`--fade` or `fade = yes`) and disabled by default; when enabled it resolves the terminal background (`background` config or `--background`) and fades toward the terminal default foreground, and it is skipped in mono/no-color mode.
  - Fade frames use deadline-based timing and start fully faded; the first keypress or a resize interrupts the fade without losing the event or painting at stale dimensions.
  - Terminal background/foreground probes run only when a fade will actually play, so `--no-fade` and mono launches stay fast.
  - GFM table sizing and left/center/right alignment.
  - Grapheme-aware Unicode layout for emoji, flags, skin tones, and combining marks.
  - Custom row painter replacing JLine `Display` to avoid emoji width corruption.
  - Link overlay with `o`, safe link activation, and native clipboard helpers with truthful OSC 52 fallback.
  - OSC 8 hyperlink display for safe link cells, with `--no-osc8` fallback.
  - OSC 8 auto-detection from terminal environment, with CLI/config override.
  - OSC 66 heading text sizing with conservative H1-H3 scales and fallback.
  - Scaled-heading rows are cleared before repaint so overlays, zoom, and folding do not leave stale text.
  - Headings containing links stay unscaled so layout and OSC 8 rendering remain consistent.
  - Ctrl+click link activation from the document viewport.
  - Config file loading with CLI precedence.
  - Config warnings for unknown keys and invalid values.
  - Theme palettes: auto, dark, light, and mono, with CLI/config selection.
  - Relative local links resolve against the source directory and copy as absolute paths.
  - Clipboard support prefers `wl-copy`, `xclip`/`xsel`, `pbcopy`, or `clip.exe`; VTE/GNOME Terminal OSC 52 is detected as unsupported.
  - Copy status is truthful: native success says `copied via <helper>`, unknown terminals say `sent via OSC 52 (unverified)`, and unsupported terminals report the install hint.
  - Startup status and `--doctor` report missing clipboard support and unavailable OSC 66 sizing.
  - CLI help documents config format; `--doctor` reports config/theme state.
  - `scripts/terminal_matrix.py` runs a 68-case pty capability/interaction matrix, including real tmux and GNU screen sessions (skipped locally when not installed, required in CI).
  - Legacy X10 mouse reports (older GNU screen builds) decode drag motion and modifiers, so drag selection works without SGR 1006.
  - OSC 66 heading sizing is disabled automatically inside tmux/screen, even when `KITTY_WINDOW_ID` leaks from an outer kitty.
  - `./gradlew ci` and `.github/workflows/ci.yml` run build, unit tests, installDist, and the terminal matrix.
  - README.md documents tested terminals, the capability table, and known limitations.
- Test suite: 116 tests passing.
- JLine terminfo warnings (e.g. `xterm-kitty` over SSH without kitty terminfo) are silenced so no stack trace reaches the screen; covered by `unknown-terminfo-no-trace`.
- Latest verification: `./gradlew clean build installDist` passes; pty smoke, live-search preview, heading folding, cursor navigation, viewport-stable folding/search/outline, keyboard/drag/shift selection copy, mouse click/wheel, horizontal scrolling, held-arrow release behavior, resize, config, link, OSC 8 auto-detection, OSC 52, VTE clipboard helper/unavailable, and doctor checks pass. Held-arrow rendering now averages about 5 ms per frame.

## M1 Checklist

### Viewer Navigation

- [x] Heading outline/TOC overlay.
- [x] TOC keyboard navigation and heading jumps.
- [x] Search prompt with next/previous match.
- [x] Search highlighting for current and other matches.
- [x] Horizontal scrolling for long literal/code lines.
- [x] Reading-width zoom presets.
- [x] Soft-wrap toggle.
- [x] Live/incremental search preview while typing.
- [x] `Esc` restores the previous search/scroll state.
- [x] Heading folding/collapse.
- [x] Fold state reflected in the outline and viewport layout.
- [x] Cursor-first line/cell navigation, `g`/`G`, `Home`/`End`, and page movement.
- [x] Vim scrolling motions: `Ctrl+e`/`Ctrl+y`, `Ctrl+f`/`Ctrl+b`, `H`/`M`/`L`, and `0`/`$`, documented in the help overlay.
- [x] `Ctrl+↑`/`Ctrl+↓` and `Ctrl+←`/`Ctrl+→` move the cursor first, with edge-following viewport scrolling.
- [x] Automatic vertical and horizontal scrolling to keep the cursor visible.
- [x] Terminal cursor rendering with placeholder-row skipping and overlay hiding.
- [x] Cursor-driven `f` folding from the nearest heading at or above.
- [x] Folding/unfolding preserves the viewport; headings do not jump to the top.
- [x] Heading levels use three OSC 66 sizes (H1=3x, H2=2x, H3-H6=1x) plus section indentation.
- [x] Cursor-anchored selection, Shift+arrow extension, and copy.
- [x] Mouse click placement, drag selection, wheel scrolling, and left-gutter clicks.

### Rendering

- [x] Styled Markdown document model.
- [x] Safe ANSI/OSC/control/bidi sanitization.
- [x] GFM table column sizing and alignment.
- [x] Unicode grapheme-cluster width handling.
- [x] Custom absolute-position row painter with clear-to-EOL.
- [x] Auto-wrap disable/restore around the TUI session.
- [x] Change-only row repainting.
- [x] OSC 8 hyperlink rendering for safe link cells.
- [x] Automatic OSC 8 detection from terminal environment with explicit CLI/config override.
- [x] `--no-osc8` and `osc8` config fallback to plain styled links.
- [x] OSC 8 capability detection and automatic fallback.
- [x] OSC 66 text-sizing protocol for scaled heading levels.
  - [x] Probe/detect OSC 66 support without affecting unsupported terminals.
  - [x] Map H1-H6 to conservative scale factors and row heights.
  - [x] Teach layout/painter about scaled glyph dimensions and occupied rows.
  - [x] Keep search, selection, mouse, and horizontal-scroll coordinates correct.
  - [x] Fall back to the current bold/color heading styles when OSC 66 is unavailable.
  - [x] Clear occupied heading rows before repainting scaled text.
  - [x] Keep linked headings on the unscaled path for OSC 8 compatibility.
- [x] Configurable themes/palettes beyond color/mono.
- [x] Light/dark palette selection.
- [x] Fade-in text effect on CLI launch with `--fade`/`--no-fade` (opt-in, off by default), `background` config/`--background`, terminal background detection, terminal default-foreground targeting, and interrupt-safe input/resize handling.

### Links

- [x] Link extraction with labels and destinations.
- [x] `o` links overlay with keyboard navigation.
- [x] Safe opening for `http`, `https`, and `mailto`.
- [x] Reject `file:`, `javascript:`, `data:`, relative, and unsupported schemes.
- [x] Clipboard fallback when no desktop opener is available.
- [x] Native clipboard helpers (`wl-copy`, `xclip`/`xsel`, `pbcopy`, `clip.exe`) with OSC 52 fallback.
- [x] Truthful copy status without false `copied` claims on unsupported terminals.
- [x] `y` copies the selected link through the clipboard helper or OSC 52 fallback.
- [x] Startup capability note for missing OSC 66 sizing and clipboard support.
- [x] Ctrl+click link activation while mouse capture is on.
- [x] OSC 8 clickable links in the viewport (Ctrl+click; `F2` enables terminal-native clicks).
- [x] Relative-link resolution against the source file.
  - [x] Only regular files inside the source directory are resolved.
  - [x] Path traversal and symlink escapes are rejected.
  - [x] Local links are copied instead of auto-opened.

### Configuration

- [x] `--config PATH`.
- [x] Default config at `$XDG_CONFIG_HOME/mdview/config.properties` or `~/.config/mdview/config.properties`.
- [x] Keys: `zoom`, `wrap`, `mouse`, `alt-screen`, `color`, `osc8`, `osc66`, `theme`.
- [x] CLI options override config values.
- [x] Invalid config values are ignored.
- [x] Explicitly missing config file is an error.
- [x] Config warnings for invalid keys/values.
- [x] Theme configuration.
- [x] Document config format in user-facing help/docs.

### Terminal Compatibility

- [x] `--doctor` capability report.
- [x] `xterm-kitty`, `xterm-256color`, `screen-256color`, `linux`, and `dumb` pty smoke checks.
- [x] Graceful plain dump for non-interactive/dumb terminals.
- [x] Automated terminal-matrix regression script.
  - [x] Run with `python3 scripts/terminal_matrix.py` or `./gradlew terminalMatrix`.
  - [x] Covers kitty, xterm, VTE, screen/tmux, linux, and dumb fallback.
- [x] Document tested terminals and known limitations (README.md, Terminal compatibility).
- [x] Validate mouse and clipboard behavior inside real tmux and screen sessions.
  - [x] Matrix drives a real tmux client (mouse on/off click, wheel, drag + OSC 52 into tmux buffer and outer terminal) and a real screen session (click, wheel, drag selection, truthful clipboard-unavailable).
  - [x] Legacy X10 mouse drag/modifier decoding fixed (older screen builds and legacy terminals).
  - [x] OSC 66 auto-disabled inside tmux/screen.
  - [x] Validated locally against tmux 3.4 and GNU screen 4.09.01: 57/57 with `MDVIEW_MATRIX_REQUIRE_MUX=1` (both negotiate SGR mouse; tmux delivers OSC 52 to its buffer and the outer terminal; screen reports clipboard unavailable).

### Verification

- [x] Clean Gradle build.
- [x] 116 JUnit tests passing.
- [x] Pty key-sweep check for display corruption.
- [x] Pty link overlay, copy, OSC 8 output, and Ctrl+click activation check.
- [x] Pty OSC 8 auto-detection/fallback check.
- [x] Pty OSC 66 heading-scaling check.
- [x] Kitty OSC 66 help, outline, zoom, fold, and 100-action artifact stress check.
- [x] Kitty theme palette, config, and CLI override check.
- [x] Pty relative-link resolution and OSC 52 copy check.
- [x] `--help` config format and `--doctor` config/theme output check.
- [x] Terminal matrix: 68/68 pty checks passing, including real tmux/screen sessions and M2 reload/watch, including vim scroll/screen motions, Ctrl+arrow cursor movement, zoom-in/zoom-cycle no-wrap, fade default-off/options/input interrupt/resize, and invalid-background validation.
- [x] Pty cursor navigation, fold/search/outline, selection copy, mouse click, wheel, OSC 66 placeholder skipping, and resize cursor checks.
- [x] Pty live-search preview and cancel/commit check.
- [x] Pty heading fold/unfold and hidden-search check.
- [x] Pty config precedence/loading check.
- [x] Pty config warning check.
- [x] Doctor and OSC 52 check.
- [x] VTE/GNOME clipboard check with `xclip` and with no helper; verifies no false copy claim and no OSC 52 emission.
- [x] Add renderer/terminal regression coverage to CI (`./gradlew ci`, `.github/workflows/ci.yml`, `MDVIEW_MATRIX_REQUIRE_MUX=1`).

## M2

- [x] Reload current file with `r`.
  - [x] Status reports `reloaded`; stdin input reports that reload is unavailable.
  - [x] Missing/unreadable file keeps the last loaded version with a status warning.
- [x] File watching / automatic reload.
  - [x] On by default; `--[no-]watch` and `watch` config key.
  - [x] Stat polling (size, mtime, inode) every 200 ms with a 150 ms settle debounce; handles in-place writes, rename-saves, deletion and re-creation.
  - [x] Identical content is ignored; reloads wait while the search prompt is open.
- [x] Preserve cursor, scroll, selection, and search state across reload.
  - [x] Source-line anchors remapped through a prefix/suffix line diff (`ReloadMapper`).
  - [x] Current search match kept (nearest hit); folds kept by heading level/text.
- [x] Pty matrix: reload key, cursor/search/fold/selection preservation, auto-reload, rename-save, missing file, `--no-watch`, `watch = off`.

## Commands

```bash
./gradlew clean build installDist
build/install/mdview/bin/mdview samples/demo.md
build/install/mdview/bin/mdview --dump samples/demo.md
build/install/mdview/bin/mdview --doctor --clipboard-test
build/install/mdview/bin/mdview --no-osc8 samples/demo.md
```

Example config:

```properties
zoom = wide
watch = on
wrap = off
mouse = off
color = on
osc8 = on
theme = auto
```
