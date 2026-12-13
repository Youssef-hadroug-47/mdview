package dev.youssef.mdview.layout;

import dev.youssef.mdview.util.TextWidth;
import java.util.List;

public record LayoutLine(List<Cell> cells) {
    public LayoutLine {
        cells = List.copyOf(cells);
    }

    public static LayoutLine empty() {
        return new LayoutLine(List.of());
    }

    public int width() {
        int width = 0;
        for (Cell cell : cells) {
            width += cell.width();
        }
        return width;
    }

    public String text() {
        StringBuilder sb = new StringBuilder();
        for (Cell cell : cells) {
            sb.append(cell.text());
        }
        return sb.toString();
    }

    public String textRange(int fromColumn, int toColumn) {
        if (toColumn <= fromColumn) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int column = 0;
        for (Cell cell : cells) {
            int end = column + cell.width();
            if (column >= fromColumn && column < toColumn) {
                if (cell.width() == 0 || end <= toColumn) {
                    sb.append(cell.text());
                } else if (column >= fromColumn) {
                    sb.append(cell.text());
                }
                if (end >= toColumn) {
                    break;
                }
            }
            column = end;
            if (column >= toColumn) {
                break;
            }
        }
        return sb.toString();
    }


    public int cellStartAt(int column) {
        int width = 0;
        for (Cell cell : cells) {
            int end = width + cell.width();
            if (column < end) {
                return width;
            }
            width = end;
        }
        return lastCellColumn();
    }

    public int cellEndAt(int column) {
        int width = 0;
        for (Cell cell : cells) {
            int end = width + cell.width();
            if (column < end) {
                return end;
            }
            width = end;
        }
        return width();
    }

    public int nextCellColumn(int column) {
        int start = cellStartAt(column);
        int width = 0;
        for (Cell cell : cells) {
            if (width > column) {
                return width;
            }
            width += cell.width();
        }
        return start;
    }

    public int previousCellColumn(int column) {
        int width = 0;
        int previous = 0;
        for (Cell cell : cells) {
            if (width >= column) {
                return previous;
            }
            previous = width;
            width += cell.width();
        }
        return previous;
    }

    public int lastCellColumn() {
        int width = 0;
        int last = 0;
        for (Cell cell : cells) {
            last = width;
            width += cell.width();
        }
        return last;
    }

    public String trimmedText() {
        return text().stripTrailing();
    }

    public int displayLength() {
        return TextWidth.of(text());
    }
}
