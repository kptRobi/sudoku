package pl.sudoku.domain;

/** Target number of given cells (clues) for a generated puzzle. */
public enum Difficulty {
    EASY(40),
    MEDIUM(32),
    HARD(26);

    private final int targetClues;

    Difficulty(int targetClues) {
        this.targetClues = targetClues;
    }

    public int targetClues() {
        return targetClues;
    }
}
