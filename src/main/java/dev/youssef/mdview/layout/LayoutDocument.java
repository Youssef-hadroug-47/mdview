package dev.youssef.mdview.layout;

import java.util.List;

public record LayoutDocument(List<LayoutLine> lines, int width, boolean wrap, List<Integer> docLineStarts) {
    public LayoutDocument {
        lines = List.copyOf(lines);
        docLineStarts = List.copyOf(docLineStarts);
    }

    public LayoutDocument(List<LayoutLine> lines, int width, boolean wrap) {
        this(lines, width, wrap, List.of());
    }

    public int lineCount() {
        return lines.size();
    }

    public int visualLineForDocumentLine(int docLine) {
        if (docLineStarts.isEmpty()) {
            return 0;
        }
        int index = Math.max(0, Math.min(docLine, docLineStarts.size() - 1));
        return docLineStarts.get(index);
    }

    public int visualLineEndForDocumentLine(int docLine) {
        if (docLineStarts.isEmpty()) {
            return 0;
        }
        int index = Math.max(0, Math.min(docLine, docLineStarts.size() - 1));
        if (index + 1 < docLineStarts.size()) {
            return docLineStarts.get(index + 1);
        }
        return lines.size();
    }

    public int documentLineForVisualLine(int visualLine) {
        if (docLineStarts.isEmpty()) {
            return 0;
        }
        int line = Math.max(0, Math.min(visualLine, Math.max(0, lines.size() - 1)));
        int low = 0;
        int high = docLineStarts.size() - 1;
        int result = 0;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (docLineStarts.get(mid) <= line) {
                result = mid;
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        return result;
    }

    public int maxLineWidth() {
        int max = 0;
        for (LayoutLine line : lines) {
            max = Math.max(max, line.width());
        }
        return max;
    }

    public String allText() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(lines.get(i).trimmedText());
        }
        return sb.toString();
    }

    public String textInRange(int startLine, int startColumn, int endLine, int endColumn) {
        if (lines.isEmpty()) {
            return "";
        }
        int sl = Math.max(0, Math.min(startLine, lines.size() - 1));
        int el = Math.max(0, Math.min(endLine, lines.size() - 1));
        int sc = Math.max(0, startColumn);
        int ec = Math.max(0, endColumn);
        if (sl > el || (sl == el && sc > ec)) {
            int tl = sl;
            int tc = sc;
            sl = el;
            sc = ec;
            el = tl;
            ec = tc;
        }
        StringBuilder sb = new StringBuilder();
        for (int lineIndex = sl; lineIndex <= el; lineIndex++) {
            int from = lineIndex == sl ? sc : 0;
            int to = lineIndex == el ? ec : Integer.MAX_VALUE;
            if (lineIndex > sl) {
                sb.append('\n');
            }
            sb.append(lines.get(lineIndex).textRange(from, to).stripTrailing());
        }
        return sb.toString();
    }
}
