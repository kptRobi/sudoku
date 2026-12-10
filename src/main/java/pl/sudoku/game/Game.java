package pl.sudoku.game;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.random.RandomGenerator;
import pl.sudoku.domain.Board;
import pl.sudoku.domain.Cell;
import pl.sudoku.domain.Difficulty;
import pl.sudoku.domain.PuzzleGenerator.Puzzle;

/** A single game session: the original puzzle, its solution and the player's current board. */
@Entity
@Table(name = "games")
public class Game {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Difficulty difficulty;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private GameStatus status;

    @Column(nullable = false, length = Board.CELLS)
    private String puzzle;

    @Column(nullable = false, length = Board.CELLS)
    private String solution;

    @Column(name = "current_board", nullable = false, length = Board.CELLS)
    private String current;

    @Column(nullable = false)
    private int hintsUsed;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    /** When the current pause started; {@code null} while the game is running. */
    private Instant pausedAt;

    /** Total time spent in earlier, finished pauses. */
    @Column(nullable = false)
    private long pausedMillis;

    @Version
    private long version;

    protected Game() {
        // for JPA
    }

    public static Game start(Puzzle generated, Instant now) {
        Game game = new Game();
        game.id = UUID.randomUUID();
        game.difficulty = generated.difficulty();
        game.status = GameStatus.IN_PROGRESS;
        game.puzzle = generated.board().asText();
        game.solution = generated.solution().asText();
        game.current = game.puzzle;
        game.createdAt = now;
        game.updatedAt = now;
        return game;
    }

    /**
     * Puts {@code value} (0 clears the cell) at the given position.
     *
     * @return cells that already hold the same value in the same row, column or box
     */
    public List<Cell> place(int row, int col, int value, Instant now) {
        requireInProgress();
        requireNotPaused();
        if (!puzzleBoard().isEmpty(row, col)) {
            throw new InvalidMoveException("Cell (" + row + ", " + col + ") is part of the puzzle and cannot be changed");
        }
        Board next = board().with(row, col, value);
        current = next.asText();
        updatedAt = now;
        if (next.equals(solutionBoard())) {
            status = GameStatus.SOLVED;
        }
        return next.conflictsFor(row, col, value);
    }

    /** Fills one random empty or wrong cell with the correct value. */
    public Cell hint(RandomGenerator random, Instant now) {
        requireInProgress();
        requireNotPaused();
        Board board = board();
        Board solved = solutionBoard();
        List<Cell> open = new ArrayList<>();
        for (int r = 0; r < Board.SIZE; r++) {
            for (int c = 0; c < Board.SIZE; c++) {
                if (board.get(r, c) != solved.get(r, c)) {
                    open.add(new Cell(r, c));
                }
            }
        }
        Cell cell = open.get(random.nextInt(open.size()));
        place(cell.row(), cell.col(), solved.get(cell.row(), cell.col()), now);
        hintsUsed++;
        return cell;
    }

    /** Filled cells whose value differs from the solution. */
    public List<Cell> mistakes() {
        Board board = board();
        Board solved = solutionBoard();
        List<Cell> wrong = new ArrayList<>();
        for (int r = 0; r < Board.SIZE; r++) {
            for (int c = 0; c < Board.SIZE; c++) {
                int value = board.get(r, c);
                if (value != 0 && value != solved.get(r, c)) {
                    wrong.add(new Cell(r, c));
                }
            }
        }
        return wrong;
    }

    /** Stops the clock. Pausing a paused game changes nothing. */
    public void pause(Instant now) {
        requireInProgress();
        if (pausedAt == null) {
            pausedAt = now;
            updatedAt = now;
        }
    }

    /** Starts the clock again. Resuming a running game changes nothing. */
    public void resume(Instant now) {
        requireInProgress();
        if (pausedAt != null) {
            pausedMillis += Math.max(0, Duration.between(pausedAt, now).toMillis());
            pausedAt = null;
            updatedAt = now;
        }
    }

    public boolean isPaused() {
        return pausedAt != null;
    }

    /**
     * Playing time without pauses: until the winning move for a solved game, until the pause began
     * for a paused one, otherwise until {@code now}.
     */
    public Duration playingTime(Instant now) {
        Instant end = status == GameStatus.SOLVED ? updatedAt : (pausedAt != null ? pausedAt : now);
        long millis = Duration.between(createdAt, end).toMillis() - pausedMillis;
        return Duration.ofMillis(Math.max(0, millis));
    }

    private void requireNotPaused() {
        if (pausedAt != null) {
            throw new InvalidMoveException("Game " + id + " is paused; resume it first");
        }
    }

    private void requireInProgress() {
        if (status == GameStatus.SOLVED) {
            throw new InvalidMoveException("Game " + id + " is already solved");
        }
    }

    public UUID getId() {
        return id;
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }

    public GameStatus getStatus() {
        return status;
    }

    public int getHintsUsed() {
        return hintsUsed;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Board board() {
        return Board.parse(current);
    }

    public Board puzzleBoard() {
        return Board.parse(puzzle);
    }

    Board solutionBoard() {
        return Board.parse(solution);
    }
}
