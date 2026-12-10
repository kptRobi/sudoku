package pl.sudoku.game;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.sudoku.domain.Cell;
import pl.sudoku.domain.Difficulty;
import pl.sudoku.domain.PuzzleGenerator;

@Service
@Transactional
public class GameService {

    private final GameRepository games;
    private final PuzzleGenerator generator;
    private final RandomGenerator random;
    private final Clock clock;

    public GameService(GameRepository games, PuzzleGenerator generator, RandomGenerator random, Clock clock) {
        this.games = games;
        this.generator = generator;
        this.random = random;
        this.clock = clock;
    }

    public Game start(Difficulty difficulty) {
        return games.save(Game.start(generator.generate(difficulty), clock.instant()));
    }

    @Transactional(readOnly = true)
    public Game get(UUID id) {
        return games.findById(id).orElseThrow(() -> new GameNotFoundException(id));
    }

    public MoveResult place(UUID id, int row, int col, int value) {
        Game game = get(id);
        List<Cell> conflicts = game.place(row, col, value, clock.instant());
        return new MoveResult(game, conflicts);
    }

    public HintResult hint(UUID id) {
        Game game = get(id);
        Cell cell = game.hint(random, clock.instant());
        return new HintResult(game, cell, game.board().get(cell.row(), cell.col()));
    }

    public Game pause(UUID id) {
        Game game = get(id);
        game.pause(clock.instant());
        return game;
    }

    public Game resume(UUID id) {
        Game game = get(id);
        game.resume(clock.instant());
        return game;
    }

    /** The server's current time, so responses can report the playing time of a running game. */
    public Instant now() {
        return clock.instant();
    }

    @Transactional(readOnly = true)
    public List<Cell> mistakes(UUID id) {
        return get(id).mistakes();
    }

    public record MoveResult(Game game, List<Cell> conflicts) {
    }

    public record HintResult(Game game, Cell cell, int value) {
    }
}
