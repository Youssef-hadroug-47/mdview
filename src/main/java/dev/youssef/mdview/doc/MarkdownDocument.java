package dev.youssef.mdview.doc;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public record MarkdownDocument(String title, String source, List<DocLine> lines) {
    public MarkdownDocument {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(source, "source");
        lines = List.copyOf(lines);
    }

    public List<Heading> headings() {
        List<Heading> headings = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            DocLine line = lines.get(i);
            int level = 0;
            StringBuilder text = new StringBuilder();
            for (Span span : line.spans()) {
                if (span.style().heading() > 0) {
                    if (level == 0) {
                        level = span.style().heading();
                    }
                    text.append(span.text());
                }
            }
            if (level > 0) {
                String label = text.toString().strip();
                headings.add(new Heading(level, label.isEmpty() ? "(untitled)" : label, i));
            }
        }
        return List.copyOf(headings);
    }

    public List<LinkRef> links() {
        List<LinkRef> links = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            List<Span> spans = lines.get(i).spans();
            for (int s = 0; s < spans.size(); s++) {
                Span span = spans.get(s);
                if (!span.style().link()) {
                    continue;
                }
                StringBuilder label = new StringBuilder(span.text());
                int next = s + 1;
                while (next < spans.size() && spans.get(next).style().link()) {
                    label.append(spans.get(next).text());
                    next++;
                }
                String destination = null;
                if (next < spans.size() && spans.get(next).style().dim()) {
                    destination = destinationFromDim(spans.get(next).text());
                }
                String cleanLabel = label.toString().strip();
                if (destination == null && isUrl(cleanLabel)) {
                    destination = cleanLabel;
                }
                if (destination != null && !destination.isBlank() && !cleanLabel.isEmpty()) {
                    links.add(new LinkRef(cleanLabel, destination, i));
                }
                s = next - 1;
            }
        }
        return List.copyOf(links);
    }

    private String destinationFromDim(String text) {
        String stripped = text.strip();
        if (stripped.startsWith("(") && stripped.endsWith(")") && stripped.length() > 2) {
            return stripped.substring(1, stripped.length() - 1).strip();
        }
        return null;
    }

    private boolean isUrl(String text) {
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        return lower.startsWith("http://")
                || lower.startsWith("https://")
                || lower.startsWith("mailto:");
    }
}
