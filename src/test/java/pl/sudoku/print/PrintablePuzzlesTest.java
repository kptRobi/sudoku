package pl.sudoku.print;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import pl.sudoku.domain.Difficulty;
import pl.sudoku.domain.PuzzleGenerator;
import pl.sudoku.domain.PuzzleGenerator.Puzzle;
import pl.sudoku.domain.SudokuSolver;

class PrintablePuzzlesTest {

    private final PuzzleGenerator generator = new PuzzleGenerator(new SudokuSolver(), new SplittableRandom(3));

    @Test
    void putsFourPuzzlesPerPageAndThenASolutionsPage() throws IOException {
        byte[] pdf = new PrintablePuzzles().render(Difficulty.EASY, puzzles(5));

        try (PDDocument document = Loader.loadPDF(pdf)) {
            // 5 puzzles -> 2 puzzle pages, 5 solutions -> 1 solutions page
            assertThat(document.getNumberOfPages()).isEqualTo(3);
            String first = text(document, 1);
            assertThat(first).contains("Sudoku - Easy", "#1", "#4").doesNotContain("#5");
            assertThat(text(document, 2)).contains("#5");
            assertThat(text(document, 3)).contains("Solutions", "#1", "#5");
        }
    }

    @Test
    void solutionsPageShowsEveryCellFilled() throws IOException {
        List<Puzzle> puzzles = puzzles(1);
        byte[] pdf = new PrintablePuzzles().render(Difficulty.HARD, puzzles);

        try (PDDocument document = Loader.loadPDF(pdf)) {
            String digits = text(document, 2).replaceAll("\\D", "");
            // "#1" label contributes one digit, then 81 solution digits
            assertThat(digits).hasSize(82);
            assertThat(digits.substring(1)).hasSize(81).doesNotContain("0");
            String puzzleDigits = text(document, 1).replaceAll("\\D", "");
            assertThat(puzzleDigits).hasSize(1 + puzzles.get(0).board().filledCount());
        }
    }

    private List<Puzzle> puzzles(int count) {
        List<Puzzle> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(generator.generate(Difficulty.EASY));
        }
        return list;
    }

    private static String text(PDDocument document, int page) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        return stripper.getText(document);
    }
}
