package dev.youssef.mdview;

import dev.youssef.mdview.cli.ViewerCommand;
import picocli.CommandLine;

public final class Main {
    private Main() {}

    public static void main(String[] args) {
        int exitCode = new CommandLine(new ViewerCommand()).execute(args);
        System.exit(exitCode);
    }
}
