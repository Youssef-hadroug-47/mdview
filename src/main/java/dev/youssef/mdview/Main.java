package dev.youssef.mdview;

import dev.youssef.mdview.cli.ViewerCommand;
import java.util.logging.Level;
import java.util.logging.Logger;
import picocli.CommandLine;

public final class Main {
    /**
     * JLine logs through java.util.logging; with an unknown TERM (for example xterm-kitty over SSH
     * on a host without kitty's terminfo) it prints a WARNING with a full stack trace onto the
     * screen before falling back to built-in capabilities. Keep a strong reference so the level
     * is not lost when the logger is garbage-collected.
     */
    private static final Logger JLINE_LOGGER = Logger.getLogger("org.jline");

    private Main() {}

    public static void main(String[] args) {
        JLINE_LOGGER.setLevel(Level.OFF);
        int exitCode = new CommandLine(new ViewerCommand()).execute(args);
        System.exit(exitCode);
    }
}
