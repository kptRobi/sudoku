package pl.sudoku.solver;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pl.sudoku.common.RatingResponse;
import pl.sudoku.domain.Board;
import pl.sudoku.domain.SudokuSolver;

@RestController
@RequestMapping("/api/solver")
@Tag(name = "Solver", description = "Solve any Sudoku puzzle")
public class SolverController {

    private final SudokuSolver solver;

    public SolverController(SudokuSolver solver) {
        this.solver = solver;
    }

    @PostMapping
    @Operation(summary = "Solve a puzzle given as 81 characters (digits, 0 or . for empty cells)")
    public SolveResponse solve(@Valid @RequestBody SolveRequest request) {
        Board puzzle = Board.parse(request.puzzle());
        Board solution = solver.solve(puzzle).orElseThrow(UnsolvablePuzzleException::new);
        boolean unique = solver.hasUniqueSolution(puzzle);
        return new SolveResponse(solution.asText(), solution.toRows(), unique, RatingResponse.of(puzzle));
    }

    public record SolveRequest(
            @NotBlank
            @Pattern(regexp = "[0-9.]{81}", message = "must be 81 characters: digits 1-9, and 0 or . for empty cells")
            String puzzle) {
    }

    /**
     * @param unique false when the puzzle has more than one solution (the first one found is returned)
     * @param rating how hard the puzzle is for a human, by the techniques it needs
     */
    public record SolveResponse(String solution, int[][] board, boolean unique, RatingResponse rating) {
    }
}
