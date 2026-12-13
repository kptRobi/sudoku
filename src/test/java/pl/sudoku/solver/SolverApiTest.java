package pl.sudoku.solver;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import pl.sudoku.domain.SamplePuzzles;

@SpringBootTest
@AutoConfigureMockMvc
class SolverApiTest {

    @Autowired
    MockMvc mvc;

    @Test
    void solvesAPuzzle() throws Exception {
        solve(SamplePuzzles.PUZZLE.replace('0', '.'))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solution").value(SamplePuzzles.SOLUTION))
                .andExpect(jsonPath("$.unique").value(true))
                .andExpect(jsonPath("$.rating.level").value("EASY"))
                .andExpect(jsonPath("$.rating.solvedByTechniques").value(true));
    }

    @Test
    void ratesAPuzzleThatNeedsPairsAsHard() throws Exception {
        solve("240009600007000000316000920930100060000042080602000000000000032000800100520070000")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating.level").value("HARD"))
                .andExpect(jsonPath("$.rating.hardestTechnique").value("NAKED_PAIR"));
    }

    @Test
    void ratesAPuzzleThatNeedsAnXWingAsHard() throws Exception {
        solve("100070000086000000003000240007201009000000500200004000070100032001007905009602001")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating.level").value("HARD"))
                .andExpect(jsonPath("$.rating.hardestTechnique").value("X_WING"))
                .andExpect(jsonPath("$.rating.solvedByTechniques").value(true));
    }

    @Test
    void flagsPuzzlesWithManySolutions() throws Exception {
        solve("0".repeat(81))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unique").value(false));
    }

    @Test
    void returns422ForAnUnsolvablePuzzle() throws Exception {
        solve("11" + "0".repeat(79))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Unsolvable puzzle"));
    }

    @Test
    void returns400ForMalformedInput() throws Exception {
        solve("123").andExpect(status().isBadRequest());
    }

    private ResultActions solve(String puzzle) throws Exception {
        return mvc.perform(post("/api/solver").contentType(MediaType.APPLICATION_JSON)
                .content("{\"puzzle\": \"" + puzzle + "\"}"));
    }
}
