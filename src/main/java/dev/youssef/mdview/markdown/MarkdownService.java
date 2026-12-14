package dev.youssef.mdview.markdown;

import dev.youssef.mdview.doc.DocLine;
import dev.youssef.mdview.doc.MarkdownDocument;
import java.util.List;
import org.commonmark.Extension;
import org.commonmark.ext.autolink.AutolinkExtension;
import org.commonmark.ext.footnotes.FootnotesExtension;
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.ext.task.list.items.TaskListItemsExtension;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;

public final class MarkdownService {
    private final Parser parser;
    private final TableStyle tableStyle;

    public MarkdownService() {
        this(TableStyle.DEFAULT);
    }

    public MarkdownService(TableStyle tableStyle) {
        this.tableStyle = tableStyle == null ? TableStyle.DEFAULT : tableStyle;
        List<Extension> extensions = List.of(
                AutolinkExtension.create(),
                FootnotesExtension.create(),
                StrikethroughExtension.create(),
                TablesExtension.create(),
                TaskListItemsExtension.create());
        this.parser = Parser.builder().extensions(extensions).build();
    }

    public TableStyle tableStyle() {
        return tableStyle;
    }

    public MarkdownDocument parse(String markdown, String title) {
        Node ast = parser.parse(markdown);
        List<DocLine> lines = new StyledDocumentBuilder(tableStyle).build(ast);
        return new MarkdownDocument(title, markdown, lines);
    }
}
