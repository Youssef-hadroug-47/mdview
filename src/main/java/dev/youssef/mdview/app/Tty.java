package dev.youssef.mdview.app;

import java.io.Console;

public final class Tty {
    private Tty() {}

    public static boolean isInteractive() {
        String term = System.getenv("TERM");
        if (term == null || term.isBlank() || term.equalsIgnoreCase("dumb")) {
            return false;
        }
        Console console = System.console();
        return console != null;
    }
}
