package pl.sudoku.domain;

/**
 * Rates a puzzle by the human solving techniques it needs, from the simplest to the hardest:
 * naked singles, hidden singles, locked candidates (pointing and claiming) and naked pairs.
 * Whenever one of the simpler techniques makes progress it is used first, so the rating is the
 * hardest technique the puzzle cannot be solved without, among the ones known here.
 * A puzzle that gets stuck needs more advanced techniques or guessing.
 *
 * <p>Levels: {@code EASY} needs naked singles only, {@code MEDIUM} needs hidden singles, {@code HARD} needs
 * locked candidates, pairs or something beyond the known techniques.
 */
public class TechniqueRater {

    /** Techniques in the order they are tried, simplest first. */
    public enum Technique {
        NAKED_SINGLE(Difficulty.EASY),
        HIDDEN_SINGLE(Difficulty.MEDIUM),
        LOCKED_CANDIDATES(Difficulty.HARD),
        NAKED_PAIR(Difficulty.HARD),
        /** None of the known techniques makes progress: advanced techniques or trial and error are needed. */
        BEYOND_KNOWN_TECHNIQUES(Difficulty.HARD);

        private final Difficulty level;

        Technique(Difficulty level) {
            this.level = level;
        }

        public Difficulty level() {
            return level;
        }
    }

    /**
     * @param hardest  the hardest technique that was needed
     * @param solved   true when the known techniques alone solve the puzzle
     * @param steps    how many times a technique made progress
     */
    public record Rating(Technique hardest, boolean solved, int steps) {

        public Difficulty level() {
            return hardest.level();
        }
    }

    private static final int[][] UNITS = buildUnits();
    private static final int[][] PEERS = buildPeers();
    private static final int ALL = 0b1111111110;

    public Rating rate(Board puzzle) {
        if (!puzzle.isConsistent()) {
            throw new IllegalArgumentException("Puzzle has repeated digits");
        }
        State state = new State(puzzle);
        Technique hardest = Technique.NAKED_SINGLE;
        int steps = 0;
        while (!state.isSolved()) {
            Technique used = state.step();
            if (used == null) {
                return new Rating(Technique.BEYOND_KNOWN_TECHNIQUES, false, steps);
            }
            if (used.compareTo(hardest) > 0) {
                hardest = used;
            }
            steps++;
        }
        return new Rating(hardest, true, steps);
    }

    /** Candidates of every cell as bit masks (bit d set = digit d is possible). */
    private static final class State {
        private final int[] values = new int[Board.CELLS];
        private final int[] candidates = new int[Board.CELLS];
        private boolean contradiction;

        State(Board puzzle) {
            java.util.Arrays.fill(candidates, ALL);
            for (int i = 0; i < Board.CELLS; i++) {
                int value = puzzle.get(i / Board.SIZE, i % Board.SIZE);
                if (value != 0) {
                    place(i, value);
                }
            }
        }

        boolean isSolved() {
            for (int value : values) {
                if (value == 0) {
                    return false;
                }
            }
            return true;
        }

        /** Applies the simplest technique that makes progress, or returns null when none does. */
        Technique step() {
            if (contradiction) {
                return null;
            }
            if (nakedSingle()) {
                return Technique.NAKED_SINGLE;
            }
            if (hiddenSingle()) {
                return Technique.HIDDEN_SINGLE;
            }
            if (lockedCandidates()) {
                return Technique.LOCKED_CANDIDATES;
            }
            if (nakedPair()) {
                return Technique.NAKED_PAIR;
            }
            return null;
        }

        private void place(int cell, int digit) {
            values[cell] = digit;
            candidates[cell] = 1 << digit;
            for (int peer : PEERS[cell]) {
                eliminate(peer, digit);
            }
        }

        /** Removes a digit from a cell's candidates; returns true when something changed. */
        private boolean eliminate(int cell, int digit) {
            int bit = 1 << digit;
            if (values[cell] != 0 || (candidates[cell] & bit) == 0) {
                return false;
            }
            candidates[cell] &= ~bit;
            if (candidates[cell] == 0) {
                contradiction = true;
            }
            return true;
        }

        private boolean nakedSingle() {
            for (int cell = 0; cell < Board.CELLS; cell++) {
                if (values[cell] == 0 && Integer.bitCount(candidates[cell]) == 1) {
                    place(cell, Integer.numberOfTrailingZeros(candidates[cell]));
                    return true;
                }
            }
            return false;
        }

        private boolean hiddenSingle() {
            for (int[] unit : UNITS) {
                for (int digit = 1; digit <= 9; digit++) {
                    int found = -1;
                    int count = 0;
                    for (int cell : unit) {
                        if (values[cell] == digit) {
                            count = 0;
                            found = -1;
                            break;
                        }
                        if (values[cell] == 0 && (candidates[cell] & (1 << digit)) != 0) {
                            found = cell;
                            count++;
                        }
                    }
                    if (count == 1) {
                        place(found, digit);
                        return true;
                    }
                }
            }
            return false;
        }

        /** Pointing (a box's candidates lie on one line) and claiming (a line's candidates lie in one box). */
        private boolean lockedCandidates() {
            for (int digit = 1; digit <= 9; digit++) {
                for (int u = 0; u < 27; u++) {
                    int[] unit = UNITS[u];
                    boolean isBox = u >= 18;
                    int[] cells = cellsWith(unit, digit);
                    if (cells.length < 2 || cells.length > 3) {
                        continue;
                    }
                    int[] others = isBox ? commonLine(cells) : commonBox(cells);
                    if (others == null) {
                        continue;
                    }
                    boolean progress = false;
                    for (int cell : others) {
                        if (!contains(unit, cell)) {
                            progress |= eliminate(cell, digit);
                        }
                    }
                    if (progress) {
                        return true;
                    }
                }
            }
            return false;
        }

        private boolean nakedPair() {
            for (int[] unit : UNITS) {
                for (int i = 0; i < 9; i++) {
                    int a = unit[i];
                    if (values[a] != 0 || Integer.bitCount(candidates[a]) != 2) {
                        continue;
                    }
                    for (int j = i + 1; j < 9; j++) {
                        int b = unit[j];
                        if (values[b] != 0 || candidates[b] != candidates[a]) {
                            continue;
                        }
                        boolean progress = false;
                        for (int cell : unit) {
                            if (cell != a && cell != b) {
                                for (int digit = 1; digit <= 9; digit++) {
                                    if ((candidates[a] & (1 << digit)) != 0) {
                                        progress |= eliminate(cell, digit);
                                    }
                                }
                            }
                        }
                        if (progress) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        private int[] cellsWith(int[] unit, int digit) {
            int[] buffer = new int[9];
            int n = 0;
            for (int cell : unit) {
                if (values[cell] == digit) {
                    return new int[0]; // already placed in this unit
                }
                if (values[cell] == 0 && (candidates[cell] & (1 << digit)) != 0) {
                    buffer[n++] = cell;
                }
            }
            return java.util.Arrays.copyOf(buffer, n);
        }
    }

    /** All cells of the row or column shared by the given cells, or null when they do not share one. */
    private static int[] commonLine(int[] cells) {
        boolean sameRow = true;
        boolean sameCol = true;
        for (int cell : cells) {
            sameRow &= cell / 9 == cells[0] / 9;
            sameCol &= cell % 9 == cells[0] % 9;
        }
        return sameRow ? UNITS[cells[0] / 9] : sameCol ? UNITS[9 + cells[0] % 9] : null;
    }

    /** All cells of the box shared by the given cells, or null when they do not share one. */
    private static int[] commonBox(int[] cells) {
        int box = boxOf(cells[0]);
        for (int cell : cells) {
            if (boxOf(cell) != box) {
                return null;
            }
        }
        return UNITS[18 + box];
    }

    private static int boxOf(int cell) {
        return (cell / 9 / 3) * 3 + (cell % 9) / 3;
    }

    private static boolean contains(int[] unit, int cell) {
        for (int c : unit) {
            if (c == cell) {
                return true;
            }
        }
        return false;
    }

    /** 9 rows, 9 columns and 9 boxes, in this order. */
    private static int[][] buildUnits() {
        int[][] units = new int[27][9];
        for (int cell = 0; cell < Board.CELLS; cell++) {
            int row = cell / 9;
            int col = cell % 9;
            units[row][col] = cell;
            units[9 + col][row] = cell;
            units[18 + boxOf(cell)][(row % 3) * 3 + col % 3] = cell;
        }
        return units;
    }

    private static int[][] buildPeers() {
        int[][] peers = new int[Board.CELLS][];
        for (int cell = 0; cell < Board.CELLS; cell++) {
            boolean[] seen = new boolean[Board.CELLS];
            int n = 0;
            for (int[] unit : UNITS) {
                if (contains(unit, cell)) {
                    for (int other : unit) {
                        if (other != cell && !seen[other]) {
                            seen[other] = true;
                            n++;
                        }
                    }
                }
            }
            peers[cell] = new int[n];
            int k = 0;
            for (int other = 0; other < Board.CELLS; other++) {
                if (seen[other]) {
                    peers[cell][k++] = other;
                }
            }
        }
        return peers;
    }
}
