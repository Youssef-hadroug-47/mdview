package dev.youssef.mdview.app;

import static org.assertj.core.api.Assertions.assertThat;

import dev.youssef.mdview.doc.Style;
import dev.youssef.mdview.layout.Cell;
import dev.youssef.mdview.layout.LayoutDocument;
import dev.youssef.mdview.layout.LayoutLine;
import java.util.List;
import org.junit.jupiter.api.Test;

class CursorTest {
    private final LayoutLine wide = new LayoutLine(List.of(
            new Cell("a", Style.NORMAL, 1),
            new Cell("你", Style.NORMAL, 2),
            new Cell("b", Style.NORMAL, 1)));

    @Test
    void movesAcrossCellStartsAndWideGlyphs() {
        LayoutDocument layout = layout(wide);
        Cursor cursor = new Cursor();

        cursor.moveHorizontal(layout, 1);
        assertThat(cursor.column()).isEqualTo(1);
        cursor.moveHorizontal(layout, 1);
        assertThat(cursor.column()).isEqualTo(3);
        cursor.moveHorizontal(layout, 1);
        assertThat(cursor.column()).isEqualTo(3);
        cursor.moveHorizontal(layout, -1);
        assertThat(cursor.column()).isEqualTo(1);
        cursor.moveHorizontal(layout, -1);
        assertThat(cursor.column()).isEqualTo(0);
    }

    @Test
    void snapsColumnsToCellBoundaries() {
        LayoutDocument layout = layout(wide);
        Cursor cursor = new Cursor();

        cursor.moveTo(0, 2);
        cursor.clampTo(layout, line -> false);

        assertThat(cursor.column()).isEqualTo(1);
    }

    @Test
    void skipsPlaceholderRowsWhenMovingVertically() {
        LayoutDocument layout = layout(
                new LayoutLine(List.of(new Cell("a", Style.NORMAL, 1))),
                LayoutLine.empty(),
                new LayoutLine(List.of(new Cell("b", Style.NORMAL, 1))));
        Cursor cursor = new Cursor();

        cursor.moveVertical(layout, 1, line -> line == 1);
        assertThat(cursor.line()).isEqualTo(2);
        cursor.moveVertical(layout, -1, line -> line == 1);
        assertThat(cursor.line()).isEqualTo(0);
    }

    @Test
    void clampsToLastCellOnShorterLines() {
        LayoutDocument layout = layout(wide, new LayoutLine(List.of(new Cell("x", Style.NORMAL, 1))));
        Cursor cursor = new Cursor();
        cursor.moveTo(0, 3);

        cursor.moveVertical(layout, 1, line -> false);

        assertThat(cursor.line()).isEqualTo(1);
        assertThat(cursor.column()).isZero();
    }

    private LayoutDocument layout(LayoutLine... lines) {
        return new LayoutDocument(List.of(lines), 20, false);
    }
}
