package dev.youssef.mdview.render;

import static org.assertj.core.api.Assertions.assertThat;

import dev.youssef.mdview.doc.MarkdownDocument;
import dev.youssef.mdview.markdown.MarkdownService;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class DumpPrinterTest {
    @Test
    void printsPlainTextWithRequestedWidth() {
        MarkdownDocument document = new MarkdownService().parse("# Title\n\nHello world\n", "test");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);

        DumpPrinter.print(document, 5, out);

        String text = bytes.toString(StandardCharsets.UTF_8);
        assertThat(text).contains("Title");
        assertThat(text).contains("Hello");
        assertThat(text).contains("world");
        assertThat(text).doesNotContain("**").doesNotContain("#");
    }
}
