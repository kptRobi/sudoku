package pl.sudoku.print;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import pl.sudoku.domain.Board;
import pl.sudoku.domain.Difficulty;
import pl.sudoku.domain.PuzzleGenerator.Puzzle;

/**
 * Renders puzzles as an A4 PDF: puzzle pages (4 boards per page) followed by solution pages
 * (12 small boards per page). Pure rendering, no randomness: the puzzles are passed in.
 */
public class PrintablePuzzles {

    static final int PUZZLES_PER_PAGE = 4;
    static final int SOLUTIONS_PER_PAGE = 12;

    private static final float MARGIN = 40;
    private static final PDType1Font BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final PDType1Font REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

    public byte[] render(Difficulty difficulty, List<Puzzle> puzzles) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("Sudoku - " + label(difficulty));
            for (int start = 0; start < puzzles.size(); start += PUZZLES_PER_PAGE) {
                int end = Math.min(start + PUZZLES_PER_PAGE, puzzles.size());
                page(document, "Sudoku - " + label(difficulty), 2, 2, start, puzzles.subList(start, end), false);
            }
            for (int start = 0; start < puzzles.size(); start += SOLUTIONS_PER_PAGE) {
                int end = Math.min(start + SOLUTIONS_PER_PAGE, puzzles.size());
                page(document, "Solutions", 3, 4, start, puzzles.subList(start, end), true);
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void page(PDDocument document, String title, int cols, int rows, int firstNumber,
                      List<Puzzle> puzzles, boolean solutions) throws IOException {
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        float width = page.getMediaBox().getWidth();
        float height = page.getMediaBox().getHeight();
        float top = height - MARGIN;
        try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
            text(cs, BOLD, 16, MARGIN, top - 12, title);
            float gridTop = top - 36;
            float cellW = (width - 2 * MARGIN) / cols;
            float cellH = (gridTop - MARGIN) / rows;
            for (int i = 0; i < puzzles.size(); i++) {
                float x0 = MARGIN + (i % cols) * cellW;
                float yTop = gridTop - (i / cols) * cellH;
                float labelH = 14;
                float size = Math.min(cellW - 24, cellH - labelH - 14);
                float bx = x0 + (cellW - size) / 2;
                text(cs, BOLD, 10, bx, yTop - 10, "#" + (firstNumber + i + 1));
                Puzzle puzzle = puzzles.get(i);
                drawBoard(cs, bx, yTop - labelH - size, size, solutions ? puzzle.solution() : puzzle.board(),
                        solutions ? puzzle.board() : null);
            }
        }
    }

    /** Draws a board; when {@code givens} is not null, cells that are not given are drawn in a lighter font. */
    private void drawBoard(PDPageContentStream cs, float x, float y, float size, Board board, Board givens)
            throws IOException {
        float cell = size / Board.SIZE;
        cs.setStrokingColor(0.55f);
        cs.setLineWidth(0.5f);
        for (int i = 0; i <= Board.SIZE; i++) {
            if (i % Board.BOX != 0) {
                line(cs, x, y + i * cell, x + size, y + i * cell);
                line(cs, x + i * cell, y, x + i * cell, y + size);
            }
        }
        cs.setStrokingColor(0f);
        cs.setLineWidth(size > 200 ? 2f : 1.2f);
        for (int i = 0; i <= Board.SIZE; i += Board.BOX) {
            line(cs, x, y + i * cell, x + size, y + i * cell);
            line(cs, x + i * cell, y, x + i * cell, y + size);
        }
        float fontSize = cell * 0.62f;
        for (int r = 0; r < Board.SIZE; r++) {
            for (int c = 0; c < Board.SIZE; c++) {
                int value = board.get(r, c);
                if (value == 0) {
                    continue;
                }
                boolean given = givens == null || givens.get(r, c) != 0;
                String digit = String.valueOf(value);
                float w = BOLD.getStringWidth(digit) / 1000 * fontSize;
                cs.setNonStrokingColor(given ? 0f : 0.5f);
                text(cs, given ? BOLD : REGULAR, fontSize,
                        x + c * cell + (cell - w) / 2,
                        y + (Board.SIZE - 1 - r) * cell + cell * 0.25f, digit);
            }
        }
        cs.setNonStrokingColor(0f);
    }

    private static void line(PDPageContentStream cs, float x1, float y1, float x2, float y2) throws IOException {
        cs.moveTo(x1, y1);
        cs.lineTo(x2, y2);
        cs.stroke();
    }

    private static void text(PDPageContentStream cs, PDType1Font font, float size, float x, float y, String text)
            throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
    }

    private static String label(Difficulty difficulty) {
        String name = difficulty.name();
        return name.charAt(0) + name.substring(1).toLowerCase();
    }
}
