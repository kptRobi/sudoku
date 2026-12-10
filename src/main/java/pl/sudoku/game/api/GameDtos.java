package pl.sudoku.game.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import pl.sudoku.common.RatingResponse;
import pl.sudoku.domain.Board;
import pl.sudoku.domain.Cell;
import pl.sudoku.domain.Difficulty;
import pl.sudoku.game.Game;
import pl.sudoku.game.GameStatus;

/** Request and response bodies of the games API. */
public final class GameDtos {

    private GameDtos() {
    }

    public record NewGameRequest(@NotNull Difficulty difficulty) {
    }

    public record MoveRequest(@Min(0) @Max(9) int value) {
    }

    /**
     * @param puzzle the original puzzle (0 = empty); non-zero cells cannot be changed
     * @param board     the player's current board
     * @param conflicts every filled cell whose value repeats in its row, column or box
     * @param paused    true while the clock is stopped; moves and hints are refused then
     * @param rating    how hard the puzzle is for a human, by the techniques it needs
     * @param elapsedMillis playing time so far, without pauses (final for a solved game)
     */
    public record GameResponse(
            UUID id,
            Difficulty difficulty,
            GameStatus status,
            int[][] puzzle,
            int[][] board,
            List<Cell> conflicts,
            int emptyCells,
            int hintsUsed,
            Instant createdAt,
            Instant updatedAt,
            boolean paused,
            long elapsedMillis,
            RatingResponse rating) {

        /** @param now the server time, used to compute the playing time of a running game */
        static GameResponse of(Game game, Instant now) {
            Board board = game.board();
            return new GameResponse(
                    game.getId(),
                    game.getDifficulty(),
                    game.getStatus(),
                    game.puzzleBoard().toRows(),
                    board.toRows(),
                    board.conflicts(),
                    Board.CELLS - board.filledCount(),
                    game.getHintsUsed(),
                    game.getCreatedAt(),
                    game.getUpdatedAt(),
                    game.isPaused(),
                    game.playingTime(now).toMillis(),
                    RatingResponse.of(game.puzzleBoard()));
        }
    }

    public record MoveResponse(GameResponse game, List<Cell> conflicts) {
    }

    public record HintResponse(Cell cell, int value, GameResponse game) {
    }

    public record CheckResponse(GameStatus status, List<Cell> mistakes) {
    }
}
