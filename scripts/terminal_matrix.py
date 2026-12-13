#!/usr/bin/env python3
import base64
import fcntl
import os
import pty
import select
import shutil
import signal
import struct
import subprocess
import sys
import tempfile
import termios
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BIN = Path(os.environ.get("MDVIEW_BIN", ROOT / "build/install/mdview/bin/mdview"))
DEMO = ROOT / "samples/demo.md"
CAPABILITY_KEYS = {
    "COLORFGBG",
    "COLORTERM",
    "DISPLAY",
    "FORCE_COLOR",
    "KITTY_WINDOW_ID",
    "NO_COLOR",
    "STY",
    "TERM_PROGRAM",
    "TMUX",
    "TMUX_PANE",
    "VTE_VERSION",
    "WAYLAND_DISPLAY",
    "WEZTERM_EXECUTABLE",
    "WSL_DISTRO_NAME",
    "WSL_INTEROP",
    "XDG_SESSION_TYPE",
}


# Set MDVIEW_MATRIX_REQUIRE_MUX=1 (as CI does) to fail instead of skip when
# tmux or screen is missing, so multiplexer coverage cannot silently vanish.
REQUIRE_MUX = os.environ.get("MDVIEW_MATRIX_REQUIRE_MUX") == "1"
TMUX_BIN = shutil.which("tmux")
SCREEN_BIN = shutil.which("screen") or ""


class MatrixFailure(Exception):
    pass


class MatrixSkip(Exception):
    pass


def ensure_binary():
    if BIN.is_file():
        return
    subprocess.run([str(ROOT / "gradlew"), "-q", "installDist"], cwd=ROOT, check=True)


def environment(term, config_home, extra=None):
    env = {key: value for key, value in os.environ.items() if key not in CAPABILITY_KEYS}
    env.update(
        {
            "TERM": term,
            "LANG": "C.UTF-8",
            "LC_ALL": "C.UTF-8",
            "XDG_CONFIG_HOME": str(config_home),
        }
    )
    if extra:
        env.update(extra)
    return env


def spawn(command, env, rows, columns):
    master, slave = pty.openpty()
    fcntl.ioctl(slave, termios.TIOCSWINSZ, struct.pack("HHHH", rows, columns, 0, 0))
    pid = os.fork()
    if pid == 0:
        try:
            os.setsid()
            fcntl.ioctl(slave, termios.TIOCSCTTY, 0)
            os.dup2(slave, 0)
            os.dup2(slave, 1)
            os.dup2(slave, 2)
            os.close(master)
            os.close(slave)
            os.execvpe(command[0], command, env)
        except BaseException:
            os._exit(127)
    os.close(slave)
    os.set_blocking(master, False)
    return master, pid


def drain(master, seconds):
    data = bytearray()
    end = time.time() + seconds
    while time.time() < end:
        remaining = end - time.time()
        ready, _, _ = select.select([master], [], [], min(0.05, max(0, remaining)))
        if not ready:
            continue
        try:
            chunk = os.read(master, 65536)
        except OSError:
            break
        if not chunk:
            break
        data.extend(chunk)
    return bytes(data)


def drain_until(master, needle, timeout):
    data = bytearray()
    deadline = time.time() + timeout
    while time.time() < deadline:
        data.extend(drain(master, 0.02))
        if needle in data:
            break
    return bytes(data)


def run_pty(
    command,
    env,
    actions=(),
    rows=24,
    columns=80,
    timeout=6,
    initial_delay=0.8,
    action_delay=0.15,
    wait_for=None,
):
    master, pid = spawn(command, env, rows, columns)
    data = bytearray()
    if wait_for is not None:
        data.extend(drain_until(master, wait_for, 5.0))
    else:
        # Wait for the first painted frame so keys are never sent before raw
        # mode is active (the pty flushes pending input when it switches).
        data.extend(drain_until(master, b"mdview", 5.0))
    data.extend(drain(master, initial_delay))
    for action in actions:
        data.extend(drain(master, action_delay))
        if isinstance(action, bytes):
            try:
                os.write(master, action)
            except OSError:
                break
            continue
        if action[0] == "call":
            action[1]()
            continue
        if action[0] == "sleep":
            data.extend(drain(master, action[1]))
            continue
        if action[0] == "resize":
            _, new_rows, new_columns = action
            fcntl.ioctl(master, termios.TIOCSWINSZ, struct.pack("HHHH", new_rows, new_columns, 0, 0))
            try:
                os.kill(pid, signal.SIGWINCH)
            except ProcessLookupError:
                pass
    data.extend(drain(master, 0.3))
    for key in (b"\x1b", b"q"):
        try:
            os.write(master, key)
        except OSError:
            break
        data.extend(drain(master, 0.2))
    status = None
    deadline = time.time() + timeout
    while time.time() < deadline:
        done, child_status = os.waitpid(pid, os.WNOHANG)
        if done:
            status = child_status
            break
        data.extend(drain(master, 0.05))
    timed_out = status is None
    if timed_out:
        try:
            os.kill(pid, signal.SIGTERM)
        except ProcessLookupError:
            pass
        time.sleep(0.1)
        try:
            os.kill(pid, signal.SIGKILL)
        except ProcessLookupError:
            pass
        _, status = os.waitpid(pid, 0)
    data.extend(drain(master, 0.1))
    os.close(master)
    code = os.waitstatus_to_exitcode(status)
    return code, bytes(data), timed_out


def run_command(command, env, timeout=10):
    return subprocess.run(command, env=env, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=timeout)


def require(condition, message):
    if not condition:
        raise MatrixFailure(message)


def check_doctor(term, extra, osc8, osc66, config_home):
    result = run_command([str(BIN), "--doctor"], environment(term, config_home, extra))
    require(result.returncode == 0, f"doctor exited {result.returncode}")
    text = result.stdout.decode("utf-8", "replace")
    require(f"osc8: {osc8}" in text, f"expected osc8 {osc8}")
    require(f"osc66: {osc66}" in text, f"expected osc66 {osc66}")
    require(str(config_home) in text, "doctor did not use isolated config directory")


def check_dump(term, config_home):
    env = environment(term, config_home)
    result = subprocess.run(
        [str(BIN), str(DEMO)],
        env=env,
        stdin=subprocess.DEVNULL,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        timeout=10,
    )
    require(result.returncode == 0, f"dump exited {result.returncode}")
    require(b"mdview demo" in result.stdout, "dump missing document text")
    require(b"\x1b" not in result.stdout, "dump contains terminal escapes")


def check_interactive(term, extra, sample, config_home, actions, expected_exit=0, expect=None, forbid=None, args=()):
    env = environment(term, config_home, extra)
    code, output, timed_out = run_pty([str(BIN), *args, str(sample)], env, actions)
    require(not timed_out, "interactive process timed out")
    require(code == expected_exit, f"interactive exited {code}, expected {expected_exit}")
    text = output.decode("utf-8", "replace")
    require("Exception" not in text and "Traceback (most recent call last)" not in text, "interactive output contains a stack trace")
    for needle in expect or ():
        require(needle in text, f"missing output: {needle}")
    for needle in forbid or ():
        require(needle not in text, f"unexpected output: {needle}")
    return output


def check_osc52(sample, config_home):
    output = check_interactive(
        "xterm-256color",
        {},
        sample,
        config_home,
        [b"Y"],
        expect=("\x1b]52;c;",),
    )
    decoded = []
    for part in output.split(b"\x1b]52;c;")[1:]:
        payload = part.split(b"\x07", 1)[0].split(b"\x1b\\", 1)[0]
        try:
            decoded.append(base64.b64decode(payload).decode("utf-8", "replace"))
        except Exception:
            pass
    require(any("Matrix" in text for text in decoded), "OSC 52 payload missing document text")


def check_cursor_copy(sample, config_home):
    output = check_interactive(
        "xterm-256color",
        {},
        sample,
        config_home,
        [b"v", b"l", b"l", b"l", b"l", b"l", b"y"],
        expect=("\x1b]52;c;", "sel"),
    )
    decoded = []
    for part in output.split(b"\x1b]52;c;")[1:]:
        payload = part.split(b"\x07", 1)[0].split(b"\x1b\\", 1)[0]
        try:
            decoded.append(base64.b64decode(payload).decode("utf-8", "replace"))
        except Exception:
            pass
    require(any("Matrix" in text for text in decoded), "cursor selection payload missing Matrix")


def check_cursor_mouse(sample, config_home):
    check_interactive(
        "xterm-256color",
        {},
        sample,
        config_home,
        [b"\x1b[<0;1;2M", b"\x1b[<0;1;2m"],
        expect=("cur:2:1",),
    )


def check_cursor_shift_selection(sample, config_home):
    output = check_interactive(
        "xterm-256color",
        {},
        sample,
        config_home,
        [b"\x1b[1;2C"] * 5 + [b"y"],
        expect=("sel", "\x1b]52;c;"),
    )
    decoded = []
    for part in output.split(b"\x1b]52;c;")[1:]:
        payload = part.split(b"\x07", 1)[0].split(b"\x1b\\", 1)[0]
        try:
            decoded.append(base64.b64decode(payload).decode("utf-8", "replace"))
        except Exception:
            pass
    require(any("Matrix" in text for text in decoded), "shift selection payload missing Matrix")


def check_cursor_horizontal(long_sample, config_home):
    check_interactive(
        "xterm-256color",
        {},
        long_sample,
        config_home,
        [b"\x1b[F"],
        expect=("cur:1:180", "x:102/102", "-end"),
        args=("--no-wrap",),
    )


def check_zoom_in_no_wrap(long_sample, config_home):
    output = check_interactive(
        "xterm-256color",
        {},
        long_sample,
        config_home,
        [b"+", b"l", b"w", b"j"],
        expect=("reading width: narrow", "soft wrap: off", "soft wrap: on"),
    )
    text = output.decode("utf-8", "replace")
    before_wrap = text.split("soft wrap: on", 1)[0]
    after_wrap = text.rsplit("soft wrap: on", 1)[-1]
    require("x:0/" in before_wrap, "zoom-in did not stop wrapping the long line")
    require("x:" not in after_wrap, "soft wrap: on did not restore wrapping")


def check_zoom_cycle_no_wrap(long_sample, config_home):
    output = check_interactive(
        "xterm-256color",
        {},
        long_sample,
        config_home,
        [b"z", b"z", b"z", b"l"],
        expect=("reading width: narrow", "soft wrap: off"),
    )
    require(b"x:0/" in output, "zoom cycle to narrow did not stop wrapping the long line")


def check_cursor_drag(sample, config_home):
    output = check_interactive(
        "xterm-256color",
        {},
        sample,
        config_home,
        [b"\x1b[<0;2;1M", b"\x1b[<32;7;1M", b"\x1b[<0;7;1m", b"y"],
        expect=("sel", "\x1b]52;c;"),
    )
    decoded = []
    for part in output.split(b"\x1b]52;c;")[1:]:
        payload = part.split(b"\x07", 1)[0].split(b"\x1b\\", 1)[0]
        try:
            decoded.append(base64.b64decode(payload).decode("utf-8", "replace"))
        except Exception:
            pass
    require(any("Matrix" in text for text in decoded), "mouse drag payload missing Matrix")


def check_resize(sample, config_home):
    output = check_interactive(
        "xterm-256color",
        {},
        sample,
        config_home,
        [b"j", ("resize", 32, 100)],
        expect=("mdview", "cur:"),
    )
    require(b"\x1b[2J" in output, "resize did not clear and redraw the screen")


def check_mouse(sample, config_home):
    check_interactive(
        "xterm-256color",
        {},
        sample,
        config_home,
        [b"\x1bOQ"],
        expect=("mouse capture: off",),
    )


def check_fade_default_off(sample, config_home):
    code, output, timed_out = run_pty(
        [str(BIN), str(sample)],
        environment("xterm-256color", config_home),
    )
    text = output.decode("utf-8", "replace")
    require(not timed_out, "default fade check timed out")
    require(code == 0, f"default fade check exited {code}")
    require("\x1b]10;?" not in text and "\x1b]11;?" not in text, "fade probes ran without --fade")


def check_invalid_background(sample, config_home):
    check_interactive(
        "xterm-256color",
        {},
        sample,
        config_home,
        [],
        expected_exit=2,
        expect=("invalid background",),
        args=("--background", "not-a-color"),
    )


def check_fade_input(sample, config_home):
    code, output, timed_out = run_pty(
        [str(BIN), "--fade", str(sample)],
        environment("xterm-256color", config_home),
        [b"j"],
        initial_delay=0.0,
        action_delay=0.0,
        wait_for=b"cur:1:1",
    )
    text = output.decode("utf-8", "replace")
    require(not timed_out, "fade input test timed out")
    require(code == 0, f"fade input test exited {code}")
    require("cur:2:1" in text, "input did not interrupt the fade-in")


def check_fade_resize(sample, config_home):
    code, output, timed_out = run_pty(
        [str(BIN), "--fade", str(sample)],
        environment("xterm-256color", config_home),
        [("resize", 32, 100)],
        initial_delay=0.0,
        action_delay=0.0,
        wait_for=b"cur:1:1",
    )
    text = output.decode("utf-8", "replace")
    require(not timed_out, "fade resize test timed out")
    require(code == 0, f"fade resize test exited {code}")
    require("\x1b[2J" in text, "resize during fade did not clear and redraw")


def decode_osc52(output):
    decoded = []
    for part in output.split(b"\x1b]52;c;")[1:]:
        payload = part.split(b"\x07", 1)[0].split(b"\x1b\\", 1)[0]
        try:
            decoded.append(base64.b64decode(payload).decode("utf-8", "replace"))
        except Exception:
            pass
    return decoded


def check_x10_mouse_drag(sample, config_home):
    # Legacy X10 reports (no SGR 1006), as sent by GNU screen 4.x: drag must
    # extend the selection instead of acting as a series of fresh presses.
    def x10(flags, column, row):
        return b"\x1b[M" + bytes([32 + flags, 32 + column, 32 + row])

    output = check_interactive(
        "xterm-256color",
        {},
        sample,
        config_home,
        [x10(0, 2, 1), x10(32, 7, 1), x10(3, 7, 1), b"y"],
        expect=("sel", "\x1b]52;c;"),
    )
    require(any("atrix" in text for text in decode_osc52(output)), "X10 drag payload missing selected text")


def mouse_report(sgr, flags, column, row, release=False):
    if sgr:
        return f"\x1b[<{flags};{column};{row}{'m' if release else 'M'}".encode()
    return b"\x1b[M" + bytes([32 + (3 if release else flags), 32 + column, 32 + row])


def require_tool(binary, name):
    if binary is None:
        if REQUIRE_MUX:
            raise MatrixFailure(f"{name} is not installed but MDVIEW_MATRIX_REQUIRE_MUX=1")
        raise MatrixSkip(f"{name} not installed")


class TmuxSession:
    """A real tmux server and client; mdview runs inside its only pane."""

    def __init__(self, work, config_home, mouse):
        require_tool(TMUX_BIN, "tmux")
        tmpdir = work / "tmux"
        tmpdir.mkdir(mode=0o700, exist_ok=True)
        conf = work / f"tmux-mouse-{'on' if mouse else 'off'}.conf"
        conf.write_text(
            "\n".join(
                [
                    "set -g escape-time 0",
                    "set -g status off",
                    f"set -g mouse {'on' if mouse else 'off'}",
                    "set -g set-clipboard on",
                    "set -g default-terminal screen-256color",
                    "set -as terminal-features ',xterm-256color:clipboard'",
                ]
            )
            + "\n",
            encoding="utf-8",
        )
        self.env = environment("xterm-256color", config_home, {"TMUX_TMPDIR": str(tmpdir)})
        self.base = [TMUX_BIN, "-L", f"mdview-matrix-{os.getpid()}", "-f", str(conf)]

    def command(self, inner):
        return [*self.base, "new-session", "-s", "matrix", *inner]

    def _run(self, *args):
        return subprocess.run([*self.base, *args], env=self.env, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=5)

    def capture(self):
        return self._run("capture-pane", "-p", "-t", "matrix").stdout.decode("utf-8", "replace")

    def paste_buffer(self):
        result = self._run("show-buffer")
        return result.stdout.decode("utf-8", "replace") if result.returncode == 0 else ""

    def cleanup(self):
        try:
            self._run("kill-server")
        except Exception:
            pass


class ScreenSession:
    """A real GNU screen session; mdview runs in window 0."""

    def __init__(self, work, config_home):
        require_tool(SCREEN_BIN, "screen")
        screendir = work / "screen"
        screendir.mkdir(mode=0o700, exist_ok=True)
        conf = work / "screenrc"
        conf.write_text("startup_message off\nhardstatus off\nterm screen-256color\n", encoding="utf-8")
        self.name = f"mdview-matrix-{os.getpid()}"
        self.hardcopy = work / "screen-hardcopy.txt"
        self.conf = conf
        self.env = environment("xterm-256color", config_home, {"SCREENDIR": str(screendir)})

    def command(self, inner):
        return [SCREEN_BIN, "-c", str(self.conf), "-S", self.name, *inner]

    def _run(self, *args):
        return subprocess.run([SCREEN_BIN, "-S", self.name, *args], env=self.env, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=5)

    def capture(self):
        self.hardcopy.unlink(missing_ok=True)
        self._run("-p", "0", "-X", "hardcopy", str(self.hardcopy))
        deadline = time.time() + 2.0
        while time.time() < deadline:
            if self.hardcopy.is_file() and self.hardcopy.stat().st_size > 0:
                time.sleep(0.05)
                return self.hardcopy.read_text(encoding="utf-8", errors="replace")
            time.sleep(0.05)
        return ""

    def paste_buffer(self):
        return ""

    def cleanup(self):
        try:
            self._run("-X", "quit")
        except Exception:
            pass


def run_mux(session, sample, actions, args=()):
    """Run mdview inside a real multiplexer attached to a pty.

    `actions` is a function receiving whether the multiplexer asked the outer
    terminal for SGR (1006) mouse reports, and returning the bytes to type.
    Returns (pane text after the actions, paste buffer, outer terminal bytes).
    """
    master, pid = spawn(session.command([str(BIN), *args, str(sample)]), session.env, 24, 80)
    outer = bytearray()
    try:
        deadline = time.time() + 8.0
        pane = ""
        while time.time() < deadline:
            outer.extend(drain(master, 0.1))
            pane = session.capture()
            if "mdview" in pane:
                break
        require("mdview" in pane, f"mdview never painted inside the multiplexer: {pane[-200:]!r}")
        outer.extend(drain(master, 0.5))
        sgr = b"\x1b[?1006h" in outer
        for action in actions(sgr):
            outer.extend(drain(master, 0.2))
            os.write(master, action)
        outer.extend(drain(master, 0.8))
        pane = session.capture()
        buffer = session.paste_buffer()
        for key in (b"\x1b", b"q"):
            try:
                os.write(master, key)
            except OSError:
                break
            outer.extend(drain(master, 0.2))
        exit_deadline = time.time() + 5.0
        while time.time() < exit_deadline:
            done, _ = os.waitpid(pid, os.WNOHANG)
            if done:
                pid = None
                break
            outer.extend(drain(master, 0.05))
        require("Exception" not in pane and "Traceback" not in pane, "multiplexer pane shows a stack trace")
        return pane, buffer, bytes(outer)
    finally:
        session.cleanup()
        if pid is not None:
            for sig in (signal.SIGTERM, signal.SIGKILL):
                try:
                    os.kill(pid, sig)
                except ProcessLookupError:
                    break
                time.sleep(0.1)
            try:
                os.waitpid(pid, 0)
            except ChildProcessError:
                pass
        os.close(master)


def status_line(pane):
    lines = [line for line in pane.splitlines() if "mdview" in line]
    return lines[-1] if lines else ""


def check_tmux_mouse_click(work, sample, config_home, mouse):
    session = TmuxSession(work, config_home, mouse)
    pane, _, _ = run_mux(session, sample, lambda sgr: [mouse_report(sgr, 0, 1, 2), mouse_report(sgr, 0, 1, 2, True)])
    require("cur:2:1" in status_line(pane), f"tmux (mouse {'on' if mouse else 'off'}) click did not move the cursor: {status_line(pane)!r}")


def check_tmux_mouse_wheel(work, scroll_sample, config_home):
    session = TmuxSession(work, config_home, True)
    pane, _, _ = run_mux(session, scroll_sample, lambda sgr: [mouse_report(sgr, 65, 20, 2)])
    require("cur:4:1" in status_line(pane), f"tmux wheel did not scroll: {status_line(pane)!r}")


def check_tmux_drag_copy(work, sample, config_home):
    session = TmuxSession(work, config_home, True)
    pane, buffer, outer = run_mux(
        session,
        sample,
        lambda sgr: [mouse_report(sgr, 0, 2, 1), mouse_report(sgr, 32, 7, 1), mouse_report(sgr, 0, 7, 1, True), b"y"],
    )
    status = status_line(pane)
    require("OSC 52" in status, f"tmux copy status not reported truthfully: {status!r}")
    require("atrix" in buffer, f"tmux set-clipboard did not receive the OSC 52 selection: {buffer!r}")
    require(
        any("atrix" in text for text in decode_osc52(outer)),
        "tmux did not forward OSC 52 to the outer terminal",
    )


def check_screen_mouse_click(work, sample, config_home):
    session = ScreenSession(work, config_home)
    pane, _, _ = run_mux(session, sample, lambda sgr: [mouse_report(sgr, 0, 1, 2), mouse_report(sgr, 0, 1, 2, True)])
    require("cur:2:1" in status_line(pane), f"screen click did not move the cursor: {status_line(pane)!r}")


def check_screen_mouse_wheel(work, scroll_sample, config_home):
    session = ScreenSession(work, config_home)
    pane, _, _ = run_mux(session, scroll_sample, lambda sgr: [mouse_report(sgr, 65, 20, 2)])
    require("cur:4:1" in status_line(pane), f"screen wheel did not scroll: {status_line(pane)!r}")


def check_screen_drag_select(work, sample, config_home):
    session = ScreenSession(work, config_home)
    pane, _, _ = run_mux(
        session,
        sample,
        lambda sgr: [mouse_report(sgr, 0, 2, 1), mouse_report(sgr, 32, 7, 1), mouse_report(sgr, 0, 7, 1, True)],
    )
    require("sel" in status_line(pane), f"screen drag did not create a selection: {status_line(pane)!r}")


def check_screen_clipboard_truthful(work, sample, config_home):
    session = ScreenSession(work, config_home)
    pane, _, outer = run_mux(session, sample, lambda sgr: [b"Y"])
    require("clipboard unavailable" in status_line(pane), f"screen copy did not report unavailable: {status_line(pane)!r}")
    require(b"\x1b]52;" not in outer, "screen session emitted OSC 52 despite reporting it unavailable")


RELOAD_BASE = "# Matrix\n\nalpha\n\n## Section\n\nbeta\n\n## Tail\n\nomega\n"


def reload_sample(work, name, text=RELOAD_BASE):
    path = work / f"{name}.md"
    path.write_text(text, encoding="utf-8")
    return path


def after_last(text, marker):
    require(marker in text, f"missing output: {marker}")
    return text.rsplit(marker, 1)[-1]


def check_reload_key(work, config_home):
    path = reload_sample(work, "reload-key")
    output = check_interactive(
        "xterm-256color",
        {},
        path,
        config_home,
        [("call", lambda: path.write_text(RELOAD_BASE + "\nreloaded-marker\n", encoding="utf-8")), b"r"],
        args=("--no-watch",),
    )
    after_last(output.decode("utf-8", "replace"), "reloaded")
    require(b"reloaded-marker" in output, "manual reload did not show the new content")


def check_reload_preserves_cursor(work, config_home):
    text = "".join(f"line {i}\n\n" for i in range(40))
    path = reload_sample(work, "reload-cursor", text)
    output = check_interactive(
        "xterm-256color",
        {},
        path,
        config_home,
        [b"j"] * 10
        + [("call", lambda: path.write_text("intro\n\n" + text, encoding="utf-8")), b"r", b"l", b"h"],
        args=("--no-watch",),
    )
    tail = after_last(output.decode("utf-8", "replace"), "reloaded")
    # Cursor was on "line 5" (visual line 11); two lines were inserted above it.
    require("cur:13:1" in tail, "cursor did not stay on the same source line across reload")


def check_reload_preserves_search(work, config_home):
    path = reload_sample(work, "reload-search")
    output = check_interactive(
        "xterm-256color",
        {},
        path,
        config_home,
        [b"/", b"o", b"m", b"e", b"g", b"a", b"\r"]
        + [("call", lambda: path.write_text("intro\n\nomega first\n\n" + RELOAD_BASE, encoding="utf-8")), b"r", b"l", b"h"],
        args=("--no-watch",),
    )
    tail = after_last(output.decode("utf-8", "replace"), "reloaded")
    # Two hits now; the current one must still be the original "omega" (the second hit).
    require("/omega 2/2" in tail, "search query/current match not preserved across reload")


def check_reload_preserves_fold(work, config_home):
    path = reload_sample(work, "reload-fold")
    output = check_interactive(
        "xterm-256color",
        {},
        path,
        config_home,
        [b"j", b"j", b"j", b"j", b"f"]
        + [("call", lambda: path.write_text("intro\n\n" + RELOAD_BASE, encoding="utf-8")), b"r", b"t"],
        expect=("folded: Section",),
        args=("--no-watch",),
    )
    tail = after_last(output.decode("utf-8", "replace"), "reloaded")
    require("▸ Section" in tail, "fold state not preserved across reload")


def check_reload_preserves_selection(work, config_home):
    path = reload_sample(work, "reload-selection")
    output = check_interactive(
        "xterm-256color",
        {},
        path,
        config_home,
        [b"j", b"j", b"v", b"l", b"l", b"l", b"l"]
        + [("call", lambda: path.write_text("intro\n\n" + RELOAD_BASE, encoding="utf-8")), b"r", b"y"],
        args=("--no-watch",),
    )
    copied = decode_osc52(output.split(b"reloaded", 1)[-1])
    require(any(text == "alpha" for text in copied), f"selection not preserved across reload: {copied!r}")


def check_watch_auto_reload(work, config_home):
    path = reload_sample(work, "watch-modify")
    output = check_interactive(
        "xterm-256color",
        {},
        path,
        config_home,
        [("call", lambda: path.write_text(RELOAD_BASE + "\nwatched-marker\n", encoding="utf-8")), ("sleep", 1.2)],
        expect=("reloaded: file changed on disk", "watched-marker"),
    )


def check_watch_rename_save(work, config_home):
    path = reload_sample(work, "watch-rename")

    def atomic_save():
        temporary = path.with_suffix(".tmp")
        temporary.write_text(RELOAD_BASE + "\nrenamed-marker\n", encoding="utf-8")
        os.replace(temporary, path)

    check_interactive(
        "xterm-256color",
        {},
        path,
        config_home,
        [("call", atomic_save), ("sleep", 1.2)],
        expect=("reloaded: file changed on disk", "renamed-marker"),
    )


def check_watch_missing_file(work, config_home):
    path = reload_sample(work, "watch-missing")
    output = check_interactive(
        "xterm-256color",
        {},
        path,
        config_home,
        [
            ("call", path.unlink),
            ("sleep", 1.2),
            ("call", lambda: path.write_text(RELOAD_BASE + "\nback-marker\n", encoding="utf-8")),
            ("sleep", 1.2),
        ],
        expect=("file missing; showing last version",),
    )
    tail = after_last(output.decode("utf-8", "replace"), "file missing")
    require("reloaded: file changed on disk" in tail and "back-marker" in tail, "recreated file was not reloaded")


def check_watch_disabled(work, config_home, args=(), config=None):
    path = reload_sample(work, f"watch-off-{len(args)}")
    home = config_home
    if config is not None:
        home = work / "watch-off-config"
        (home / "mdview").mkdir(parents=True, exist_ok=True)
        (home / "mdview" / "config.properties").write_text(config, encoding="utf-8")
    check_interactive(
        "xterm-256color",
        {},
        path,
        home,
        [("call", lambda: path.write_text(RELOAD_BASE + "\nignored-marker\n", encoding="utf-8")), ("sleep", 1.2)],
        forbid=("reloaded", "ignored-marker"),
        args=args,
    )


def main():
    ensure_binary()
    with tempfile.TemporaryDirectory(prefix="mdview-matrix-") as temporary:
        work = Path(temporary)
        config_home = work / "config"
        config_home.mkdir()
        long_sample = work / "long.md"
        long_sample.write_text("start-" + "x" * 170 + "-end\n", encoding="utf-8")
        scroll_sample = work / "scroll.md"
        scroll_sample.write_text("".join(f"line {i}\n\n" for i in range(40)), encoding="utf-8")
        sample = work / "matrix.md"
        sample.write_text(
            "# Matrix\n\n[Example](https://example.com)\n\n## Section\n\n"
            "alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu\n\n"
            "```java\nclass Matrix {}\n```\n\n## Tail\n\nomega\n",
            encoding="utf-8",
        )
        cases = [
            ("doctor-kitty", lambda: check_doctor("xterm-kitty", {"KITTY_WINDOW_ID": "1"}, "auto-on", "auto-on", config_home)),
            ("doctor-xterm", lambda: check_doctor("xterm-256color", {}, "auto-on", "auto-off", config_home)),
            ("doctor-vte", lambda: check_doctor("xterm-256color", {"VTE_VERSION": "5000"}, "auto-on", "auto-off", config_home)),
            ("doctor-screen", lambda: check_doctor("screen-256color", {}, "auto-off", "auto-off", config_home)),
            ("doctor-screen-tmux", lambda: check_doctor("screen-256color", {"TMUX": "/tmp/fake,1,0"}, "auto-on", "auto-off", config_home)),
            ("doctor-kitty-in-tmux", lambda: check_doctor("tmux-256color", {"TMUX": "/tmp/fake,1,0", "KITTY_WINDOW_ID": "1"}, "auto-on", "auto-off", config_home)),
            ("doctor-kitty-in-screen", lambda: check_doctor("screen-256color", {"STY": "1.pts-0.host", "KITTY_WINDOW_ID": "1"}, "auto-on", "auto-off", config_home)),
            ("unknown-terminfo-no-trace", lambda: check_interactive("xterm-kitty", {"KITTY_WINDOW_ID": "1", "TERMINFO": str(work / "no-terminfo"), "TERMINFO_DIRS": str(work / "no-terminfo")}, sample, config_home, [b"j"], expect=("cur:",), forbid=("WARNING", "at org.jline"))),
            ("doctor-linux", lambda: check_doctor("linux", {}, "auto-off", "auto-off", config_home)),
            ("doctor-dumb", lambda: check_doctor("dumb", {}, "auto-off", "auto-off", config_home)),
            ("dump-noninteractive", lambda: check_dump("xterm-256color", config_home)),
            ("interactive-kitty", lambda: check_interactive("xterm-kitty", {"KITTY_WINDOW_ID": "1"}, sample, config_home, [b"j", b"z", b"f", b"f", b"t", b"\x1b", b"?", b"?"], expect=("\x1b]66;s=",))),
            ("interactive-xterm", lambda: check_interactive("xterm-256color", {}, sample, config_home, [b"j", b"k", b"z", b"f", b"f"])),
            ("fade-options", lambda: check_interactive("xterm-256color", {}, sample, config_home, [], expect=("Matrix",), args=("--fade", "--background", "#101010"))),
            ("fade-default-off", lambda: check_fade_default_off(sample, config_home)),
            ("fade-input-interrupt", lambda: check_fade_input(sample, config_home)),
            ("fade-resize", lambda: check_fade_resize(sample, config_home)),
            ("invalid-background", lambda: check_invalid_background(sample, config_home)),
            ("interactive-screen-tmux", lambda: check_interactive("screen-256color", {"TMUX": "/tmp/fake,1,0"}, sample, config_home, [b"j", b"k"])),
            ("interactive-linux", lambda: check_interactive("linux", {}, sample, config_home, [b"j", b"k"])),
            ("interactive-dumb-fallback", lambda: check_interactive("dumb", {}, sample, config_home, [], expect=("Matrix",), forbid=("\x1b]66", "\x1b]8;;"))),
            ("osc8-output", lambda: check_interactive("xterm-kitty", {"KITTY_WINDOW_ID": "1"}, sample, config_home, [], expect=("\x1b]8;;",))),
            ("cursor-navigation", lambda: check_interactive("xterm-256color", {}, sample, config_home, [b"j"], expect=("cur:2:1",))),
            ("cursor-fold", lambda: check_interactive("xterm-256color", {}, sample, config_home, [b"j", b"j", b"j", b"j", b"f"], expect=("folded: Section",))),
            ("cursor-search-fold", lambda: check_interactive("xterm-256color", {}, sample, config_home, [b"/", b"S", b"e", b"c", b"t", b"i", b"o", b"n", b"\r", b"f"], expect=("folded: Section",))),
            ("cursor-outline", lambda: check_interactive("xterm-256color", {}, sample, config_home, [b"j", b"j", b"j", b"j", b"t", b"\r"], expect=("heading: Section",))),
            ("cursor-selection-copy", lambda: check_cursor_copy(sample, config_home)),
            ("cursor-shift-selection", lambda: check_cursor_shift_selection(sample, config_home)),
            ("cursor-mouse", lambda: check_cursor_mouse(sample, config_home)),
            ("cursor-mouse-drag", lambda: check_cursor_drag(sample, config_home)),
            ("cursor-horizontal", lambda: check_cursor_horizontal(long_sample, config_home)),
            ("zoom-in-no-wrap", lambda: check_zoom_in_no_wrap(long_sample, config_home)),
            ("zoom-cycle-no-wrap", lambda: check_zoom_cycle_no_wrap(long_sample, config_home)),
            ("vim-scroll-lines", lambda: check_interactive("xterm-256color", {}, scroll_sample, config_home, [b"\x05", b"\x05", b"\x05"], expect=("cur:4:1",))),
            ("vim-ctrl-cursor-lines", lambda: check_interactive("xterm-256color", {}, scroll_sample, config_home, [b"\x1b[1;5B", b"\x1b[1;5B", b"\x1b[1;5B"], expect=("cur:4:1",))),
            ("vim-ctrl-cursor-follow-vertical", lambda: check_interactive("xterm-256color", {}, scroll_sample, config_home, [b"\x1b[1;5B"] * 30, expect=("cur:31:1",))),
            ("vim-ctrl-cursor-horizontal", lambda: check_interactive("xterm-256color", {}, long_sample, config_home, [b"\x1b[1;5C", b"\x1b[1;5C", b"\x1b[1;5C"], expect=("x:0/102", "cur:1:25"), args=("--no-wrap",))),
            ("vim-ctrl-cursor-follow-horizontal", lambda: check_interactive("xterm-256color", {}, long_sample, config_home, [b"\x1b[1;5C"] * 10, expect=("x:3/102", "cur:1:81"), args=("--no-wrap",))),
            ("vim-ctrl-cursor-back", lambda: check_interactive("xterm-256color", {}, long_sample, config_home, [b"\x1b[1;5C", b"\x1b[1;5C", b"\x1b[1;5C", b"\x1b[1;5D", b"\x1b[1;5D", b"\x1b[1;5D"], expect=("x:0/102", "cur:1:1"), args=("--no-wrap",))),
            ("vim-screen-top", lambda: check_interactive("xterm-256color", {}, scroll_sample, config_home, [b"G", b"H"], expect=("cur:57:1",))),
            ("vim-screen-bottom", lambda: check_interactive("xterm-256color", {}, scroll_sample, config_home, [b"g", b"L"], expect=("cur:23:1",))),
            ("cursor-wheel", lambda: check_interactive("xterm-256color", {}, scroll_sample, config_home, [b"\x1b[<65;20;2M"], expect=("cur:4:1",))),
            ("cursor-osc66-placeholder", lambda: check_interactive("xterm-kitty", {"KITTY_WINDOW_ID": "1"}, sample, config_home, [b"j"], expect=("cur:4:1",))),
            ("osc52-copy", lambda: check_osc52(sample, config_home)),
            ("clipboard-vte-unavailable", lambda: check_interactive("xterm-256color", {"VTE_VERSION": "5000"}, sample, config_home, [b"Y"], expect=("clipboard unavailable",), forbid=("\x1b]52;c;",))),
            ("clipboard-unknown-unverified", lambda: check_interactive("xterm-256color", {}, sample, config_home, [b"Y"], expect=("sent via OSC 52 (unverified)", "\x1b]52;c;"))),
            ("note-vte-capabilities", lambda: check_interactive("xterm-256color", {"VTE_VERSION": "5000"}, sample, config_home, [], expect=("no OSC 66 sizing", "clipboard unavailable"))),
            ("resize-redraw", lambda: check_resize(sample, config_home)),
            ("mouse-toggle", lambda: check_mouse(sample, config_home)),
            ("reload-key", lambda: check_reload_key(work, config_home)),
            ("reload-preserves-cursor", lambda: check_reload_preserves_cursor(work, config_home)),
            ("reload-preserves-search", lambda: check_reload_preserves_search(work, config_home)),
            ("reload-preserves-fold", lambda: check_reload_preserves_fold(work, config_home)),
            ("reload-preserves-selection", lambda: check_reload_preserves_selection(work, config_home)),
            ("watch-auto-reload", lambda: check_watch_auto_reload(work, config_home)),
            ("watch-rename-save", lambda: check_watch_rename_save(work, config_home)),
            ("watch-missing-file", lambda: check_watch_missing_file(work, config_home)),
            ("watch-off-flag", lambda: check_watch_disabled(work, config_home, args=("--no-watch",))),
            ("watch-off-config", lambda: check_watch_disabled(work, config_home, config="watch = off\n")),
            ("mouse-x10-drag-copy", lambda: check_x10_mouse_drag(sample, config_home)),
            ("tmux-mouse-click", lambda: check_tmux_mouse_click(work, sample, config_home, True)),
            ("tmux-mouse-off-passthrough", lambda: check_tmux_mouse_click(work, sample, config_home, False)),
            ("tmux-mouse-wheel", lambda: check_tmux_mouse_wheel(work, scroll_sample, config_home)),
            ("tmux-drag-copy-osc52", lambda: check_tmux_drag_copy(work, sample, config_home)),
            ("screen-mouse-click", lambda: check_screen_mouse_click(work, sample, config_home)),
            ("screen-mouse-wheel", lambda: check_screen_mouse_wheel(work, scroll_sample, config_home)),
            ("screen-drag-select", lambda: check_screen_drag_select(work, sample, config_home)),
            ("screen-clipboard-truthful", lambda: check_screen_clipboard_truthful(work, sample, config_home)),
        ]
        failures = []
        skipped = []
        for name, case in cases:
            try:
                case()
                print(f"  ok   {name}", flush=True)
            except MatrixSkip as reason:
                skipped.append(name)
                print(f"  skip {name}: {reason}", flush=True)
            except Exception as error:
                failures.append((name, str(error)))
                print(f"  FAIL {name}: {error}", flush=True)
        print()
        total = len(cases) - len(skipped)
        summary = f"terminal matrix: {total - len(failures)}/{total} passed"
        if skipped:
            summary += f", {len(skipped)} skipped (install tmux/screen to run them)"
        print(summary)
        if failures:
            print("failures:")
            for name, error in failures:
                print(f"  {name}: {error}")
            return 1
        return 0


if __name__ == "__main__":
    sys.exit(main())
