package dev.youssef.mdview.app;

import dev.youssef.mdview.layout.LayoutDocument;
import dev.youssef.mdview.layout.LayoutLine;
import java.util.function.IntPredicate;

public final class Cursor {
    private int line;
    private int column;

    public int line() {
        return line;
    }

    public int column() {
        return column;
    }

    public void moveTo(int line, int column) {
        this.line = line;
        this.column = column;
    }

    public void clampTo(LayoutDocument layout, IntPredicate placeholder) {
        if (layout.lineCount() == 0) {
            line = 0;
            column = 0;
            return;
        }
        line = clamp(line, 0, layout.lineCount() - 1);
        if (placeholder.test(line)) {
            int next = nextRealLine(layout, line, 1, placeholder);
            if (next < 0) {
                next = nextRealLine(layout, line, -1, placeholder);
            }
            if (next >= 0) {
                line = next;
            }
        }
        clampColumn(layout);
    }

    public boolean moveVertical(LayoutDocument layout, int delta, IntPredicate placeholder) {
        if (layout.lineCount() == 0 || delta == 0) {
            return false;
        }
        int direction = Integer.signum(delta);
        int target = clamp(line + delta, 0, layout.lineCount() - 1);
        if (placeholder.test(target)) {
            int real = nextRealLine(layout, target, direction, placeholder);
            if (real < 0) {
                real = nextRealLine(layout, target, -direction, placeholder);
            }
            if (real < 0) {
                return false;
            }
            target = real;
        }
        if (target == line) {
            return false;
        }
        line = target;
        clampColumn(layout);
        return true;
    }

    public void moveHorizontal(LayoutDocument layout, int delta) {
        if (layout.lineCount() == 0 || delta == 0) {
            return;
        }
        LayoutLine current = layout.lines().get(line);
        if (delta < 0) {
            for (int i = 0; i < -delta; i++) {
                column = current.previousCellColumn(column);
            }
        } else {
            for (int i = 0; i < delta; i++) {
                column = current.nextCellColumn(column);
            }
        }
    }

    public void moveLineStart() {
        column = 0;
    }

    public void moveLineEnd(LayoutDocument layout) {
        if (layout.lineCount() == 0) {
            column = 0;
            return;
        }
        column = layout.lines().get(line).lastCellColumn();
    }

    private void clampColumn(LayoutDocument layout) {
        LayoutLine current = layout.lines().get(line);
        column = clamp(column, 0, current.lastCellColumn());
        column = current.cellStartAt(column);
    }

    private static int nextRealLine(
            LayoutDocument layout, int start, int direction, IntPredicate placeholder) {
        for (int i = start + direction; i >= 0 && i < layout.lineCount(); i += direction) {
            if (!placeholder.test(i)) {
                return i;
            }
        }
        return -1;
    }

    private static int clamp(int value, int min, int max) {
        if (max < min) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}
