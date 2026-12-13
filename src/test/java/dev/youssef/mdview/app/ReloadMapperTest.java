package dev.youssef.mdview.app;

import static org.assertj.core.api.Assertions.assertThat;

import dev.youssef.mdview.doc.Heading;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ReloadMapperTest {

    @Test
    void identicalDocumentsMapToThemselves() {
        List<String> lines = List.of("a", "b", "c");

        assertThat(ReloadMapper.mapLines(lines, lines)).containsExactly(0, 1, 2);
    }

    @Test
    void linesInsertedAboveShiftEverythingBelow() {
        int[] map = ReloadMapper.mapLines(List.of("a", "b", "c"), List.of("new", "new2", "a", "b", "c"));

        assertThat(map).containsExactly(2, 3, 4);
    }

    @Test
    void linesDeletedAboveShiftUp() {
        int[] map = ReloadMapper.mapLines(List.of("x", "y", "a", "b"), List.of("a", "b"));

        assertThat(map[2]).isEqualTo(0);
        assertThat(map[3]).isEqualTo(1);
        assertThat(map[0]).isBetween(0, 1);
    }

    @Test
    void editInTheMiddleKeepsLinesAboveAndBelow() {
        int[] map = ReloadMapper.mapLines(
                List.of("a", "b", "old", "c", "d"), List.of("a", "b", "new1", "new2", "c", "d"));

        assertThat(map).containsExactly(0, 1, 2, 4, 5);
    }

    @Test
    void truncatedDocumentClampsToLastLine() {
        int[] map = ReloadMapper.mapLines(List.of("a", "b", "c", "d"), List.of("a", "b"));

        assertThat(map[0]).isEqualTo(0);
        assertThat(map[1]).isEqualTo(1);
        assertThat(map[2]).isLessThanOrEqualTo(1);
        assertThat(map[3]).isLessThanOrEqualTo(1);
    }

    @Test
    void emptyNewDocumentMapsToZero() {
        assertThat(ReloadMapper.mapLines(List.of("a", "b"), List.of())).containsExactly(0, 0);
    }

    @Test
    void foldsFollowMovedHeadingsByTextAndLevel() {
        List<Heading> before = List.of(new Heading(1, "Title", 0), new Heading(2, "Section", 4));
        List<Heading> after = List.of(new Heading(1, "Title", 0), new Heading(2, "Section", 9));
        int[] map = ReloadMapper.mapLines(List.of("0", "1", "2", "3", "4"), List.of("0", "1", "2", "3", "4"));

        assertThat(ReloadMapper.mapFolds(before, Set.of(4), after, map)).containsExactly(9);
    }

    @Test
    void foldsOnDuplicateHeadingsKeepTheirOccurrence() {
        List<Heading> before = List.of(new Heading(2, "Notes", 2), new Heading(2, "Notes", 6));
        List<Heading> after = List.of(new Heading(2, "Notes", 3), new Heading(2, "Notes", 8));

        assertThat(ReloadMapper.mapFolds(before, Set.of(6), after, new int[10])).containsExactly(8);
    }

    @Test
    void renamedHeadingKeepsFoldWhenLineStillHoldsSameLevelHeading() {
        List<Heading> before = List.of(new Heading(2, "Old name", 3));
        List<Heading> after = List.of(new Heading(2, "New name", 3));
        int[] map = {0, 1, 2, 3, 4};

        assertThat(ReloadMapper.mapFolds(before, Set.of(3), after, map)).containsExactly(3);
    }

    @Test
    void removedHeadingDropsItsFold() {
        List<Heading> before = List.of(new Heading(2, "Gone", 3));
        List<Heading> after = List.of(new Heading(1, "Title", 0));
        int[] map = {0, 1, 2, 2};

        assertThat(ReloadMapper.mapFolds(before, Set.of(3), after, map)).isEmpty();
    }
}
