package pl.sudoku.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class BoardTest {

    @Test
    void parsesAndPrintsTheSameText() {
        Board board = Board.parse(SamplePuzzles.PUZZLE);

        assertThat(board.asText()).isEqualTo(SamplePuzzles.PUZZLE);
        assertThat(board.get(0, 0)).isEqualTo(5);
        assertThat(board.isEmpty(0, 2)).isTrue();
        assertThat(board.filledCount()).isEqualTo(30);
    }

    @Test
    void treatsDotsAsEmptyCells() {
        Board board = Board.parse(SamplePuzzles.PUZZLE.replace('0', '.'));

        assertThat(board.asText()).isEqualTo(SamplePuzzles.PUZZLE);
    }

    @Test
    void rejectsInvalidText() {
        assertThatThrownBy(() -> Board.parse("123")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Board.parse("x".repeat(81))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void withReturnsANewBoardAndLeavesTheOriginalUntouched() {
        Board original = Board.empty();

        Board changed = original.with(4, 4, 7);

        assertThat(original.get(4, 4)).isZero();
        assertThat(changed.get(4, 4)).isEqualTo(7);
    }

    @Test
    void findsConflictsInRowColumnAndBox() {
        Board board = Board.empty()
                .with(0, 8, 5)   // same row
                .with(8, 0, 5)   // same column
                .with(1, 1, 5)   // same box
                .with(5, 5, 5);  // unrelated

        assertThat(board.conflictsFor(0, 0, 5))
                .containsExactlyInAnyOrder(new Cell(0, 8), new Cell(8, 0), new Cell(1, 1));
        assertThat(board.conflictsFor(0, 0, 0)).isEmpty();
    }

    @Test
    void listsEveryCellThatClashesAnywhereOnTheBoard() {
        Board board = Board.empty()
                .with(0, 0, 5)
                .with(0, 8, 5)   // clashes with (0, 0) in the row
                .with(4, 4, 7)
                .with(5, 5, 7)   // clashes with (4, 4) in the box
                .with(8, 8, 3);  // no clash

        assertThat(board.conflicts())
                .containsExactly(new Cell(0, 0), new Cell(0, 8), new Cell(4, 4), new Cell(5, 5));
        assertThat(board.isConsistent()).isFalse();
    }

    @Test
    void aValidBoardHasNoConflicts() {
        assertThat(Board.parse(SamplePuzzles.PUZZLE).conflicts()).isEmpty();
        assertThat(Board.parse(SamplePuzzles.SOLUTION).conflicts()).isEmpty();
        assertThat(Board.empty().conflicts()).isEmpty();
    }

    @Test
    void recognisesASolvedBoard() {
        assertThat(Board.parse(SamplePuzzles.SOLUTION).isSolved()).isTrue();
        assertThat(Board.parse(SamplePuzzles.PUZZLE).isSolved()).isFalse();
    }

    @Test
    void convertsToAndFromRows() {
        Board board = Board.parse(SamplePuzzles.SOLUTION);

        assertThat(Board.fromRows(board.toRows())).isEqualTo(board);
    }

    @Test
    void rejectsPositionsAndValuesOutOfRange() {
        Board board = Board.empty();

        assertThatThrownBy(() -> board.get(9, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> board.with(0, 0, 10)).isInstanceOf(IllegalArgumentException.class);
    }
}
