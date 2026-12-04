package pl.sudoku.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Generates puzzles with exactly one solution: fills a random valid grid, then removes cells
 * in random order as long as the puzzle stays uniquely solvable and has more clues than the target.
 */
public class PuzzleGenerator {

    private final SudokuSolver solver;
    private final RandomGenerator random;

    public PuzzleGenerator(SudokuSolver solver, RandomGenerator random) {
        this.solver = solver;
        this.random = random;
    }

    public Puzzle generate(Difficulty difficulty) {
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
