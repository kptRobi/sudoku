package pl.sudoku.print;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pl.sudoku.domain.Difficulty;
import pl.sudoku.domain.PuzzleGenerator;
import pl.sudoku.domain.PuzzleGenerator.Puzzle;

@RestController
@RequestMapping("/api/print")
@Tag(name = "Print", description = "Printable puzzle sheets")
public class PrintController {

    static final int MAX_PUZZLES = 40;

    private final PuzzleGenerator generator;
    private final PrintablePuzzles printable = new PrintablePuzzles();

    public PrintController(PuzzleGenerator generator) {
        this.generator = generator;
    }

    @GetMapping(produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "PDF with freshly generated puzzles (4 per page) and a solutions section at the end")
    public ResponseEntity<byte[]> pdf(
            @RequestParam(defaultValue = "MEDIUM") Difficulty difficulty,
            @RequestParam(defaultValue = "4") @Min(1) @Max(MAX_PUZZLES) int count) {
        List<Puzzle> puzzles = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            puzzles.add(generator.generate(difficulty));
        }
        byte[] body = printable.render(difficulty, puzzles);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("sudoku-" + difficulty.name().toLowerCase() + ".pdf").build().toString())
                .contentType(MediaType.APPLICATION_PDF)
                .body(body);
    }
}
