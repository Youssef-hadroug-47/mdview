package dev.youssef.mdview.input;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SelectionTest {
    @Test
    void normalizesReverseSelections() {
        Selection selection = new Selection(2, 5);
        selection.extendTo(0, 1);

        assertThat(selection.startLine()).isZero();
        assertThat(selection.startColumn()).isEqualTo(1);
        assertThat(selection.endLine()).isEqualTo(2);
        assertThat(selection.endColumn()).isEqualTo(5);
        assertThat(selection.isEmpty()).isFalse();
    }

    @Test
    void treatsSameCellAsEmpty() {
        Selection selection = new Selection(1, 4);
        selection.extendTo(1, 4);

        assertThat(selection.isEmpty()).isTrue();
    }
}
