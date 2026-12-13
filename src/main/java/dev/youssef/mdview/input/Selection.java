package dev.youssef.mdview.input;

public final class Selection {
    private final int anchorLine;
    private final int anchorColumn;
    private int cursorLine;
    private int cursorColumn;

    public Selection(int line, int column) {
        this.anchorLine = line;
        this.anchorColumn = column;
        this.cursorLine = line;
        this.cursorColumn = column;
    }

    public void extendTo(int line, int column) {
        this.cursorLine = line;
        this.cursorColumn = column;
    }

    public int anchorLine() {
        return anchorLine;
    }

    public int anchorColumn() {
        return anchorColumn;
    }

    public int cursorLine() {
        return cursorLine;
    }

    public int cursorColumn() {
        return cursorColumn;
    }

    public int startLine() {
        return compareAnchorFirst() ? anchorLine : cursorLine;
    }

    public int startColumn() {
        return compareAnchorFirst() ? anchorColumn : cursorColumn;
    }

    public int endLine() {
        return compareAnchorFirst() ? cursorLine : anchorLine;
    }

    public int endColumn() {
        return compareAnchorFirst() ? cursorColumn : anchorColumn;
    }

    public boolean isEmpty() {
        return anchorLine == cursorLine && anchorColumn == cursorColumn;
    }

    private boolean compareAnchorFirst() {
        return anchorLine < cursorLine || (anchorLine == cursorLine && anchorColumn <= cursorColumn);
    }
}
