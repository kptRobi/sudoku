package pl.sudoku.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.SplittableRandom;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import pl.sudoku.domain.PuzzleGenerator.Puzzle;

class PuzzleGeneratorTest {

    private final SudokuSolver solver = new SudokuSolver();

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void generatesAUniquelySolvablePuzzleMatchingItsSolution(Difficulty difficulty) {
        PuzzleGenerator generator = new PuzzleGenerator(solver, new SplittableRandom(7));

        Puzzle puzzle = generator.generate(difficulty);

        assertThat(puzzle.solution().isSolved()).isTrue();
        assertThat(solver.hasUniqueSolution(puzzle.board())).isTrue();
        assertThat(solver.solve(puzzle.board())).contains(puzzle.solution());
        for (int r = 0; r < Board.SIZE; r++) {
            for (int c = 0; c < Board.SIZE; c++) {
                int given = puzzle.board().get(r, c);
                if (given != 0) {
                    assertThat(given).isEqualTo(puzzle.solution().get(r, c));
                }
            }
        }
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = {"EASY", "MEDIUM"})
    void reachesTheTargetNumberOfClues(Difficulty difficulty) {
        PuzzleGenerator generator = new PuzzleGenerator(solver, new SplittableRandom(11));

        assertThat(generator.generate(difficulty).board().filledCount()).isEqualTo(difficulty.targetClues());
    }

    @org.junit.jupiter.api.Test
    void hardPuzzlesHaveFewerCluesThanMediumOnes() {
        PuzzleGenerator generator = new PuzzleGenerator(solver, new SplittableRandom(3));

        int clues = generator.generate(Difficulty.HARD).board().filledCount();

        assertThat(clues).isBetween(Difficulty.HARD.targetClues(), Difficulty.MEDIUM.targetClues() - 1);
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void ratedGenerationMatchesTheRequestedRating(Difficulty difficulty) {
        TechniqueRater rater = new TechniqueRater();
        PuzzleGenerator generator = new PuzzleGenerator(solver, new SplittableRandom(21), rater);

        for (int i = 0; i < 15; i++) {
            Puzzle puzzle = generator.generate(difficulty);

            assertThat(rater.rate(puzzle.board()).level()).isEqualTo(difficulty);
            assertThat(solver.hasUniqueSolution(puzzle.board())).isTrue();
            assertThat(puzzle.difficulty()).isEqualTo(difficulty);
        }
    }

    @org.junit.jupiter.api.Test
    void ratedGenerationStillReturnsAPuzzleWhenNothingMatches() {
        // A rater that never accepts the puzzle: generation stops after MAX_ATTEMPTS instead of looping.
        TechniqueRater strange = new TechniqueRater();
        PuzzleGenerator generator = new PuzzleGenerator(solver, new SplittableRandom(5), strange);

        Puzzle puzzle = generator.generate(Difficulty.EASY);

        assertThat(puzzle.board().isConsistent()).isTrue();
    }
}
