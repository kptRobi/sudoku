package pl.sudoku.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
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

    @Test
    void playingTimeCountsFromTheStartWhileRunning() {
        assertThat(game.playingTime(NOW.plusSeconds(90))).isEqualTo(Duration.ofSeconds(90));
    }

    @Test
    void pausingStopsTheClock() {
        game.pause(NOW.plusSeconds(30));

        assertThat(game.isPaused()).isTrue();
        assertThat(game.playingTime(NOW.plusSeconds(30))).isEqualTo(Duration.ofSeconds(30));
        assertThat(game.playingTime(NOW.plusSeconds(600))).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void resumingLeavesThePausedTimeOut() {
        game.pause(NOW.plusSeconds(30));
        game.resume(NOW.plusSeconds(130));

        assertThat(game.isPaused()).isFalse();
        assertThat(game.playingTime(NOW.plusSeconds(150))).isEqualTo(Duration.ofSeconds(50));
    }

    @Test
    void severalPausesAddUp() {
        game.pause(NOW.plusSeconds(10));
        game.resume(NOW.plusSeconds(20));
        game.pause(NOW.plusSeconds(40));
        game.resume(NOW.plusSeconds(100));

        // 110 s on the wall clock minus 10 s and 60 s spent paused
        assertThat(game.playingTime(NOW.plusSeconds(110))).isEqualTo(Duration.ofSeconds(40));
    }

    @Test
    void pausingAndResumingTwiceChangesNothing() {
        game.pause(NOW.plusSeconds(10));
        game.pause(NOW.plusSeconds(50));
        game.resume(NOW.plusSeconds(60));
        game.resume(NOW.plusSeconds(90));

        assertThat(game.playingTime(NOW.plusSeconds(100))).isEqualTo(Duration.ofSeconds(50));
    }

    @Test
    void movesAndHintsAreRefusedWhilePaused() {
        game.pause(NOW);

        assertThatThrownBy(() -> game.place(0, 2, 4, NOW)).isInstanceOf(InvalidMoveException.class);
        assertThatThrownBy(() -> game.hint(new SplittableRandom(1), NOW)).isInstanceOf(InvalidMoveException.class);

        game.resume(NOW);
        game.place(0, 2, 4, NOW);
        assertThat(game.board().get(0, 2)).isEqualTo(4);
    }

    @Test
    void aSolvedGameCannotBePausedAndKeepsItsFinalTime() {
        fillAllButLast();
        Cell last = lastEmptyCell();
        Instant finish = NOW.plusSeconds(300);
        game.place(last.row(), last.col(), solution.get(last.row(), last.col()), finish);

        assertThatThrownBy(() -> game.pause(finish.plusSeconds(1))).isInstanceOf(InvalidMoveException.class);
        assertThat(game.playingTime(finish.plusSeconds(1000))).isEqualTo(Duration.ofSeconds(300));
    }

    @Test
    void aClockGoingBackwardsNeverGivesNegativeTime() {
        assertThat(game.playingTime(NOW.minusSeconds(5))).isEqualTo(Duration.ZERO);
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
