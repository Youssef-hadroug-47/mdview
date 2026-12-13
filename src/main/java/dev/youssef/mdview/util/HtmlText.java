package dev.youssef.mdview.util;

import java.util.Map;

public final class HtmlText {
    private static final Map<String, String> ENTITIES = Map.of(
            "&amp;", "&",
            "&lt;", "<",
            "&gt;", ">",
            "&quot;", "\"",
            "&#39;", "'",
            "&apos;", "'",
            "&nbsp;", " ");

    private HtmlText() {}

    public static String toText(String html) {
        if (html == null || html.isEmpty()) {
            return "";
        }
        String withBreaks = html.replaceAll("(?i)<br\\s*/?>", "\n");
        String withoutTags = withBreaks.replaceAll("(?s)<[^>]*>", "");
        String decoded = decodeEntities(withoutTags);
        return AnsiSanitizer.sanitize(decoded);
    }

    private static String decodeEntities(String text) {
        String result = text;
        for (Map.Entry<String, String> entry : ENTITIES.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result.replaceAll("&#(\\d+);", " ")
                .replaceAll("&#[xX]([0-9a-fA-F]+);", " ");
    }
}
