package pl.sudoku.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.random.RandomGeneratorFactory;
import org.junit.jupiter.api.Test;
import pl.sudoku.domain.TechniqueRater.Rating;
import pl.sudoku.domain.TechniqueRater.Technique;

class TechniqueRaterTest {

    /** A generated puzzle that cannot be finished with naked singles alone but needs nothing harder than hidden singles. */
    private static final String HIDDEN_SINGLES_PUZZLE = "065300000340000208008245076630050090002009510050000800010000620400100000703500001";

    private final TechniqueRater rater = new TechniqueRater();

    @Test
    void aPuzzleSolvedWithNakedSinglesIsEasy() {
        Rating rating = rater.rate(Board.parse(SamplePuzzles.PUZZLE));

        assertThat(rating.solved()).isTrue();
        assertThat(rating.level()).isEqualTo(Difficulty.EASY);
        assertThat(rating.hardest()).isEqualTo(Technique.NAKED_SINGLE);
        assertThat(rating.steps()).isEqualTo(81 - Board.parse(SamplePuzzles.PUZZLE).filledCount());
    }

    @Test
    void aPuzzleThatNeedsHiddenSinglesIsMedium() {
        Rating rating = rater.rate(Board.parse(HIDDEN_SINGLES_PUZZLE));

        assertThat(rating.solved()).isTrue();
        assertThat(rating.hardest()).isEqualTo(Technique.HIDDEN_SINGLE);
        assertThat(rating.level()).isEqualTo(Difficulty.MEDIUM);
    }

    @Test
    void aSolvedBoardNeedsNoSteps() {
        Rating rating = rater.rate(Board.parse(SamplePuzzles.SOLUTION));

        assertThat(rating.solved()).isTrue();
        assertThat(rating.steps()).isZero();
        assertThat(rating.level()).isEqualTo(Difficulty.EASY);
    }

    @Test
    void aPuzzleThatNeedsLockedCandidatesIsHard() {
        Rating rating = rater.rate(Board.parse(
                "000010400000809007007000201600000000810900006300040000090600100036070580005200060"));

        assertThat(rating.solved()).isTrue();
        assertThat(rating.hardest()).isEqualTo(Technique.LOCKED_CANDIDATES);
        assertThat(rating.level()).isEqualTo(Difficulty.HARD);
    }

    @Test
    void aPuzzleThatNeedsNakedPairsIsHard() {
        Rating rating = rater.rate(Board.parse(
                "240009600007000000316000920930100060000042080602000000000000032000800100520070000"));

        assertThat(rating.solved()).isTrue();
        assertThat(rating.hardest()).isEqualTo(Technique.NAKED_PAIR);
        assertThat(rating.level()).isEqualTo(Difficulty.HARD);
    }

    @Test
    void aPuzzleBeyondTheKnownTechniquesIsHard() {
        Rating rating = rater.rate(Board.parse(
                "8..........36......7..9.2...5...7.......457.....1...3...1....68..85...1..9....4.."));

        assertThat(rating.solved()).isFalse();
        assertThat(rating.hardest()).isEqualTo(Technique.BEYOND_KNOWN_TECHNIQUES);
        assertThat(rating.level()).isEqualTo(Difficulty.HARD);
    }

    @Test
    void anEmptyBoardIsStuckImmediately() {
        Rating rating = rater.rate(Board.empty());

        assertThat(rating.solved()).isFalse();
        assertThat(rating.steps()).isZero();
    }

    @Test
    void ratingsOfGeneratedPuzzlesAreConsistent() {
        var solver = new SudokuSolver();
        var generator = new PuzzleGenerator(solver, RandomGeneratorFactory.of("L64X128MixRandom").create(7));
        for (int i = 0; i < 20; i++) {
            Board puzzle = generator.generate(Difficulty.MEDIUM).board();

            Rating rating = rater.rate(puzzle);

            assertThat(rating.solved()).isEqualTo(rating.hardest() != Technique.BEYOND_KNOWN_TECHNIQUES);
        }
    }

    @Test
    void refusesAPuzzleWithRepeatedDigits() {
        assertThatThrownBy(() -> rater.rate(Board.parse("11" + "0".repeat(79))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
