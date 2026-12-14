package dev.youssef.mdview.markdown;

import dev.youssef.mdview.doc.DocLine;
import dev.youssef.mdview.doc.Span;
import dev.youssef.mdview.doc.Style;
import dev.youssef.mdview.util.AnsiSanitizer;
import dev.youssef.mdview.util.HtmlText;
import dev.youssef.mdview.util.TextWidth;
import java.util.ArrayList;
import java.util.List;
import org.commonmark.ext.footnotes.FootnoteDefinition;
import org.commonmark.ext.footnotes.FootnoteReference;
import org.commonmark.ext.footnotes.InlineFootnote;
import org.commonmark.ext.gfm.strikethrough.Strikethrough;
import org.commonmark.ext.gfm.tables.TableBlock;
import org.commonmark.ext.gfm.tables.TableCell;
import org.commonmark.ext.gfm.tables.TableRow;
import org.commonmark.ext.task.list.items.TaskListItemMarker;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.CustomBlock;
import org.commonmark.node.CustomNode;
import org.commonmark.node.Emphasis;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Link;
import org.commonmark.node.LinkReferenceDefinition;
import org.commonmark.node.ListItem;
import org.commonmark.node.Node;
import org.commonmark.node.OrderedList;
import org.commonmark.node.Paragraph;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.Text;
import org.commonmark.node.ThematicBreak;

public final class StyledDocumentBuilder {

    private final List<DocLine> lines = new ArrayList<>();
    private final TableStyle tableStyle;

    public StyledDocumentBuilder() {
        this(TableStyle.DEFAULT);
    }

    public StyledDocumentBuilder(TableStyle tableStyle) {
        this.tableStyle = tableStyle == null ? TableStyle.DEFAULT : tableStyle;
    }

    public List<DocLine> build(Node document) {
        for (Node child = document.getFirstChild(); child != null; child = child.getNext()) {
            renderBlock(child, "", Style.NORMAL, false);
        }
        return normalize(lines);
    }

    private void renderBlock(Node node, String prefix, Style base, boolean compact) {
        if (node instanceof Heading heading) {
            blankBefore();
            addInline(prefix, heading, base.withHeading(heading.getLevel()));
            blank();
        } else if (node instanceof Paragraph paragraph) {
            addInline(prefix, paragraph, base);
            if (!compact) {
                blank();
            }
        } else if (node instanceof BlockQuote quote) {
            if (!compact) {
                blankBefore();
            }
            for (Node child = quote.getFirstChild(); child != null; child = child.getNext()) {
                renderBlock(child, prefix + "│ ", base.withQuote(), compact);
            }
            if (!compact) {
                blank();
            }
        } else if (node instanceof BulletList list) {
            if (!compact) {
                blankBefore();
            }
            renderList(list, prefix, base, false, 1);
            if (!compact) {
                blank();
            }
        } else if (node instanceof OrderedList list) {
            if (!compact) {
                blankBefore();
            }
            renderList(list, prefix, base, true, orderedStart(list));
            if (!compact) {
                blank();
            }
        } else if (node instanceof FencedCodeBlock code) {
            if (!compact) {
                blankBefore();
            }
            renderCodeBlock(code.getLiteral(), code.getInfo(), prefix, base);
            if (!compact) {
                blank();
            }
        } else if (node instanceof IndentedCodeBlock code) {
            if (!compact) {
                blankBefore();
            }
            renderCodeBlock(code.getLiteral(), "", prefix, base);
            if (!compact) {
                blank();
            }
        } else if (node instanceof ThematicBreak) {
            blankBefore();
            lines.add(new DocLine(prefixSpans(prefix), List.of(new Span("─", base.withMarker())), false, true));
            blank();
        } else if (node instanceof HtmlBlock html) {
            blankBefore();
            String text = HtmlText.toText(html.getLiteral());
            for (String line : text.split("\n", -1)) {
                addLine(prefix, line, base.withDim());
            }
            blank();
        } else if (node instanceof TableBlock table) {
            if (!compact) {
                blankBefore();
            }
            renderTable(table, prefix, base);
            if (!compact) {
                blank();
            }
        } else if (node instanceof FootnoteDefinition footnote) {
            blankBefore();
            renderFootnote(footnote, prefix, base);
            blank();
        } else if (node instanceof LinkReferenceDefinition) {
        } else if (node instanceof ListItem item) {
            renderListItem(item, prefix, base, "• ");
        } else if (node instanceof CustomBlock) {
            for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
                renderBlock(child, prefix, base, compact);
            }
        } else {
            for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
                renderBlock(child, prefix, base, compact);
            }
        }
    }

    private int orderedStart(OrderedList list) {
        Integer start = list.getMarkerStartNumber();
        return start == null ? 1 : start;
    }

    private void renderList(Node list, String prefix, Style base, boolean ordered, int start) {
        int number = start;
        for (Node child = list.getFirstChild(); child != null; child = child.getNext()) {
            if (child instanceof ListItem item) {
                String marker = ordered ? (number++) + ". " : "• ";
                renderListItem(item, prefix, base, marker);
            }
        }
    }

    private void renderListItem(ListItem item, String prefix, Style base, String marker) {
        String itemPrefix = prefix + marker;
        String continuation = prefix + " ".repeat(TextWidth.of(marker));
        boolean first = true;
        for (Node child = item.getFirstChild(); child != null; child = child.getNext()) {
            if (first && child instanceof TaskListItemMarker task) {
                String taskMarker = task.isChecked() ? "☑ " : "☐ ";
                itemPrefix = prefix + taskMarker;
                continuation = prefix + " ".repeat(TextWidth.of(taskMarker));
                continue;
            }
            if (first && child instanceof Paragraph paragraph) {
                addInline(itemPrefix, paragraph, base);
                first = false;
            } else if (child instanceof BulletList nested) {
                renderList(nested, continuation, base, false, 1);
                first = false;
            } else if (child instanceof OrderedList nested) {
                renderList(nested, continuation, base, true, orderedStart(nested));
                first = false;
            } else if (child instanceof FencedCodeBlock code) {
                renderCodeBlock(code.getLiteral(), code.getInfo(), continuation, base);
                first = false;
            } else if (child instanceof IndentedCodeBlock code) {
                renderCodeBlock(code.getLiteral(), "", continuation, base);
                first = false;
            } else {
                renderBlock(child, continuation, base, true);
                first = false;
            }
        }
        if (first) {
            addLine(itemPrefix, "", base);
        }
    }

    private void renderCodeBlock(String literal, String info, String prefix, Style base) {
        String language = info == null ? "" : info.strip().split("\\s+", 2)[0];
        if (!language.isEmpty()) {
            addLine(prefix + "  ", language, base.withDim());
        }
        String[] codeLines = literal.split("\n", -1);
        int end = codeLines.length;
        if (end > 0 && codeLines[end - 1].isEmpty()) {
            end--;
        }
        for (int i = 0; i < end; i++) {
            addLiteralLine(prefix + "  ", codeLines[i], base.withCode());
        }
    }

    private void renderTable(TableBlock table, String prefix, Style base) {
        List<TableRow> rows = new ArrayList<>();
        collectRows(table, rows);
        if (rows.isEmpty()) {
            return;
        }
        List<List<TableCell>> tableCells = new ArrayList<>();
        int columns = 0;
        for (TableRow row : rows) {
            List<TableCell> cells = new ArrayList<>();
            for (Node child = row.getFirstChild(); child != null; child = child.getNext()) {
                if (child instanceof TableCell cell) {
                    cells.add(cell);
                }
            }
            tableCells.add(cells);
            columns = Math.max(columns, cells.size());
        }
        int[] widths = new int[columns];
        for (List<TableCell> cells : tableCells) {
            for (int column = 0; column < columns; column++) {
                List<Span> spans = column < cells.size()
                        ? inlineSpans(cells.get(column), base)
                        : List.of();
                widths[column] = Math.max(widths[column], spanWidth(spans));
            }
        }
        Style border = base.withMarker();
        addTableRule(prefix, tableStyle.topRule(widths), border);
        for (int row = 0; row < tableCells.size(); row++) {
            List<TableCell> cells = tableCells.get(row);
            List<Span> spans = new ArrayList<>();
            if (!tableStyle.rowStart().isEmpty()) {
                spans.add(new Span(tableStyle.rowStart(), border));
            }
            boolean header = false;
            for (int column = 0; column < columns; column++) {
                if (column > 0) {
                    spans.add(new Span(tableStyle.rowSeparator(), border));
                }
                TableCell cell = column < cells.size() ? cells.get(column) : null;
                header |= cell != null && cell.isHeader();
                Style cellStyle = cell != null && cell.isHeader() ? base.withBold() : base;
                List<Span> content = cell == null ? List.of() : inlineSpans(cell, cellStyle);
                int padding = Math.max(0, widths[column] - spanWidth(content));
                TableCell.Alignment alignment = cell == null ? TableCell.Alignment.LEFT : cell.getAlignment();
                int left = switch (alignment == null ? TableCell.Alignment.LEFT : alignment) {
                    case RIGHT -> padding;
                    case CENTER -> padding / 2;
                    default -> 0;
                };
                int right = padding - left;
                if (left > 0) {
                    spans.add(new Span(" ".repeat(left), cellStyle));
                }
                spans.addAll(content);
                if (right > 0) {
                    spans.add(new Span(" ".repeat(right), cellStyle));
                }
            }
            if (!tableStyle.rowEnd().isEmpty()) {
                spans.add(new Span(tableStyle.rowEnd(), border));
            }
            // Table rows are literal like code: soft-wrapping a row past the reading width would
            // split its cells and borders across lines; wide tables scroll horizontally instead.
            addLiteralSpans(prefix, spans);
            boolean lastHeader = header
                    && (row + 1 >= tableCells.size() || !isHeaderRow(tableCells.get(row + 1)));
            if (lastHeader) {
                addTableRule(prefix, tableStyle.headerRule(widths), border);
            }
        }
        addTableRule(prefix, tableStyle.bottomRule(widths), border);
    }

    private void addTableRule(String prefix, String rule, Style style) {
        if (rule != null) {
            addLiteralSpans(prefix, List.of(new Span(rule, style)));
        }
    }

    private static boolean isHeaderRow(List<TableCell> cells) {
        for (TableCell cell : cells) {
            if (cell.isHeader()) {
                return true;
            }
        }
        return false;
    }

    private List<Span> inlineSpans(Node parent, Style style) {
        List<Span> spans = new ArrayList<>();
        inlineChildren(parent, style, spans);
        return spans;
    }

    private int spanWidth(List<Span> spans) {
        int width = 0;
        for (Span span : spans) {
            width += TextWidth.of(span.text());
        }
        return width;
    }

    private void collectRows(Node node, List<TableRow> rows) {
        for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
            if (child instanceof TableRow row) {
                rows.add(row);
            } else {
                collectRows(child, rows);
            }
        }
    }

    private void renderFootnote(FootnoteDefinition footnote, String prefix, Style base) {
        String marker = "[^" + AnsiSanitizer.sanitize(footnote.getLabel()) + "] ";
        boolean first = true;
        for (Node child = footnote.getFirstChild(); child != null; child = child.getNext()) {
            if (first && child instanceof Paragraph paragraph) {
                addInline(prefix + marker, paragraph, base.withDim());
                first = false;
            } else {
                renderBlock(child, prefix + " ".repeat(TextWidth.of(marker)), base, true);
                first = false;
            }
        }
        if (first) {
            addLine(prefix + marker, "", base.withDim());
        }
    }

    private void addInline(String prefix, Node parent, Style style) {
        List<Span> spans = new ArrayList<>();
        inlineChildren(parent, style, spans);
        addSpans(prefix, spans);
    }

    private void inlineChildren(Node parent, Style style, List<Span> out) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNext()) {
            if (node instanceof Text text) {
                append(out, AnsiSanitizer.sanitize(text.getLiteral()), style);
            } else if (node instanceof Emphasis) {
                inlineChildren(node, style.withItalic(), out);
            } else if (node instanceof StrongEmphasis) {
                inlineChildren(node, style.withBold(), out);
            } else if (node instanceof Code code) {
                append(out, AnsiSanitizer.sanitize(code.getLiteral()), style.withCode());
            } else if (node instanceof SoftLineBreak) {
                append(out, " ", style);
            } else if (node instanceof HardLineBreak) {
                append(out, "\n", style);
            } else if (node instanceof Link link) {
                String destination = AnsiSanitizer.sanitize(link.getDestination());
                int before = out.size();
                inlineChildren(node, style.withLink(destination.isBlank() ? null : destination), out);
                if (out.size() == before && !destination.isBlank()) {
                    append(out, destination, style.withLink(destination));
                } else if (!destination.isBlank()) {
                    append(out, " (" + destination + ")", style.withDim());
                }
            } else if (node instanceof Image image) {
                String alt = plainText(image);
                String destination = AnsiSanitizer.sanitize(image.getDestination());
                append(out, "[image: " + (alt.isBlank() ? "no alt" : alt) + "]", style.withLink(destination.isBlank() ? null : destination));
                if (!destination.isBlank()) {
                    append(out, " (" + destination + ")", style.withDim());
                }
            } else if (node instanceof HtmlInline html) {
                append(out, HtmlText.toText(html.getLiteral()), style.withDim());
            } else if (node instanceof Strikethrough) {
                inlineChildren(node, style.withStrike(), out);
            } else if (node instanceof TaskListItemMarker marker) {
                append(out, marker.isChecked() ? "☑ " : "☐ ", style.withMarker());
            } else if (node instanceof FootnoteReference reference) {
                append(out, "[^" + AnsiSanitizer.sanitize(reference.getLabel()) + "]", style.withDim());
            } else if (node instanceof InlineFootnote) {
                append(out, "[", style.withDim());
                inlineChildren(node, style.withDim(), out);
                append(out, "]", style.withDim());
            } else if (node instanceof CustomNode) {
                inlineChildren(node, style, out);
            } else {
                inlineChildren(node, style, out);
            }
        }
    }

    private String plainText(Node node) {
        StringBuilder sb = new StringBuilder();
        collectPlainText(node, sb);
        return AnsiSanitizer.sanitize(sb.toString());
    }

    private void collectPlainText(Node node, StringBuilder sb) {
        for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
            if (child instanceof Text text) {
                sb.append(text.getLiteral());
            } else if (child instanceof Code code) {
                sb.append(code.getLiteral());
            } else if (child instanceof SoftLineBreak || child instanceof HardLineBreak) {
                sb.append(' ');
            } else {
                collectPlainText(child, sb);
            }
        }
    }

    private void addSpans(String prefix, List<Span> spans) {
        List<Span> current = new ArrayList<>();
        for (Span span : spans) {
            String text = span.text();
            int start = 0;
            for (int i = 0; i < text.length(); ) {
                int cp = text.codePointAt(i);
                if (cp == '\n') {
                    String chunk = text.substring(start, i);
                    if (!chunk.isEmpty()) {
                        append(current, chunk, span.style());
                    }
                    lines.add(new DocLine(prefixSpans(prefix), current));
                    current = new ArrayList<>();
                    start = i + 1;
                }
                i += Character.charCount(cp);
            }
            String tail = text.substring(start);
            if (!tail.isEmpty()) {
                append(current, tail, span.style());
            }
        }
        lines.add(new DocLine(prefixSpans(prefix), current));
    }

    private void addLine(String prefix, String text, Style style) {
        addSpans(prefix, List.of(new Span(text, style)));
    }

    private void addLiteralLine(String prefix, String text, Style style) {
        List<Span> spans = new ArrayList<>();
        if (text.isEmpty()) {
            spans.add(new Span("\u00A0", style));
        } else {
            spans.add(new Span(AnsiSanitizer.sanitize(text), style));
        }
        lines.add(new DocLine(prefixSpans(prefix), spans, true));
    }

    private void addLiteralSpans(String prefix, List<Span> spans) {
        lines.add(new DocLine(prefixSpans(prefix), spans, true));
    }

    private List<Span> prefixSpans(String prefix) {
        return prefix.isEmpty() ? List.of() : List.of(new Span(prefix, Style.NORMAL));
    }

    private void append(List<Span> spans, String text, Style style) {
        if (text.isEmpty()) {
            return;
        }
        if (!spans.isEmpty() && spans.get(spans.size() - 1).style().equals(style)) {
            Span last = spans.remove(spans.size() - 1);
            spans.add(new Span(last.text() + text, style));
        } else {
            spans.add(new Span(text, style));
        }
    }

    private void blankBefore() {
        if (!lines.isEmpty() && !lines.get(lines.size() - 1).isBlank()) {
            blank();
        }
    }

    private void blank() {
        if (lines.isEmpty() || !lines.get(lines.size() - 1).isBlank()) {
            lines.add(DocLine.blank());
        }
    }

    private List<DocLine> normalize(List<DocLine> input) {
        List<DocLine> out = new ArrayList<>();
        for (DocLine line : input) {
            boolean blank = line.isBlank();
            if (blank && (out.isEmpty() || out.get(out.size() - 1).isBlank())) {
                continue;
            }
            out.add(line);
        }
        while (!out.isEmpty() && out.get(out.size() - 1).isBlank()) {
            out.remove(out.size() - 1);
        }
        return List.copyOf(out);
    }
}
