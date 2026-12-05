package pl.sudoku.domain;

import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * Backtracking solver using bit masks for candidates and the "fewest candidates first" heuristic.
 * Stateless and thread-safe: every call works on its own copy of the board.
 */
public class SudokuSolver {

    private static final int ALL_DIGITS = 0b11_1111_1110; // bits 1..9

    /** Returns the first solution found, or empty when the board has none. */
    public Optional<Board> solve(Board board) {
        Search search = Search.of(board, null);
        if (search == null || search.run(1) == 0) {
            return Optional.empty();
        }
        return Optional.of(Board.ofCells(search.firstSolution));
    }

    /** Counts solutions, stopping early once {@code limit} is reached. */
    public int countSolutions(Board board, int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be positive");
        }
        Search search = Search.of(board, null);
        return search == null ? 0 : search.run(limit);
    }

    public boolean hasUniqueSolution(Board board) {
        return countSolutions(board, 2) == 1;
    }

    /** A random, completely filled valid grid. */
    public Board randomSolvedGrid(RandomGenerator random) {
        Search search = Search.of(Board.empty(), random);
        search.run(1);
        return Board.ofCells(search.firstSolution);
    }

    private static final class Search {
        private final int[] cells;
        private final int[] rows = new int[Board.SIZE];
        private final int[] cols = new int[Board.SIZE];
        private final int[] boxes = new int[Board.SIZE];
        private final RandomGenerator random;
        private int[] firstSolution;
        private int found;
        private int limit;

        private Search(int[] cells, RandomGenerator random) {
            this.cells = cells;
            this.random = random;
        }

        /** Returns null when the given digits already break the rules. */
        static Search of(Board board, RandomGenerator random) {
            Search search = new Search(board.cells(), random);
            for (int i = 0; i < Board.CELLS; i++) {
                int value = search.cells[i];
                if (value == 0) {
                    continue;
                }
                int bit = 1 << value;
                int r = i / Board.SIZE;
                int c = i % Board.SIZE;
                int b = box(r, c);
                if ((search.rows[r] & bit) != 0 || (search.cols[c] & bit) != 0 || (search.boxes[b] & bit) != 0) {
                    return null;
                }
                search.rows[r] |= bit;
                search.cols[c] |= bit;
                search.boxes[b] |= bit;
            }
            return search;
        }

        int run(int limit) {
            this.limit = limit;
            this.found = 0;
            backtrack();
            return found;
        }

        private boolean backtrack() {
            int bestIndex = -1;
            int bestCandidates = 0;
            int bestCount = Integer.MAX_VALUE;
            for (int i = 0; i < Board.CELLS; i++) {
                if (cells[i] != 0) {
                    continue;
                }
                int r = i / Board.SIZE;
                int c = i % Board.SIZE;
                int candidates = ALL_DIGITS & ~(rows[r] | cols[c] | boxes[box(r, c)]);
                int count = Integer.bitCount(candidates);
                if (count == 0) {
                    return false;
                }
                if (count < bestCount) {
                    bestCount = count;
                    bestIndex = i;
                    bestCandidates = candidates;
                    if (count == 1) {
                        break;
                    }
                }
            }
            if (bestIndex < 0) {
                found++;
                if (firstSolution == null) {
                    firstSolution = cells.clone();
                }
                return found >= limit;
            }

            int r = bestIndex / Board.SIZE;
            int c = bestIndex % Board.SIZE;
            int b = box(r, c);
            for (int value : candidateOrder(bestCandidates)) {
                int bit = 1 << value;
                cells[bestIndex] = value;
                rows[r] |= bit;
                cols[c] |= bit;
                boxes[b] |= bit;
                boolean stop = backtrack();
                cells[bestIndex] = 0;
                rows[r] &= ~bit;
                cols[c] &= ~bit;
                boxes[b] &= ~bit;
                if (stop) {
                    return true;
                }
            }
            return false;
        }

        private int[] candidateOrder(int candidates) {
            int[] values = new int[Integer.bitCount(candidates)];
            int n = 0;
            for (int value = 1; value <= Board.SIZE; value++) {
                if ((candidates & (1 << value)) != 0) {
                    values[n++] = value;
                }
            }
            if (random != null) {
                for (int i = values.length - 1; i > 0; i--) {
                    int j = random.nextInt(i + 1);
                    int tmp = values[i];
                    values[i] = values[j];
                    values[j] = tmp;
                }
            }
            return values;
        }

        private static int box(int row, int col) {
            return row / Board.BOX * Board.BOX + col / Board.BOX;
        }
    }
}
