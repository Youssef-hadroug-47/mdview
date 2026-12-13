package dev.youssef.mdview.doc;

public record Style(
        int heading,
        boolean bold,
        boolean italic,
        boolean code,
        boolean strike,
        boolean link,
        String linkDestination,
        boolean quote,
        boolean marker,
        boolean dim) {

    public static final Style NORMAL = new Style(0, false, false, false, false, false, null, false, false, false);

    public Style withHeading(int level) {
        return new Style(level, bold, italic, code, strike, link, linkDestination, quote, marker, dim);
    }

    public Style withBold() {
        return new Style(heading, true, italic, code, strike, link, linkDestination, quote, marker, dim);
    }

    public Style withItalic() {
        return new Style(heading, bold, true, code, strike, link, linkDestination, quote, marker, dim);
    }

    public Style withCode() {
        return new Style(heading, bold, italic, true, strike, link, linkDestination, quote, marker, dim);
    }

    public Style withStrike() {
        return new Style(heading, bold, italic, code, true, link, linkDestination, quote, marker, dim);
    }

    public Style withLink(String destination) {
        return new Style(heading, bold, italic, code, strike, true, destination, quote, marker, dim);
    }

    public Style withQuote() {
        return new Style(heading, bold, italic, code, strike, link, linkDestination, true, marker, dim);
    }

    public Style withMarker() {
        return new Style(heading, bold, italic, code, strike, link, linkDestination, quote, true, dim);
    }

    public Style withDim() {
        return new Style(heading, bold, italic, code, strike, link, linkDestination, quote, marker, true);
    }
}
