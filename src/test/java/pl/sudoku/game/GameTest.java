package pl.sudoku.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import pl.sudoku.domain.Board;
import pl.sudoku.domain.Cell;
import pl.sudoku.domain.Difficulty;
import pl.sudoku.domain.PuzzleGenerator.Puzzle;
import pl.sudoku.domain.SamplePuzzles;

class GameTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");

    private final Board solution = Board.parse(SamplePuzzles.SOLUTION);
    private final Game game = Game.start(
            new Puzzle(Board.parse(SamplePuzzles.PUZZLE), solution, Difficulty.EASY), NOW);

    @Test
    void startsWithThePuzzleOnTheBoard() {
        assertThat(game.getStatus()).isEqualTo(GameStatus.IN_PROGRESS);
        assertThat(game.board().asText()).isEqualTo(SamplePuzzles.PUZZLE);
        assertThat(game.getId()).isNotNull();
    }

    @Test
    void reportsConflictsButStillPlacesTheValue() {
        // (0, 2) is empty; 5 is already given at (0, 0) in the same row and box.
        var conflicts = game.place(0, 2, 5, NOW);

        assertThat(conflicts).contains(new Cell(0, 0));
        assertThat(game.board().get(0, 2)).isEqualTo(5);
        assertThat(game.mistakes()).containsExactly(new Cell(0, 2));
    }

    @Test
    void clearingACellRemovesTheMistake() {
        game.place(0, 2, 5, NOW);

        game.place(0, 2, 0, NOW);

        assertThat(game.mistakes()).isEmpty();
    }

    @Test
    void refusesToChangeGivenCells() {
        assertThatThrownBy(() -> game.place(0, 0, 1, NOW)).isInstanceOf(InvalidMoveException.class);
    }

    @Test
    void becomesSolvedWhenTheLastCellIsCorrect() {
        fillAllButLast();
        Cell last = lastEmptyCell();

        game.place(last.row(), last.col(), solution.get(last.row(), last.col()), NOW);

        assertThat(game.getStatus()).isEqualTo(GameStatus.SOLVED);
        assertThatThrownBy(() -> game.place(last.row(), last.col(), 0, NOW))
                .isInstanceOf(InvalidMoveException.class);
    }

    @Test
    void hintFillsACellWithTheCorrectValue() {
        Cell cell = game.hint(new SplittableRandom(1), NOW);

        assertThat(game.board().get(cell.row(), cell.col())).isEqualTo(solution.get(cell.row(), cell.col()));
        assertThat(game.getHintsUsed()).isEqualTo(1);
    }

    @Test
    void hintCanFixAWrongCell() {
        fillAllButLast();
        Cell last = lastEmptyCell();
        int wrong = solution.get(last.row(), last.col()) % 9 + 1;
        game.place(last.row(), last.col(), wrong, NOW);

        Cell hinted = game.hint(new SplittableRandom(1), NOW);

        assertThat(hinted).isEqualTo(last);
        assertThat(game.getStatus()).isEqualTo(GameStatus.SOLVED);
    }

    private void fillAllButLast() {
        Cell last = lastEmptyCell();
        Board puzzle = game.puzzleBoard();
        for (int r = 0; r < Board.SIZE; r++) {
            for (int c = 0; c < Board.SIZE; c++) {
                if (puzzle.isEmpty(r, c) && !(r == last.row() && c == last.col())) {
                    game.place(r, c, solution.get(r, c), NOW);
                }
            }
        }
    }

    private Cell lastEmptyCell() {
        Board puzzle = game.puzzleBoard();
        for (int r = Board.SIZE - 1; r >= 0; r--) {
            for (int c = Board.SIZE - 1; c >= 0; c--) {
                if (puzzle.isEmpty(r, c)) {
                    return new Cell(r, c);
                }
            }
        }
        throw new IllegalStateException("puzzle has no empty cells");
    }
}
