package dev.youssef.mdview.doc;

import java.util.List;

public record DocLine(List<Span> prefix, List<Span> spans, boolean literal) {
    public DocLine {
        prefix = List.copyOf(prefix);
        spans = List.copyOf(spans);
    }

    public DocLine(List<Span> prefix, List<Span> spans) {
        this(prefix, spans, false);
    }

    public static DocLine blank() {
        return new DocLine(List.of(), List.of(), false);
    }

    public boolean isBlank() {
        if (literal) {
            return false;
        }
        return prefix.stream().allMatch(s -> s.text().isBlank())
                && spans.stream().allMatch(s -> s.text().isBlank());
    }

    public String text() {
        StringBuilder sb = new StringBuilder();
        prefix.forEach(s -> sb.append(s.text()));
        spans.forEach(s -> sb.append(s.text()));
        return sb.toString();
    }
}
