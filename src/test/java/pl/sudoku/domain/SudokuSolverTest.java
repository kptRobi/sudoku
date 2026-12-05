package pl.sudoku.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class SudokuSolverTest {

    private final SudokuSolver solver = new SudokuSolver();

    @Test
    void solvesAKnownPuzzle() {
        Board solution = solver.solve(Board.parse(SamplePuzzles.PUZZLE)).orElseThrow();

        assertThat(solution.asText()).isEqualTo(SamplePuzzles.SOLUTION);
        assertThat(solution.isSolved()).isTrue();
    }

    @Test
    void reportsAUniqueSolution() {
        assertThat(solver.hasUniqueSolution(Board.parse(SamplePuzzles.PUZZLE))).isTrue();
    }

    @Test
    void stopsCountingAtTheLimitForAnEmptyBoard() {
        assertThat(solver.countSolutions(Board.empty(), 5)).isEqualTo(5);
        assertThat(solver.hasUniqueSolution(Board.empty())).isFalse();
    }

    @Test
    void returnsNothingWhenTheGivenDigitsBreakTheRules() {
        Board broken = Board.empty().with(0, 0, 3).with(0, 5, 3);

        assertThat(solver.solve(broken)).isEmpty();
        assertThat(solver.countSolutions(broken, 2)).isZero();
    }

    @Test
    void returnsNothingForAConsistentButUnsolvableBoard() {
        // Row 0 needs a 9 in its last cell, but column 8 already has one.
        Board board = Board.parse("12345678" + "0" + "0".repeat(17) + "9" + "0".repeat(54));

        assertThat(board.isConsistent()).isTrue();
        assertThat(solver.solve(board)).isEmpty();
    }

    @Test
    void buildsDifferentValidGridsFromDifferentSeeds() {
        Board first = solver.randomSolvedGrid(new SplittableRandom(1));
        Board second = solver.randomSolvedGrid(new SplittableRandom(2));

        assertThat(first.isSolved()).isTrue();
        assertThat(second.isSolved()).isTrue();
        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void sameSeedGivesTheSameGrid() {
        assertThat(solver.randomSolvedGrid(new SplittableRandom(42)))
                .isEqualTo(solver.randomSolvedGrid(new SplittableRandom(42)));
    }
}
