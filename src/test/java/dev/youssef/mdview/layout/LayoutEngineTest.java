package dev.youssef.mdview.layout;

import static org.assertj.core.api.Assertions.assertThat;

import dev.youssef.mdview.doc.MarkdownDocument;
import dev.youssef.mdview.markdown.MarkdownService;
import org.junit.jupiter.api.Test;

class LayoutEngineTest {
    private final MarkdownService markdown = new MarkdownService();
    private final LayoutEngine engine = new LayoutEngine();

    @Test
    void wrapsParagraphsWithoutExceedingWidth() {
        MarkdownDocument document = markdown.parse(
                "one two three four five six seven eight nine ten", "wrap");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(12, true));

        assertThat(layout.lines()).isNotEmpty();
        assertThat(layout.lines()).allSatisfy(line -> assertThat(line.width()).isLessThanOrEqualTo(12));
        assertThat(layout.allText()).contains("one two").contains("ten");
    }

    @Test
    void wrapsWideCharactersByCellWidth() {
        MarkdownDocument document = markdown.parse("你好世界", "cjk");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(5, true));

        assertThat(layout.lines()).allSatisfy(line -> assertThat(line.width()).isLessThanOrEqualTo(5));
        assertThat(layout.allText().replace("\n", "")).isEqualTo("你好世界");
    }

    @Test
    void hardBreaksLongWords() {
        MarkdownDocument document = markdown.parse("abcdefghijklmnop", "long");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(5, true));

        assertThat(layout.lines()).allSatisfy(line -> assertThat(line.width()).isLessThanOrEqualTo(5));
        assertThat(layout.allText().replace("\n", "")).isEqualTo("abcdefghijklmnop");
    }

    @Test
    void noWrapKeepsOneLinePerDocumentLine() {
        MarkdownDocument document = markdown.parse("one two three four five", "nowrap");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(8, false));

        assertThat(layout.lines()).hasSize(1);
        assertThat(layout.maxLineWidth()).isGreaterThan(8);
    }

    @Test
    void literalCodeLinesAreNotWrappedOrStripped() {
        MarkdownDocument document = markdown.parse("```\n    indented code line\n```\n", "code");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(10, true));

        assertThat(layout.lines().stream().map(LayoutLine::text))
                .anyMatch(text -> text.equals("      indented code line"));
    }

    @Test
    void extractsTextRangeInVisualCoordinates() {
        MarkdownDocument document = markdown.parse("hello world", "range");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(20, true));

        assertThat(layout.textInRange(0, 0, 0, 5)).isEqualTo("hello");
        assertThat(layout.textInRange(0, 6, 0, 11)).isEqualTo("world");
    }

    @Test
    void wrapsEmojiGraphemeClustersAsSingleCells() {
        MarkdownDocument document = markdown.parse(
                "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66"
                        + "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66",
                "emoji");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(3, true));

        assertThat(layout.lines()).hasSize(2);
        assertThat(layout.lines()).allSatisfy(line -> assertThat(line.width()).isEqualTo(2));
    }

    @Test
    void mapsDocumentLinesToVisualLinesAfterWrapping() {
        MarkdownDocument document = markdown.parse(
                "one two three four five six\n\n## Target\n", "mapping");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(10, true));

        int visual = layout.visualLineForDocumentLine(2);
        assertThat(layout.lines().get(visual).text()).contains("Target");
        assertThat(layout.documentLineForVisualLine(visual)).isEqualTo(2);
    }

    @Test
    void scalesHeadingsWhenTextSizingEnabled() {
        MarkdownDocument document = markdown.parse("# Target\n", "scaled");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(80, true, true));

        assertThat(layout.lines()).hasSize(3);
        assertThat(layout.lines().get(0).width()).isEqualTo(18);
        assertThat(layout.lines().get(1).text()).isBlank();
        assertThat(layout.lines().get(2).text()).isBlank();
    }

    @Test
    void assignsThreeHeadingSizeTiers() {
        assertThat(LayoutEngine.headingScale(1)).isEqualTo(3);
        assertThat(LayoutEngine.headingScale(2)).isEqualTo(2);
        assertThat(LayoutEngine.headingScale(3)).isEqualTo(1);
        assertThat(LayoutEngine.headingScale(4)).isEqualTo(1);
        assertThat(LayoutEngine.headingScale(5)).isEqualTo(1);
        assertThat(LayoutEngine.headingScale(6)).isEqualTo(1);
    }

    @Test
    void indentsLowerHeadingLevels() {
        MarkdownDocument document = markdown.parse(
                "# One\n\n## Two\n\n### Three\n\n#### Four\n\n##### Five\n\n###### Six\n", "indent");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(80, true, true));

        assertThat(layout.lines().get(layout.visualLineForDocumentLine(0)).text()).isEqualTo("One");
        assertThat(layout.lines().get(layout.visualLineForDocumentLine(2)).text()).isEqualTo("Two");
        assertThat(layout.lines().get(layout.visualLineForDocumentLine(4)).text()).isEqualTo("  Three");
        assertThat(layout.lines().get(layout.visualLineForDocumentLine(6)).text()).isEqualTo("    Four");
        assertThat(layout.lines().get(layout.visualLineForDocumentLine(8)).text()).isEqualTo("      Five");
        assertThat(layout.lines().get(layout.visualLineForDocumentLine(10)).text()).isEqualTo("        Six");
    }

    @Test
    void indentsBodyTextUnderItsHeading() {
        MarkdownDocument document = markdown.parse(
                "# One\n\nbody one\n\n### Three\n\nbody three\n\n## Two\n\nbody two\n", "sections");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(80, true));

        assertThat(layout.lines().get(layout.visualLineForDocumentLine(2)).text()).isEqualTo("body one");
        assertThat(layout.lines().get(layout.visualLineForDocumentLine(6)).text()).isEqualTo("  body three");
        assertThat(layout.lines().get(layout.visualLineForDocumentLine(10)).text()).isEqualTo("body two");
    }

    @Test
    void doesNotScaleLinkedHeadings() {
        MarkdownDocument document = markdown.parse("# [Target](https://example.com)\n", "scaled");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(80, true, true));

        assertThat(LayoutEngine.textScale(document.lines().get(0))).isEqualTo(1);
        assertThat(layout.lines()).hasSize(1);
    }

    @Test
    void leavesHeadingsUnscaledWhenTextSizingDisabled() {
        MarkdownDocument document = markdown.parse("# Target\n", "scaled");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(80, true, false));

        assertThat(layout.lines()).hasSize(1);
        assertThat(layout.lines().get(0).width()).isEqualTo(6);
    }

    @Test
    void padsUnscaledH1ForItsPill() {
        MarkdownDocument document = markdown.parse("# One\n\n## Two\n", "pill");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(80, true, false, true));

        assertThat(layout.lines().get(layout.visualLineForDocumentLine(0)).text()).isEqualTo(" One ");
        assertThat(layout.lines().get(layout.visualLineForDocumentLine(2)).text()).isEqualTo("Two");
    }

    @Test
    void padsEveryWrappedRowOfALongH1() {
        MarkdownDocument document = markdown.parse("# alpha beta gamma\n", "pill");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(10, true, false, true));

        assertThat(layout.lines()).allSatisfy(line -> {
            assertThat(line.width()).isLessThanOrEqualTo(10);
            assertThat(line.text()).startsWith(" ").endsWith(" ");
        });
    }

    @Test
    void doesNotPadScaledH1() {
        MarkdownDocument document = markdown.parse("# One\n", "scaled");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(80, true, true, true));

        assertThat(layout.lines().get(0).text()).isEqualTo("One");
    }

    @Test
    void keepsWideTableRowsOnOneLine() {
        MarkdownDocument document = markdown.parse(
                "| a | b |\n|---|---|\n| " + "y".repeat(40) + " | z |\n", "table");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(20, true));

        assertThat(layout.lines()).hasSize(5);
        assertThat(layout.lines().get(3).text()).startsWith("│ yyyy").endsWith("│ z │");
    }

    @Test
    void drawsThematicBreakAsOneRowFillingTheWidth() {
        MarkdownDocument document = markdown.parse("text\n\n---\n\nmore\n", "rule");
        for (int width : new int[] {20, 60, 100}) {
            for (boolean wrap : new boolean[] {true, false}) {
                LayoutDocument layout = engine.layout(document, new LayoutOptions(width, wrap));
                int start = layout.visualLineForDocumentLine(2);

                assertThat(layout.visualLineEndForDocumentLine(2) - start).as("rows").isEqualTo(1);
                assertThat(layout.lines().get(start).text()).isEqualTo("─".repeat(width));
            }
        }
    }

    @Test
    void keepsThematicBreakInsideItsIndentAndQuote() {
        MarkdownDocument indented = markdown.parse("### Three\n\n---\n", "indent");
        LayoutDocument layout = engine.layout(indented, new LayoutOptions(40, true));
        String rule = layout.lines().get(layout.visualLineForDocumentLine(2)).text();
        assertThat(rule).isEqualTo("  " + "─".repeat(38));

        MarkdownDocument quoted = markdown.parse("> before\n>\n> ---\n", "quote");
        LayoutDocument quoteLayout = engine.layout(quoted, new LayoutOptions(40, true));
        assertThat(quoteLayout.lines()).allSatisfy(line -> assertThat(line.width()).isLessThanOrEqualTo(40));
        assertThat(quoteLayout.lines()).anySatisfy(line -> assertThat(line.text()).endsWith("──").hasSize(40));
    }

    @Test
    void keepsDefaultRuleWidthForUnboundedDump() {
        MarkdownDocument document = markdown.parse("---\n", "dump");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(0, false));

        assertThat(layout.lines()).anySatisfy(line -> assertThat(line.text()).isEqualTo("─".repeat(72)));
    }
}
