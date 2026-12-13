package dev.youssef.mdview.markdown;

import static org.assertj.core.api.Assertions.assertThat;

import dev.youssef.mdview.doc.DocLine;
import dev.youssef.mdview.doc.Heading;
import dev.youssef.mdview.doc.LinkRef;
import dev.youssef.mdview.doc.MarkdownDocument;
import org.junit.jupiter.api.Test;

class MarkdownServiceTest {
    private final MarkdownService service = new MarkdownService();

    @Test
    void parsesAllHeadingLevels() {
        MarkdownDocument document = service.parse(
                "# one\n## two\n### three\n#### four\n##### five\n###### six\n", "headings");

        for (int level = 1; level <= 6; level++) {
            int expected = level;
            assertThat(document.lines().stream()
                            .flatMap(line -> line.spans().stream())
                            .anyMatch(span -> span.style().heading() == expected))
                    .as("heading level %s", level)
                    .isTrue();
        }
    }

    @Test
    void parsesInlineStyles() {
        MarkdownDocument document = service.parse(
                "A **bold** and *italic* and `code` and ~~gone~~.", "inline");

        assertThat(allSpans(document))
                .anyMatch(span -> span.text().contains("bold") && span.style().bold());
        assertThat(allSpans(document))
                .anyMatch(span -> span.text().contains("italic") && span.style().italic());
        assertThat(allSpans(document))
                .anyMatch(span -> span.text().contains("code") && span.style().code());
        assertThat(allSpans(document))
                .anyMatch(span -> span.text().contains("gone") && span.style().strike());
    }

    @Test
    void parsesTaskListMarkers() {
        MarkdownDocument document = service.parse("- [x] done\n- [ ] todo\n", "tasks");

        assertThat(document.lines().stream().map(DocLine::text))
                .anyMatch(text -> text.contains("☑ done"))
                .anyMatch(text -> text.contains("☐ todo"));
    }

    @Test
    void preservesCodeIndentationAsLiteralLines() {
        MarkdownDocument document = service.parse("```java\nclass A {\n    int x;\n}\n```\n", "code");

        assertThat(document.lines())
                .anyMatch(line -> line.literal() && line.text().equals("      int x;"));
    }

    @Test
    void rendersTableRows() {
        MarkdownDocument document = service.parse(
                "| A | B |\n| --- | --- |\n| one | two |\n", "table");

        assertThat(document.lines().stream().map(DocLine::text))
                .anyMatch(text -> text.contains("│ A") && text.contains("│ B"))
                .anyMatch(text -> text.contains("│ one") && text.contains("│ two"));
    }

    @Test
    void alignsTableCellsToColumnWidths() {
        MarkdownDocument document = service.parse(
                "| Name | Qty |\n| :--- | ---: |\n| a | 2 |\n| longer | 33 |\n", "table");

        assertThat(document.lines().stream().map(DocLine::text))
                .anyMatch(text -> text.equals("│ Name   │ Qty │"))
                .anyMatch(text -> text.equals("│ longer │  33 │"))
                .anyMatch(text -> text.equals("├────────┼─────┤"));
    }

    @Test
    void exposesHeadingOutline() {
        MarkdownDocument document = service.parse(
                "# One\n\ntext\n\n## Two\n", "outline");

        assertThat(document.headings())
                .extracting(Heading::level, Heading::text)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1, "One"),
                        org.assertj.core.groups.Tuple.tuple(2, "Two"));
    }

    @Test
    void includesLinkDestination() {
        MarkdownDocument document = service.parse("[site](https://example.com)\n", "link");

        assertThat(document.lines().stream().map(DocLine::text))
                .anyMatch(text -> text.contains("site") && text.contains("https://example.com"));
        assertThat(allSpans(document))
                .anyMatch(span -> "https://example.com".equals(span.style().linkDestination()));
    }

    @Test
    void exposesLinksWithDestinations() {
        MarkdownDocument document = service.parse(
                "[site](https://example.com) and <https://auto.test>\n", "links");

        assertThat(document.links())
                .extracting(LinkRef::label, LinkRef::destination, LinkRef::lineIndex)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("site", "https://example.com", 0),
                        org.assertj.core.groups.Tuple.tuple("https://auto.test", "https://auto.test", 0));
    }

    @Test
    void stripsTerminalEscapesFromContent() {
        MarkdownDocument document = service.parse("Hello \u001b[31mred\u001b[0m\n", "unsafe");

        assertThat(document.lines().stream().map(DocLine::text))
                .anyMatch(text -> text.contains("Hello red") && !text.contains("\u001b"));
    }

    private java.util.List<dev.youssef.mdview.doc.Span> allSpans(MarkdownDocument document) {
        return document.lines().stream().flatMap(line -> line.spans().stream()).toList();
    }
}
