package pl.sudoku.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Generates puzzles with exactly one solution: fills a random valid grid, then removes cells
 * in random order as long as the puzzle stays uniquely solvable and has more clues than the target.
 *
 * <p>With a {@link TechniqueRater} the result must also be rated at the requested level (the number of
 * clues alone says little about how hard a puzzle is); other puzzles are discarded and generation is
 * repeated, which is cheap. After {@link #MAX_ATTEMPTS} attempts the last puzzle is returned anyway.
 */
public class PuzzleGenerator {

    public static final int MAX_ATTEMPTS = 100;

    private final SudokuSolver solver;
    private final RandomGenerator random;
    private final TechniqueRater rater;

    /** Generates by the number of clues only. */
    public PuzzleGenerator(SudokuSolver solver, RandomGenerator random) {
        this(solver, random, null);
    }

    /** Generates puzzles whose technique rating equals the requested difficulty. */
    public PuzzleGenerator(SudokuSolver solver, RandomGenerator random, TechniqueRater rater) {
        this.solver = solver;
        this.random = random;
        this.rater = rater;
    }

    public Puzzle generate(Difficulty difficulty) {
        Puzzle puzzle = generateByClues(difficulty);
        if (rater == null) {
            return puzzle;
        }
        for (int attempt = 1; attempt < MAX_ATTEMPTS && rater.rate(puzzle.board()).level() != difficulty; attempt++) {
            puzzle = generateByClues(difficulty);
        }
        return puzzle;
    }

    private Puzzle generateByClues(Difficulty difficulty) {
        Board solution = solver.randomSolvedGrid(random);
        Board puzzle = solution;

        List<Integer> order = new ArrayList<>(Board.CELLS);
        for (int i = 0; i < Board.CELLS; i++) {
            order.add(i);
        }
        Collections.shuffle(order, random);

        for (int index : order) {
            if (puzzle.filledCount() <= difficulty.targetClues()) {
                break;
            }
            int row = index / Board.SIZE;
            int col = index % Board.SIZE;
            Board candidate = puzzle.with(row, col, 0);
            if (solver.hasUniqueSolution(candidate)) {
                puzzle = candidate;
            }
        }
        return new Puzzle(puzzle, solution, difficulty);
    }

    /** A generated puzzle together with its (unique) solution. */
    public record Puzzle(Board board, Board solution, Difficulty difficulty) {
    }
}
