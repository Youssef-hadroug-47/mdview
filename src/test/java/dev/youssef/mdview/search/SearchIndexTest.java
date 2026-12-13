package dev.youssef.mdview.search;

import static org.assertj.core.api.Assertions.assertThat;

import dev.youssef.mdview.doc.MarkdownDocument;
import dev.youssef.mdview.layout.LayoutDocument;
import dev.youssef.mdview.layout.LayoutEngine;
import dev.youssef.mdview.layout.LayoutOptions;
import dev.youssef.mdview.markdown.MarkdownService;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchIndexTest {
    private final MarkdownService markdown = new MarkdownService();
    private final LayoutEngine engine = new LayoutEngine();

    @Test
    void findsCaseInsensitiveMatchesAcrossLines() {
        MarkdownDocument document = markdown.parse("Hello world\n\nhello again\n", "search");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(40, true));

        List<SearchHit> hits = SearchIndex.find(layout, "hello");

        assertThat(hits).containsExactly(new SearchHit(0, 0, 5), new SearchHit(2, 0, 5));
    }

    @Test
    void reportsVisualColumnsForWideCharacters() {
        MarkdownDocument document = markdown.parse("你好世界\n", "wide");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(40, true));

        List<SearchHit> hits = SearchIndex.find(layout, "世界");

        assertThat(hits).containsExactly(new SearchHit(0, 4, 8));
    }

    @Test
    void returnsNoHitsForEmptyQuery() {
        MarkdownDocument document = markdown.parse("hello\n", "empty");
        LayoutDocument layout = engine.layout(document, new LayoutOptions(40, true));

        assertThat(SearchIndex.find(layout, "")).isEmpty();
    }
}
