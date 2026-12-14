package dev.youssef.mdview.cli;

import dev.youssef.mdview.markdown.MarkdownService;
import dev.youssef.mdview.markdown.TableStyle;
import dev.youssef.mdview.render.DumpPrinter;
import java.io.PrintStream;

/** Prints the same sample table in every {@link TableStyle}, for {@code --preview-table-styles}. */
final class TableStylePreview {
    static final String SAMPLE = """
            | Style   | Left    | Center | Right |
            | :------ | :------ | :----: | ----: |
            | sample  | apples  |   ✓    |  1.50 |
            | another | pears   |   ✗    | 12.00 |
            """;

    private TableStylePreview() {}

    static void print(TableStyle current, PrintStream out) {
        out.println("Table styles (set with --table-style STYLE or table-style = STYLE in the config):");
        for (TableStyle style : TableStyle.values()) {
            out.println();
            out.println(style.id() + (style == current ? "  (current)" : "") + "  —  " + style.description());
            DumpPrinter.print(new MarkdownService(style).parse(SAMPLE, style.id()), 0, out);
        }
    }
}
