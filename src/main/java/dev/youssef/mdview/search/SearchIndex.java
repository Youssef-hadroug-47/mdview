package dev.youssef.mdview.search;

import dev.youssef.mdview.layout.LayoutDocument;
import dev.youssef.mdview.layout.Cell;
import dev.youssef.mdview.layout.LayoutLine;
import dev.youssef.mdview.util.TextWidth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SearchIndex {
    private SearchIndex() {}

    public static List<SearchHit> find(LayoutDocument layout, String query) {
        if (layout == null || query == null || query.isEmpty()) {
            return List.of();
        }
        String needle = query.toLowerCase(Locale.ROOT);
        List<SearchHit> hits = new ArrayList<>();
        for (int lineIndex = 0; lineIndex < layout.lines().size(); lineIndex++) {
            LayoutLine line = layout.lines().get(lineIndex);
            String text = line.text();
            String haystack = text.toLowerCase(Locale.ROOT);
            int from = 0;
            while (from <= haystack.length() - needle.length()) {
                int index = haystack.indexOf(needle, from);
                if (index < 0) {
                    break;
                }
                int start = columnAt(line, index);
                int end = Math.max(start + 1, endColumnAt(line, index + needle.length()));
                hits.add(new SearchHit(lineIndex, start, end));
                from = index + Math.max(1, needle.length());
            }
        }
        return List.copyOf(hits);
    }

    private static int columnAt(LayoutLine line, int charIndex) {
        int chars = 0;
        int column = 0;
        for (Cell cell : line.cells()) {
            int length = cell.text().length();
            if (charIndex <= chars) {
                return column;
            }
            if (charIndex < chars + length) {
                return column;
            }
            chars += length;
            column += cell.width();
        }
        return column;
    }

    private static int endColumnAt(LayoutLine line, int charIndex) {
        int chars = 0;
        int column = 0;
        for (Cell cell : line.cells()) {
            int length = cell.text().length();
            if (charIndex <= chars) {
                return column;
            }
            chars += length;
            column += cell.width();
            if (charIndex <= chars) {
                return column;
            }
        }
        return column;
    }
}
