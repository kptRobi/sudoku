package pl.sudoku.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Every error of the API, whatever its cause, comes back as an RFC 9457 problem with status, title and detail. */
@SpringBootTest
@AutoConfigureMockMvc
class ErrorFormatApiTest {

    private static final String PROBLEM_JSON = "application/problem+json";

    @Autowired
    MockMvc mvc;

    @Test
    void malformedJsonIs400() throws Exception {
        assertProblem(mvc.perform(post("/api/games").contentType(MediaType.APPLICATION_JSON).content("{nope")), 400);
    }

    @Test
    void missingBodyIs400() throws Exception {
        assertProblem(mvc.perform(post("/api/games").contentType(MediaType.APPLICATION_JSON)), 400);
    }

    @Test
    void unknownDifficultyIs400() throws Exception {
        assertProblem(mvc.perform(post("/api/games").contentType(MediaType.APPLICATION_JSON)
                .content("{\"difficulty\": \"INSANE\"}")), 400);
    }

    @Test
    void missingDifficultyIs400() throws Exception {
        assertProblem(mvc.perform(post("/api/games").contentType(MediaType.APPLICATION_JSON).content("{}")), 400);
    }

    @Test
    void notAUuidIs400() throws Exception {
        assertProblem(mvc.perform(get("/api/games/{id}", "not-a-uuid")), 400);
    }

    @Test
    void nonNumericCellCoordinateIs400() throws Exception {
        assertProblem(mvc.perform(put("/api/games/{id}/cells/x/0", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content("{\"value\": 1}")), 400);
    }

    @Test
    void outOfRangeCoordinateIs400BeforeTheGameIsLookedUp() throws Exception {
        assertProblem(mvc.perform(put("/api/games/{id}/cells/9/0", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content("{\"value\": 1}")), 400);
        assertProblem(mvc.perform(put("/api/games/{id}/cells/0/-1", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content("{\"value\": 1}")), 400);
    }

    @Test
    void outOfRangeValueIs400() throws Exception {
        assertProblem(mvc.perform(put("/api/games/{id}/cells/0/0", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content("{\"value\": -1}")), 400);
    }

    @Test
    void missingValueIs400() throws Exception {
        assertProblem(mvc.perform(put("/api/games/{id}/cells/0/0", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content("{}")), 400);
    }

    @Test
    void solverRejectsMissingBlankAndInvalidPuzzles() throws Exception {
        assertProblem(solver("{}"), 400);
        assertProblem(solver("{\"puzzle\": \"\"}"), 400);
        assertProblem(solver("{\"puzzle\": null}"), 400);
        assertProblem(solver("{\"puzzle\": \"" + "x".repeat(81) + "\"}"), 400);
        assertProblem(solver("{\"puzzle\": \"" + "0".repeat(82) + "\"}"), 400);
        assertProblem(solver("{\"puzzle\": 123}"), 400);
    }

    @Test
    void unknownGameIs404() throws Exception {
        assertProblem(mvc.perform(post("/api/games/{id}/hint", UUID.randomUUID())), 404);
        assertProblem(mvc.perform(get("/api/games/{id}/check", UUID.randomUUID())), 404);
        assertProblem(mvc.perform(put("/api/games/{id}/cells/0/0", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content("{\"value\": 1}")), 404);
    }

    @Test
    void unsupportedMethodIs405() throws Exception {
        assertProblem(mvc.perform(delete("/api/games/{id}", UUID.randomUUID())), 405);
    }

    @Test
    void unsupportedContentTypeIs415() throws Exception {
        assertProblem(mvc.perform(post("/api/solver").contentType(MediaType.TEXT_PLAIN).content("x")), 415);
    }

    @Test
    void unknownPathIs404() throws Exception {
        assertProblem(mvc.perform(get("/api/nothing-here")), 404);
    }

    @Test
    void printRejectsNonNumericCount() throws Exception {
        assertProblem(mvc.perform(get("/api/print").param("count", "many")), 400);
    }

    private ResultActions solver(String json) throws Exception {
        return mvc.perform(post("/api/solver").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static void assertProblem(ResultActions result, int status) throws Exception {
        result.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }
}
