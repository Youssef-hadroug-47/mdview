package dev.youssef.mdview.layout;

import dev.youssef.mdview.doc.DocLine;
import dev.youssef.mdview.doc.MarkdownDocument;
import dev.youssef.mdview.doc.Span;
import dev.youssef.mdview.doc.Style;
import dev.youssef.mdview.util.TextWidth;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class LayoutEngine {
    private static final int DEFAULT_RULE_WIDTH = 72;

    public LayoutDocument layout(MarkdownDocument document, LayoutOptions options) {
        int width = Math.max(1, options.width());
        List<LayoutLine> lines = new ArrayList<>();
        List<Integer> docLineStarts = new ArrayList<>();
        int sectionIndent = 0;
        for (DocLine line : document.lines()) {
            docLineStarts.add(lines.size());
            int scale = options.textSizing() ? Math.max(1, textScale(line)) : 1;
            int headingLevel = headingLevel(line);
            if (headingLevel > 0) {
                sectionIndent = headingIndent(headingLevel);
            }
            List<Cell> prefix = new ArrayList<>();
            if (sectionIndent > 0) {
                prefix.addAll(spaces(sectionIndent));
            }
            prefix.addAll(toCells(line.prefix(), scale));
            // Unscaled H1 is drawn as a coloured pill (glamour style); pad it so the background
            // extends one cell past the text on both sides.
            boolean pill = options.headingPadding() && !options.textSizing() && headingLevel == 1;
            if (line.rule()) {
                lines.add(rule(line, prefix, options.width()));
                continue;
            }
            List<Cell> content = toCells(line.spans(), scale);
            if (line.isBlank()) {
                lines.add(LayoutLine.empty());
                continue;
            }
            boolean literal = line.literal() || (options.textSizing() && headingLevel > 0);
            if (!options.wrap() || literal) {
                List<Cell> all = new ArrayList<>(prefix);
                all.addAll(pill ? padded(content) : content);
                lines.add(new LayoutLine(all));
                if (scale > 1) {
                    for (int i = 1; i < scale; i++) {
                        lines.add(LayoutLine.empty());
                    }
                }
                continue;
            }

            int prefixWidth = widthOf(prefix);
            int available = Math.max(1, width - prefixWidth - (pill ? 2 : 0));
            List<List<Cell>> wrapped = wrap(content, available);
            for (int i = 0; i < wrapped.size(); i++) {
                List<Cell> cells = new ArrayList<>();
                if (i == 0) {
                    cells.addAll(prefix);
                } else {
                    cells.addAll(spaces(prefixWidth));
                }
                cells.addAll(pill ? padded(wrapped.get(i)) : wrapped.get(i));
                lines.add(new LayoutLine(cells));
            }
            if (scale > 1) {
                for (int i = 1; i < scale; i++) {
                    lines.add(LayoutLine.empty());
                }
            }
        }
        return new LayoutDocument(lines, width, options.wrap(), docLineStarts);
    }

    /**
     * A thematic break is always exactly one row filling the width left after its prefix, wrap
     * on or off. Width 0 (unbounded dump) keeps a fixed {@link #DEFAULT_RULE_WIDTH}.
     */
    private LayoutLine rule(DocLine line, List<Cell> prefix, int width) {
        Style style = line.spans().isEmpty() ? Style.NORMAL : line.spans().get(0).style();
        int ruleWidth = width > 0 ? width - widthOf(prefix) : DEFAULT_RULE_WIDTH;
        List<Cell> cells = new ArrayList<>(prefix);
        for (int i = 0; i < Math.max(1, ruleWidth); i++) {
            cells.add(new Cell("─", style, 1));
        }
        return new LayoutLine(cells);
    }

    private static List<Cell> padded(List<Cell> content) {
        Cell pad = new Cell(" ", Style.NORMAL.withHeading(1), 1);
        List<Cell> cells = new ArrayList<>(content.size() + 2);
        cells.add(pad);
        cells.addAll(content);
        cells.add(pad);
        return cells;
    }

    private List<Cell> toCells(List<Span> spans, int scale) {
        List<Cell> cells = new ArrayList<>();
        for (Span span : spans) {
            String text = span.text();
            Style style = span.style();
            BreakIterator iterator = BreakIterator.getCharacterInstance(Locale.ROOT);
            iterator.setText(text);
            for (int start = iterator.first(), end = iterator.next(); end != BreakIterator.DONE; start = end, end = iterator.next()) {
                String cluster = text.substring(start, end);
                if (cluster.indexOf('\n') >= 0 || cluster.indexOf('\r') >= 0) {
                    continue;
                }
                if (cluster.equals("\t")) {
                    for (int j = 0; j < 4 * Math.max(1, scale); j++) {
                        cells.add(new Cell(" ", style, 1));
                    }
                    continue;
                }
                int width = TextWidth.ofGrapheme(cluster) * Math.max(1, scale);
                if (width == 0) {
                    if (!cells.isEmpty()) {
                        Cell last = cells.remove(cells.size() - 1);
                        cells.add(new Cell(last.text() + cluster, last.style(), last.width()));
                    }
                    continue;
                }
                cells.add(new Cell(cluster, style, width));
            }
        }
        return cells;
    }

    private List<List<Cell>> wrap(List<Cell> cells, int maxWidth) {
        List<List<Cell>> result = new ArrayList<>();
        List<Cell> line = new ArrayList<>();
        int lineWidth = 0;
        int lastSpace = -1;

        for (Cell cell : cells) {
            int width = cell.width();
            if (width == 0) {
                if (!line.isEmpty()) {
                    Cell last = line.remove(line.size() - 1);
                    line.add(new Cell(last.text() + cell.text(), last.style(), last.width()));
                }
                continue;
            }

            if (lineWidth + width > maxWidth) {
                if (lastSpace > 0) {
                    List<Cell> before = new ArrayList<>(line.subList(0, lastSpace));
                    List<Cell> after = stripLeading(new ArrayList<>(line.subList(lastSpace, line.size())));
                    result.add(trimTrailing(before));
                    List<List<Cell>> chunks = hardSplit(after, maxWidth);
                    for (int i = 0; i < chunks.size() - 1; i++) {
                        result.add(trimTrailing(chunks.get(i)));
                    }
                    line = chunks.isEmpty()
                            ? new ArrayList<>()
                            : new ArrayList<>(chunks.get(chunks.size() - 1));
                    lineWidth = widthOf(line);
                    lastSpace = lastSpaceIndex(line);
                } else {
                    List<List<Cell>> chunks = hardSplit(line, maxWidth);
                    for (int i = 0; i < chunks.size() - 1; i++) {
                        result.add(trimTrailing(chunks.get(i)));
                    }
                    line = chunks.isEmpty()
                            ? new ArrayList<>()
                            : new ArrayList<>(chunks.get(chunks.size() - 1));
                    lineWidth = widthOf(line);
                    lastSpace = lastSpaceIndex(line);
                }
            }

            if (!line.isEmpty() && lineWidth + width > maxWidth) {
                result.add(trimTrailing(line));
                line = new ArrayList<>();
                lineWidth = 0;
                lastSpace = -1;
            }

            if (line.isEmpty() && isSpace(cell)) {
                continue;
            }
            if (isSpace(cell) && lineWidth + width > maxWidth) {
                result.add(trimTrailing(line));
                line = new ArrayList<>();
                lineWidth = 0;
                lastSpace = -1;
                continue;
            }

            line.add(cell);
            lineWidth += width;
            if (isSpace(cell)) {
                lastSpace = line.size() - 1;
            }
        }

        if (!line.isEmpty()) {
            result.add(trimTrailing(line));
        }
        if (result.isEmpty()) {
            result.add(List.of());
        }
        return result;
    }

    private List<List<Cell>> hardSplit(List<Cell> cells, int maxWidth) {
        List<List<Cell>> chunks = new ArrayList<>();
        List<Cell> current = new ArrayList<>();
        int width = 0;
        for (Cell cell : cells) {
            int cellWidth = cell.width();
            if (!current.isEmpty() && width + cellWidth > maxWidth) {
                chunks.add(current);
                current = new ArrayList<>();
                width = 0;
            }
            current.add(cell);
            width += cellWidth;
        }
        if (!current.isEmpty()) {
            chunks.add(current);
        }
        return chunks;
    }

    private List<Cell> trimTrailing(List<Cell> cells) {
        int end = cells.size();
        while (end > 0 && isSpace(cells.get(end - 1))) {
            end--;
        }
        return new ArrayList<>(cells.subList(0, end));
    }

    private List<Cell> stripLeading(List<Cell> cells) {
        int start = 0;
        while (start < cells.size() && isSpace(cells.get(start))) {
            start++;
        }
        return new ArrayList<>(cells.subList(start, cells.size()));
    }

    private int lastSpaceIndex(List<Cell> cells) {
        for (int i = cells.size() - 1; i >= 0; i--) {
            if (isSpace(cells.get(i))) {
                return i;
            }
        }
        return -1;
    }

    private boolean isSpace(Cell cell) {
        return cell.text().isBlank();
    }

    private int widthOf(List<Cell> cells) {
        int width = 0;
        for (Cell cell : cells) {
            width += cell.width();
        }
        return width;
    }

    private List<Cell> spaces(int count) {
        List<Cell> cells = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            cells.add(new Cell(" ", Style.NORMAL, 1));
        }
        return cells;
    }

    public static int textScale(DocLine line) {
        int level = headingLevel(line);
        if (level <= 0) {
            return 0;
        }
        return hasLink(line) ? 1 : headingScale(level);
    }

    public static int headingScale(int level) {
        return switch (level) {
            case 1 -> 3;
            case 2 -> 2;
            default -> 1;
        };
    }

    public static int headingIndent(int level) {
        return switch (level) {
            case 3 -> 2;
            case 4 -> 4;
            case 5 -> 6;
            case 6 -> 8;
            default -> 0;
        };
    }

    private static boolean hasLink(DocLine line) {
        for (Span span : line.spans()) {
            if (span.style().link()) {
                return true;
            }
        }
        for (Span span : line.prefix()) {
            if (span.style().link()) {
                return true;
            }
        }
        return false;
    }

    private static int headingLevel(DocLine line) {
        for (Span span : line.spans()) {
            if (span.style().heading() > 0) {
                return span.style().heading();
            }
        }
        for (Span span : line.prefix()) {
            if (span.style().heading() > 0) {
                return span.style().heading();
            }
        }
        return 0;
    }

    private static boolean isHeading(DocLine line) {
        return headingLevel(line) > 0;
    }

}
