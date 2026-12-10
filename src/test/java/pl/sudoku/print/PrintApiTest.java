package pl.sudoku.print;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class PrintApiTest {

    @Autowired
    MockMvc mvc;

    @Test
    void returnsAPdfWithRequestedNumberOfPuzzles() throws Exception {
        byte[] body = mvc.perform(get("/api/print").param("difficulty", "EASY").param("count", "6"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("sudoku-easy.pdf")))
                .andReturn().getResponse().getContentAsByteArray();

        try (PDDocument document = Loader.loadPDF(body)) {
            assertThat(document.getNumberOfPages()).isEqualTo(3); // 2 puzzle pages + 1 solutions page
        }
    }

    @Test
    void usesDefaults() throws Exception {
        mvc.perform(get("/api/print")).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("sudoku-medium.pdf")));
    }

    @Test
    void rejectsBadCountAndDifficulty() throws Exception {
        mvc.perform(get("/api/print").param("count", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/print").param("count", "41")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/print").param("difficulty", "INSANE")).andExpect(status().isBadRequest());
    }
}
