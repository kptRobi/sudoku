package pl.sudoku.solver;

public class UnsolvablePuzzleException extends RuntimeException {

    public UnsolvablePuzzleException() {
        super("The puzzle has no solution");
    }
}
