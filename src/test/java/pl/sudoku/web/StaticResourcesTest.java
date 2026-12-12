package pl.sudoku.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class StaticResourcesTest {

    @Autowired
    MockMvc mvc;

    @Test
    void servesTheWelcomePageAtTheRoot() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));
    }

    @Test
    void servesTheIndexPage() throws Exception {
        mvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/html"))
                .andExpect(content().string(containsString("<script src=\"app.js\" defer></script>")))
                .andExpect(content().string(containsString("href=\"style.css\"")))
                .andExpect(content().string(containsString("<script src=\"notes.js\" defer></script>")))
                .andExpect(content().string(containsString("id=\"notes-toggle\"")))
                .andExpect(content().string(containsString("id=\"undo\"")))
                .andExpect(content().string(containsString("id=\"pause\"")))
                .andExpect(content().string(containsString("id=\"board\"")));
    }

    @Test
    void servesTheScript() throws Exception {
        mvc.perform(get("/app.js"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/javascript"))
                .andExpect(content().string(containsString("/api/games")))
                .andExpect(content().string(containsString("/pause")))
                .andExpect(content().string(containsString("/resume")));
    }

    @Test
    void servesTheNotesScript() throws Exception {
        mvc.perform(get("/notes.js"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/javascript"))
                .andExpect(content().string(containsString("afterPlace")));
    }

    @Test
    void servesTheCameraPageAndItsScripts() throws Exception {
        mvc.perform(get("/camera.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/html"))
                .andExpect(content().string(containsString("<script src=\"scan.js\" defer></script>")))
                .andExpect(content().string(containsString("<script src=\"camera.js\" defer></script>")))
                .andExpect(content().string(containsString("id=\"overlay\"")));
        mvc.perform(get("/scan.js"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/javascript"))
                .andExpect(content().string(containsString("findGrid")));
        mvc.perform(get("/camera.js"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/javascript"))
                .andExpect(content().string(containsString("/api/solver")));
        mvc.perform(get("/camera.css"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/css"));
    }

    @Test
    void servesTheStylesheet() throws Exception {
        mvc.perform(get("/style.css"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/css"));
    }

    @Test
    void staticResourcesDoNotShadowTheApi() throws Exception {
        mvc.perform(get("/api/games/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Game not found"));
    }
}
