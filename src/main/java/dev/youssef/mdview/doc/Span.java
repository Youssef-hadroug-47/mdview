package dev.youssef.mdview.doc;

import java.util.List;
import java.util.Objects;

public record Span(String text, Style style) {
    public Span {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(style, "style");
    }
}
