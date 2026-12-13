package dev.youssef.mdview.render;

import dev.youssef.mdview.doc.MarkdownDocument;
import dev.youssef.mdview.layout.LayoutDocument;
import dev.youssef.mdview.layout.LayoutEngine;
import dev.youssef.mdview.layout.LayoutOptions;
import java.io.PrintStream;

public final class DumpPrinter {
    private DumpPrinter() {}

    public static void print(MarkdownDocument document, int width, PrintStream out) {
        boolean wrap = width > 0;
        LayoutOptions options = new LayoutOptions(wrap ? width : 0, wrap);
        LayoutDocument layout = new LayoutEngine().layout(document, options);
        for (String line : layout.allText().split("\n", -1)) {
            out.println(line);
        }
    }
}
