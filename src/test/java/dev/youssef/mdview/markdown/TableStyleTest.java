package dev.youssef.mdview.markdown;

import static org.assertj.core.api.Assertions.assertThat;

import dev.youssef.mdview.doc.DocLine;
import dev.youssef.mdview.util.TextWidth;
import java.util.List;
import org.junit.jupiter.api.Test;

class TableStyleTest {
    private static final String TABLE = "| Name | Qty |\n| :--- | ---: |\n| a | 2 |\n| longer | 33 |\n";

    private static List<String> render(TableStyle style) {
        return new MarkdownService(style).parse(TABLE, "table").lines().stream()
                .map(DocLine::text)
                .filter(text -> !text.isBlank())
                .toList();
    }

    @Test
    void everyStyleDrawsRowsAndRulesOfEqualWidth() {
        for (TableStyle style : TableStyle.values()) {
            List<String> lines = render(style);
            int width = TextWidth.of(lines.get(0));
            assertThat(lines).as(style.id())
                    .allSatisfy(line -> assertThat(TextWidth.of(line)).as(style.id() + ": " + line).isEqualTo(width));
        }
    }

    @Test
    void roundedFramesTheTable() {
        assertThat(render(TableStyle.ROUNDED)).containsExactly(
                "╭────────┬─────╮",
                "│ Name   │ Qty │",
                "├────────┼─────┤",
                "│ a      │   2 │",
                "│ longer │  33 │",
                "╰────────┴─────╯");
    }

    @Test
    void wideCharactersKeepTheColumnsAligned() {
        String table = "| Status | Item |\n| --- | --- |\n| ✅ | 日本 |\n| ❤️ | ok |\n| ⭐⚡ | 🇫🇷 |\n";
        List<String> lines = new MarkdownService(TableStyle.ROUNDED).parse(table, "table").lines().stream()
                .map(DocLine::text)
                .filter(text -> !text.isBlank())
                .toList();
        assertThat(lines).containsExactly(
                "╭────────┬──────╮",
                "│ Status │ Item │",
                "├────────┼──────┤",
                "│ ✅     │ 日本 │",
                "│ ❤️     │ ok   │",
                "│ ⭐⚡   │ 🇫🇷   │",
                "╰────────┴──────╯");
    }

    @Test
    void minimalDropsTheOuterFrame() {
        assertThat(render(TableStyle.MINIMAL)).containsExactly(
                "Name   │ Qty",
                "───────┼────",
                "a      │   2",
                "longer │  33");
    }

    @Test
    void markdownDrawsPipeTable() {
        assertThat(render(TableStyle.MARKDOWN)).containsExactly(
                "| Name   | Qty |",
                "|--------|-----|",
                "| a      |   2 |",
                "| longer |  33 |");
    }

    @Test
    void parsesNamesLeniently() {
        assertThat(TableStyle.parse(" Heavy_Head ")).isEqualTo(TableStyle.HEAVY_HEAD);
        assertThat(TableStyle.parse("ascii")).isEqualTo(TableStyle.ASCII);
        assertThat(TableStyle.parse("fancy")).isNull();
        assertThat(TableStyle.names()).startsWith("rounded, ").contains("ascii");
    }
}
