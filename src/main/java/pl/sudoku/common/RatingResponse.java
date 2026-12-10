package pl.sudoku.common;

import pl.sudoku.domain.Board;
import pl.sudoku.domain.Difficulty;
import pl.sudoku.domain.TechniqueRater;
import pl.sudoku.domain.TechniqueRater.Rating;
import pl.sudoku.domain.TechniqueRater.Technique;

/**
 * Difficulty of a puzzle by the solving techniques it needs.
 *
 * @param level               EASY (naked singles only), MEDIUM (needs hidden singles) or HARD (locked candidates, pairs or more)
 * @param hardestTechnique    the hardest technique needed
 * @param solvedByTechniques  false when the known techniques get stuck and the puzzle needs more advanced ones or guessing
 */
public record RatingResponse(Difficulty level, Technique hardestTechnique, boolean solvedByTechniques) {

    private static final TechniqueRater RATER = new TechniqueRater();

    public static RatingResponse of(Board puzzle) {
        Rating rating = RATER.rate(puzzle);
        return new RatingResponse(rating.level(), rating.hardest(), rating.solved());
    }
}
