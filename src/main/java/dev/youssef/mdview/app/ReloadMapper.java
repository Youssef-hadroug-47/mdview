package dev.youssef.mdview.app;

import dev.youssef.mdview.doc.Heading;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Maps positions from a previously loaded document onto a reloaded one so that cursor, viewport,
 * selection, search and fold state survive a reload.
 *
 * <p>Lines are matched with a common-prefix/common-suffix diff: unchanged lines above an edit keep
 * their index, unchanged lines below it shift by the size difference, and lines inside the edited
 * region stay at the same offset, clamped to the edited region of the new document.
 */
final class ReloadMapper {
    private ReloadMapper() {}

    /** Returns, for every line of {@code before}, its index in {@code after} (or 0 when empty). */
    static int[] mapLines(List<String> before, List<String> after) {
        int oldSize = before.size();
        int newSize = after.size();
        int[] map = new int[oldSize];
        if (newSize == 0) {
            return map;
        }
        int prefix = 0;
        while (prefix < oldSize && prefix < newSize && before.get(prefix).equals(after.get(prefix))) {
            prefix++;
        }
        int suffix = 0;
        while (suffix < oldSize - prefix
                && suffix < newSize - prefix
                && before.get(oldSize - 1 - suffix).equals(after.get(newSize - 1 - suffix))) {
            suffix++;
        }
        int oldChangedEnd = oldSize - suffix;
        int newChangedEnd = newSize - suffix;
        for (int i = 0; i < oldSize; i++) {
            if (i < prefix) {
                map[i] = i;
            } else if (i >= oldChangedEnd) {
                map[i] = i + (newSize - oldSize);
            } else if (newChangedEnd > prefix) {
                map[i] = Math.min(i, newChangedEnd - 1);
            } else {
                // The edited region was deleted: land on the first line after it.
                map[i] = Math.min(prefix, newSize - 1);
            }
        }
        return map;
    }

    /**
     * Carries folded headings over to the new document. A heading matches by level and text (the
     * n-th occurrence maps to the n-th occurrence); otherwise by its mapped line when that line is
     * still a heading of the same level. Headings that disappeared are dropped.
     */
    static Set<Integer> mapFolds(
            List<Heading> oldHeadings, Set<Integer> folded, List<Heading> newHeadings, int[] lineMap) {
        Set<Integer> result = new HashSet<>();
        for (Heading heading : oldHeadings) {
            if (!folded.contains(heading.lineIndex())) {
                continue;
            }
            int occurrence = 0;
            for (Heading other : oldHeadings) {
                if (other == heading) {
                    break;
                }
                if (sameHeading(other, heading)) {
                    occurrence++;
                }
            }
            Integer match = null;
            int seen = 0;
            for (Heading candidate : newHeadings) {
                if (sameHeading(candidate, heading)) {
                    if (seen == occurrence) {
                        match = candidate.lineIndex();
                        break;
                    }
                    seen++;
                }
            }
            if (match == null && heading.lineIndex() < lineMap.length) {
                int mapped = lineMap[heading.lineIndex()];
                for (Heading candidate : newHeadings) {
                    if (candidate.lineIndex() == mapped && candidate.level() == heading.level()) {
                        match = mapped;
                        break;
                    }
                }
            }
            if (match != null) {
                result.add(match);
            }
        }
        return result;
    }

    private static boolean sameHeading(Heading a, Heading b) {
        return a.level() == b.level() && a.text().equals(b.text());
    }
}
