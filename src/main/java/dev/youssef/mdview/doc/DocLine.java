package dev.youssef.mdview.doc;

import java.util.List;

/**
 * @param rule a thematic break ({@code ---}); the layout draws it as one row as wide as the
 *     available width, using the style of its first span.
 */
public record DocLine(List<Span> prefix, List<Span> spans, boolean literal, boolean rule) {
    public DocLine {
        prefix = List.copyOf(prefix);
        spans = List.copyOf(spans);
    }

    public DocLine(List<Span> prefix, List<Span> spans, boolean literal) {
        this(prefix, spans, literal, false);
    }

    public DocLine(List<Span> prefix, List<Span> spans) {
        this(prefix, spans, false, false);
    }

    public static DocLine blank() {
        return new DocLine(List.of(), List.of(), false, false);
    }

    public boolean isBlank() {
        if (literal || rule) {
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
