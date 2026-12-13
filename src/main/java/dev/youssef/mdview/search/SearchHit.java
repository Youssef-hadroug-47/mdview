package dev.youssef.mdview.search;

public record SearchHit(int line, int startColumn, int endColumn) {
    public boolean intersects(int line, int fromColumn, int toColumn) {
        return this.line == line && startColumn < toColumn && endColumn > fromColumn;
    }
}
