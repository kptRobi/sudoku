package pl.sudoku.game.api;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import pl.sudoku.domain.Board;
import pl.sudoku.domain.Cell;
import pl.sudoku.game.Game;
import pl.sudoku.game.GameRepository;

@SpringBootTest
@AutoConfigureMockMvc
class GameApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    GameRepository games;

    @Test
    void startsAGame() throws Exception {
        mvc.perform(post("/api/games").contentType(MediaType.APPLICATION_JSON).content("""
                        {"difficulty": "EASY"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.difficulty").value("EASY"))
                .andExpect(jsonPath("$.board", hasSize(9)))
                .andExpect(jsonPath("$.board[0]", hasSize(9)))
                .andExpect(jsonPath("$.emptyCells").value(81 - 40));
    }

    @Test
    void rejectsAMissingDifficulty() throws Exception {
        mvc.perform(post("/api/games").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returns404ForAnUnknownGame() throws Exception {
        mvc.perform(get("/api/games/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Game not found"));
    }

    @Test
    void playsAWholeGameUntilItIsSolved() throws Exception {
        UUID id = startGame();
        Game game = games.findById(id).orElseThrow();
        Board puzzle = game.puzzleBoard();
        Board solution = solutionOf(id);

        Cell firstEmpty = firstEmptyCell(puzzle);
        int wrong = solution.get(firstEmpty.row(), firstEmpty.col()) % 9 + 1;
        move(id, firstEmpty, wrong).andExpect(status().isOk());
        mvc.perform(get("/api/games/{id}/check", id))
                .andExpect(jsonPath("$.mistakes", hasSize(1)))
                .andExpect(jsonPath("$.mistakes[0].row").value(firstEmpty.row()));

        for (int r = 0; r < Board.SIZE; r++) {
            for (int c = 0; c < Board.SIZE; c++) {
                if (puzzle.isEmpty(r, c)) {
                    move(id, new Cell(r, c), solution.get(r, c))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.conflicts", hasSize(0)));
                }
            }
        }

        mvc.perform(get("/api/games/{id}", id))
                .andExpect(jsonPath("$.status").value("SOLVED"))
                .andExpect(jsonPath("$.emptyCells").value(0));
        move(id, firstEmpty, 0).andExpect(status().isConflict());
    }

    @Test
    void refusesToOverwriteAGivenCell() throws Exception {
        UUID id = startGame();
        Board puzzle = games.findById(id).orElseThrow().puzzleBoard();
        Cell given = firstGivenCell(puzzle);

        move(id, given, 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Invalid move"));
    }

    @Test
    void validatesCellCoordinatesAndValues() throws Exception {
        UUID id = startGame();

        move(id, new Cell(9, 0), 1).andExpect(status().isBadRequest());
        move(id, new Cell(0, 0), 10).andExpect(status().isBadRequest());
    }

    @Test
    void hintRevealsOneCorrectCell() throws Exception {
        UUID id = startGame();

        mvc.perform(post("/api/games/{id}/hint", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game.hintsUsed").value(1))
                .andExpect(jsonPath("$.game.emptyCells").value(81 - 40 - 1));
    }

    private UUID startGame() throws Exception {
        String body = mvc.perform(post("/api/games").contentType(MediaType.APPLICATION_JSON).content("""
                        {"difficulty": "EASY"}
                        """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private org.springframework.test.web.servlet.ResultActions move(UUID id, Cell cell, int value) throws Exception {
        return mvc.perform(put("/api/games/{id}/cells/{row}/{col}", id, cell.row(), cell.col())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"value\": " + value + "}"));
    }

    /** The solution is not exposed by the API, so the test solves the puzzle itself. */
    private Board solutionOf(UUID id) {
        Board puzzle = games.findById(id).orElseThrow().puzzleBoard();
        return new pl.sudoku.domain.SudokuSolver().solve(puzzle).orElseThrow();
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

    private static Cell firstGivenCell(Board board) {
        for (int r = 0; r < Board.SIZE; r++) {
            for (int c = 0; c < Board.SIZE; c++) {
                if (!board.isEmpty(r, c)) {
                    return new Cell(r, c);
                }
            }
        }
        throw new IllegalStateException("no given cell");
    }
}
