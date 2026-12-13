package pl.sudoku.game.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import pl.sudoku.domain.Board;
import pl.sudoku.domain.Cell;
import pl.sudoku.domain.SudokuSolver;
import pl.sudoku.game.GameRepository;

/** The pause and playing time endpoints, driven by a clock the test moves by hand. */
@SpringBootTest
@AutoConfigureMockMvc
class GameClockApiTest {

    static final Instant START = Instant.parse("2026-12-12T10:00:00Z");

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    static class MutableClock extends Clock {
        private volatile Instant now = START;

        void set(Instant instant) {
            now = instant;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    MutableClock clock;

    @Autowired
    GameRepository games;

    @BeforeEach
    void resetClock() {
        clock.set(START);
    }

    @Test
    void elapsedTimeGrowsWithTheClockWhileRunning() throws Exception {
        UUID id = startGame();

        mvc.perform(get("/api/games/{id}", id)).andExpect(jsonPath("$.elapsedMillis").value(0));
        clock.advance(Duration.ofSeconds(42));
        mvc.perform(get("/api/games/{id}", id)).andExpect(jsonPath("$.elapsedMillis").value(42_000));
    }

    @Test
    void pausedTimeIsNotCounted() throws Exception {
        UUID id = startGame();
        clock.advance(Duration.ofSeconds(10));
        mvc.perform(post("/api/games/{id}/pause", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elapsedMillis").value(10_000));

        clock.advance(Duration.ofMinutes(5));
        mvc.perform(get("/api/games/{id}", id))
                .andExpect(jsonPath("$.paused").value(true))
                .andExpect(jsonPath("$.elapsedMillis").value(10_000));

        mvc.perform(post("/api/games/{id}/resume", id))
                .andExpect(jsonPath("$.paused").value(false))
                .andExpect(jsonPath("$.elapsedMillis").value(10_000));
        clock.advance(Duration.ofSeconds(5));
        mvc.perform(get("/api/games/{id}", id)).andExpect(jsonPath("$.elapsedMillis").value(15_000));
    }

    @Test
    void movesWhilePausedDoNotChangeTheBoardOrTheTime() throws Exception {
        UUID id = startGame();
        Cell empty = firstEmptyCell(games.findById(id).orElseThrow().puzzleBoard());
        mvc.perform(post("/api/games/{id}/pause", id));
        clock.advance(Duration.ofSeconds(30));

        mvc.perform(put("/api/games/{id}/cells/{r}/{c}", id, empty.row(), empty.col())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\": 1}"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/games/{id}", id))
                .andExpect(jsonPath("$.board[%d][%d]".formatted(empty.row(), empty.col())).value(0))
                .andExpect(jsonPath("$.elapsedMillis").value(0));
    }

    @Test
    void aSolvedGameKeepsItsFinalTimeAndCannotBePaused() throws Exception {
        UUID id = startGame();
        Board puzzle = games.findById(id).orElseThrow().puzzleBoard();
        Board solution = new SudokuSolver().solve(puzzle).orElseThrow();
        clock.advance(Duration.ofSeconds(100));
        for (int r = 0; r < Board.SIZE; r++) {
            for (int c = 0; c < Board.SIZE; c++) {
                if (puzzle.isEmpty(r, c)) {
                    mvc.perform(put("/api/games/{id}/cells/{r}/{c}", id, r, c)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"value\": " + solution.get(r, c) + "}"))
                            .andExpect(status().isOk());
                }
            }
        }
        clock.advance(Duration.ofHours(1));

        mvc.perform(get("/api/games/{id}", id))
                .andExpect(jsonPath("$.status").value("SOLVED"))
                .andExpect(jsonPath("$.elapsedMillis").value(100_000));
        mvc.perform(post("/api/games/{id}/pause", id)).andExpect(status().isConflict());
        mvc.perform(post("/api/games/{id}/hint", id)).andExpect(status().isConflict());
    }

    @Test
    void acceptsTheCornerCellsOfTheBoard() throws Exception {
        UUID id = startGame();
        mvc.perform(get("/api/games/{id}/check", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.mistakes").isEmpty());
        // (0,0) and (8,8) are valid coordinates: the answer is 200 or a 409 for a given cell, never 400.
        for (int rc : new int[] {0, 8}) {
            int code = mvc.perform(put("/api/games/{id}/cells/{r}/{c}", id, rc, rc)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"value\": 0}"))
                    .andReturn().getResponse().getStatus();
            org.assertj.core.api.Assertions.assertThat(code).isIn(200, 409);
        }
    }

    private UUID startGame() throws Exception {
        String body = mvc.perform(post("/api/games").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"difficulty\": \"EASY\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private static Cell firstEmptyCell(Board board) {
        for (int r = 0; r < Board.SIZE; r++) {
            for (int c = 0; c < Board.SIZE; c++) {
                if (board.isEmpty(r, c)) {
                    return new Cell(r, c);
                }
            }
        }
        throw new IllegalStateException("no empty cell");
    }
}
