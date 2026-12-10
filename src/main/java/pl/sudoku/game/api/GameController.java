package pl.sudoku.game.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pl.sudoku.game.Game;
import pl.sudoku.game.GameService;
import pl.sudoku.game.GameService.HintResult;
import pl.sudoku.game.GameService.MoveResult;
import pl.sudoku.game.api.GameDtos.CheckResponse;
import pl.sudoku.game.api.GameDtos.GameResponse;
import pl.sudoku.game.api.GameDtos.HintResponse;
import pl.sudoku.game.api.GameDtos.MoveRequest;
import pl.sudoku.game.api.GameDtos.MoveResponse;
import pl.sudoku.game.api.GameDtos.NewGameRequest;

@RestController
@RequestMapping("/api/games")
@Tag(name = "Games", description = "Start a game, make moves, ask for hints and check progress")
public class GameController {

    private final GameService service;

    public GameController(GameService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Start a new game with a freshly generated, uniquely solvable puzzle")
    public ResponseEntity<GameResponse> start(@Valid @RequestBody NewGameRequest request) {
        Game game = service.start(request.difficulty());
        return ResponseEntity.created(URI.create("/api/games/" + game.getId())).body(GameResponse.of(game, service.now()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get the current state of a game")
    public GameResponse get(@PathVariable UUID id) {
        return GameResponse.of(service.get(id), service.now());
    }

    @PutMapping("/{id}/cells/{row}/{col}")
    @Operation(summary = "Put a value (1-9) in a cell, or 0 to clear it; returns conflicting cells")
    public MoveResponse place(@PathVariable UUID id,
                              @PathVariable @Min(0) @Max(8) int row,
                              @PathVariable @Min(0) @Max(8) int col,
                              @Valid @RequestBody MoveRequest request) {
        MoveResult result = service.place(id, row, col, request.value());
        return new MoveResponse(GameResponse.of(result.game(), service.now()), result.conflicts());
    }

    @PostMapping("/{id}/hint")
    @Operation(summary = "Fill one empty or wrong cell with the correct value")
    public HintResponse hint(@PathVariable UUID id) {
        HintResult result = service.hint(id);
        return new HintResponse(result.cell(), result.value(), GameResponse.of(result.game(), service.now()));
    }

    @PostMapping("/{id}/pause")
    @Operation(summary = "Pause the game: the playing time stops and moves are refused until it is resumed")
    public GameResponse pause(@PathVariable UUID id) {
        return GameResponse.of(service.pause(id), service.now());
    }

    @PostMapping("/{id}/resume")
    @Operation(summary = "Resume a paused game")
    public GameResponse resume(@PathVariable UUID id) {
        return GameResponse.of(service.resume(id), service.now());
    }

    @GetMapping("/{id}/check")
    @Operation(summary = "List filled cells that do not match the solution")
    public CheckResponse check(@PathVariable UUID id) {
        Game game = service.get(id);
        return new CheckResponse(game.getStatus(), service.mistakes(id));
    }
}
