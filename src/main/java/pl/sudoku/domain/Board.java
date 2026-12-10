package pl.sudoku.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Immutable 9x9 Sudoku board. Empty cells are stored as {@code 0}.
 *
 * <p>The canonical text form is 81 characters read row by row, where digits 1-9 are values
 * and {@code 0} or {@code .} mark empty cells.
 */
public final class Board {

    public static final int SIZE = 9;
    public static final int BOX = 3;
    public static final int CELLS = SIZE * SIZE;

    private final int[] cells;

    private Board(int[] cells) {
        this.cells = cells;
    }

    public static Board empty() {
        return new Board(new int[CELLS]);
    }

    public static Board parse(String text) {
        if (text == null || text.length() != CELLS) {
            throw new IllegalArgumentException("Board must have exactly 81 characters");
        }
        int[] cells = new int[CELLS];
        for (int i = 0; i < CELLS; i++) {
            char ch = text.charAt(i);
            if (ch == '.' || ch == '0') {
                cells[i] = 0;
            } else if (ch >= '1' && ch <= '9') {
                cells[i] = ch - '0';
            } else {
                throw new IllegalArgumentException("Invalid character '" + ch + "' at position " + i);
            }
        }
        return new Board(cells);
    }

    public static Board fromRows(int[][] rows) {
        if (rows == null || rows.length != SIZE) {
            throw new IllegalArgumentException("Board must have 9 rows");
        }
        int[] cells = new int[CELLS];
        for (int r = 0; r < SIZE; r++) {
            if (rows[r] == null || rows[r].length != SIZE) {
                throw new IllegalArgumentException("Row " + r + " must have 9 values");
            }
            for (int c = 0; c < SIZE; c++) {
                int value = rows[r][c];
                checkValue(value);
                cells[r * SIZE + c] = value;
            }
        }
        return new Board(cells);
    }

    static Board ofCells(int[] cells) {
        return new Board(cells.clone());
    }

    public int get(int row, int col) {
        checkPosition(row, col);
        return cells[row * SIZE + col];
    }

    public Board with(int row, int col, int value) {
        checkPosition(row, col);
        checkValue(value);
        int[] copy = cells.clone();
        copy[row * SIZE + col] = value;
        return new Board(copy);
    }

    public boolean isEmpty(int row, int col) {
        return get(row, col) == 0;
    }

    public int filledCount() {
        int count = 0;
        for (int value : cells) {
            if (value != 0) {
                count++;
            }
        }
        return count;
    }

    public boolean isFull() {
        return filledCount() == CELLS;
    }

    /** Cells in the same row, column or box that already hold {@code value}. */
    public List<Cell> conflictsFor(int row, int col, int value) {
        checkPosition(row, col);
        checkValue(value);
        List<Cell> conflicts = new ArrayList<>();
        if (value == 0) {
            return conflicts;
        }
        int boxRow = row / BOX * BOX;
        int boxCol = col / BOX * BOX;
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                if (r == row && c == col) {
                    continue;
                }
                boolean sameUnit = r == row || c == col
                        || (r >= boxRow && r < boxRow + BOX && c >= boxCol && c < boxCol + BOX);
                if (sameUnit && get(r, c) == value) {
                    conflicts.add(new Cell(r, c));
                }
            }
        }
        return conflicts;
    }

    /**
     * Every filled cell whose value repeats in its row, column or box, in row-major order.
     * Both cells of a clashing pair are included, whether they are givens or player moves.
     */
    public List<Cell> conflicts() {
        List<Cell> conflicts = new ArrayList<>();
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                int value = get(r, c);
                if (value != 0 && !conflictsFor(r, c, value).isEmpty()) {
                    conflicts.add(new Cell(r, c));
                }
            }
        }
        return conflicts;
    }

    /** True when no filled cell repeats a value within its row, column or box. */
    public boolean isConsistent() {
        return conflicts().isEmpty();
    }

    public boolean isSolved() {
        return isFull() && isConsistent();
    }

    public int[][] toRows() {
        int[][] rows = new int[SIZE][SIZE];
        for (int r = 0; r < SIZE; r++) {
            System.arraycopy(cells, r * SIZE, rows[r], 0, SIZE);
        }
        return rows;
    }

    int[] cells() {
        return cells.clone();
    }

    /** 81-character form, row by row, with {@code 0} for empty cells. */
    public String asText() {
        StringBuilder sb = new StringBuilder(CELLS);
        for (int value : cells) {
            sb.append(value);
        }
        return sb.toString();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Board other && Arrays.equals(cells, other.cells);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(cells);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < SIZE; r++) {
            if (r > 0 && r % BOX == 0) {
                sb.append("------+-------+------\n");
            }
            for (int c = 0; c < SIZE; c++) {
                if (c > 0 && c % BOX == 0) {
                    sb.append("| ");
                }
                int value = get(r, c);
                sb.append(value == 0 ? "." : String.valueOf(value)).append(' ');
            }
            sb.setLength(sb.length() - 1);
            sb.append('\n');
        }
        return sb.toString();
    }

    private static void checkPosition(int row, int col) {
        if (row < 0 || row >= SIZE || col < 0 || col >= SIZE) {
            throw new IllegalArgumentException("Position out of range: (" + row + ", " + col + ")");
        }
    }

    private static void checkValue(int value) {
        if (value < 0 || value > SIZE) {
            throw new IllegalArgumentException("Value must be between 0 and 9, got " + value);
        }
    }
}
