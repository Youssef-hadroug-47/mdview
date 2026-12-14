# mdview

Interactive terminal viewer for Markdown files: styled rendering, outline/TOC,
folding, search, cursor-first navigation, mouse selection and copy, safe links,
and OSC 8 / OSC 66 terminal extensions with automatic fallback.

## Build and run

Requires JDK 21 (and `python3` for the terminal regression matrix).

```bash
./gradlew clean build installDist
build/install/mdview/bin/mdview samples/demo.md
build/install/mdview/bin/mdview --dump samples/demo.md     # plain text, no escapes
build/install/mdview/bin/mdview --doctor --clipboard-test  # capability report
```

Press `?` inside the viewer for the full key reference.

## Reloading

- `r` reloads the file from disk.
- With watching on (the default), mdview reloads automatically when the file
  changes. It checks the file's size, modification time and inode every 200 ms,
  so in-place writes, atomic save-by-rename (vim, VS Code, ...), symlink
  targets and network filesystems are all detected. It waits for the file to
  stop changing for about 150 ms before reloading, so multi-step saves trigger
  one reload. Turn watching off with `--no-watch` or `watch = off`.
- A reload keeps your place:
  - the cursor and scroll position stay on the same source line, shifting with
    lines inserted or removed above them
  - the selection, the search query and the current match are kept
  - folded headings stay folded, matched by level and text
- If the file is deleted or unreadable, the last loaded version stays on screen
  with a status warning. It reloads automatically when the file comes back.
- Input read from stdin (`mdview -`) cannot be reloaded.

## Configuration

Config file: `$XDG_CONFIG_HOME/mdview/config.properties` (or
`~/.config/mdview/config.properties`), overridable with `--config PATH`.
One `key = value` per line; CLI options override config values; unknown keys and
invalid values produce a warning and are ignored.

Keys: `zoom` (narrow/normal/wide/full), `wrap`, `mouse`, `alt-screen`, `color`,
`osc8`, `osc66`, `theme` (auto/dark/light/mono), `table-style`, `fade`,
`background`, `watch`.

`table-style` (or `--table-style STYLE`) picks how tables are drawn: `rounded`
(default), `sharp`, `heavy`, `double`, `heavy-head`, `minimal`, `markdown` or
`ascii`. Run `mdview --preview-table-styles` to see a sample table in each.

```properties
zoom = wide
wrap = off
mouse = off
color = on
osc8 = on
theme = auto
table-style = rounded
```

## Terminal compatibility

`mdview --doctor` prints what was detected for the current terminal and why.
Every feature has a fallback, and every auto-detected one can be forced with
`--osc8`/`--no-osc8`, `--osc66`/`--no-osc66`, `--mouse`/`--no-mouse`,
`--color`/`--no-color`.

### Tested terminals

The entries marked "matrix" are exercised on every CI run by
`scripts/terminal_matrix.py` (`./gradlew terminalMatrix`), which drives the real
binary through a pty with the given `TERM`/environment. The tmux and GNU screen
rows run mdview inside a **real** multiplexer client and inject mouse reports
through it.

| Terminal | How tested | OSC 8 links | OSC 66 heading sizes | Clipboard (no native helper) | Mouse |
|---|---|---|---|---|---|
| kitty (`xterm-kitty`) | matrix + manual | yes | yes (H1 3x, H2 2x) | OSC 52 (kitty may prompt) | SGR |
| xterm / generic `xterm-256color` | matrix | yes | no | OSC 52, reported as *unverified* | SGR |
| VTE: GNOME Terminal, Tilix (`VTE_VERSION`) | matrix + manual | yes (VTE >= 0.50) | no | **unavailable**, needs `wl-copy`/`xclip` | SGR |
| tmux (`TMUX`, `screen-*`/`tmux-*`) | matrix, real tmux 3.4 | auto-on (needs tmux >= 3.4 to show) | no, disabled automatically | OSC 52 via `set-clipboard on`, *unverified* | SGR, with `mouse on` or `off` |
| GNU screen (`STY`, `screen-*`) | matrix, real screen 4.09 | off | no, disabled automatically | **unavailable** | SGR (tested on 4.09); legacy X10 on older builds |
| Linux console (`linux`) | matrix | off | no | unavailable | no mouse |
| `dumb` / non-interactive stdout | matrix | off | no | n/a | plain text dump |

Native clipboard helpers are always preferred when present: `wl-copy`
(Wayland), `xclip`/`xsel` (X11), `pbcopy` (macOS), `clip.exe` (WSL). The copy
status line only claims `copied` when a helper confirmed it.

### Known limitations

- **OSC 66 heading sizing** only works in kitty (and Ghostty when it sets
  `TERM_PROGRAM`). Inside tmux or screen it is turned off automatically even if
  the outer terminal is kitty: multiplexers drop OSC 66, and the heading text
  travels inside the escape. Headings then use bold/color styling.
- **tmux clipboard**: OSC 52 reaches the system clipboard only with
  `set -g set-clipboard on` and an outer terminal that accepts OSC 52 (tmux
  >= 3.2 may need `set -as terminal-features ',<outer-TERM>:clipboard'`). mdview
  cannot confirm delivery, so it reports `sent via OSC 52 (unverified)`.
- **GNU screen** has no OSC 52 and no OSC 8 passthrough. Copy reports
  `clipboard unavailable` unless a native helper is installed. Screen 4.09
  passes SGR mouse reports through. Older builds send legacy X10 reports, which
  mdview decodes (including drags) but which cannot address columns or rows past
  223.
- **VTE terminals** (GNOME Terminal, Tilix, ...) ignore OSC 52. Install
  `wl-copy` or `xclip` to copy.
- **Mouse capture** takes over terminal-native selection. Toggle it with `F2`
  (or `--no-mouse`/`mouse = off`) to select with the terminal itself or to use
  terminal-native OSC 8 clicks. While capture is on, links open with Ctrl+click.
- **tmux with `mouse on`**: mdview receives clicks, drags and wheel events
  because it requests mouse tracking. Shift-drag still uses tmux/terminal
  selection.
- **Apple Terminal**: no OSC 8 and no OSC 52.
- **Linux console / `dumb`**: no colors beyond the basic palette, no mouse, no
  hyperlinks. Non-interactive output falls back to a plain dump.
- Emoji width follows grapheme-cluster rules. Terminals that render some
  sequences (ZWJ families, flags) at a different width may show slight
  misalignment.

## Development and CI

```bash
./gradlew ci              # build + unit tests + installDist + terminal matrix
./gradlew terminalMatrix  # only the pty regression matrix
```

The tmux/screen cases are skipped when those tools are not installed. Set
`MDVIEW_MATRIX_REQUIRE_MUX=1` to make missing multiplexers a failure instead.
CI does this: `.github/workflows/ci.yml` installs tmux and screen on
Ubuntu 24.04 and runs `./gradlew ci`.
