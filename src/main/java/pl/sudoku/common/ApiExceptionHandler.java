package pl.sudoku.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import pl.sudoku.game.GameNotFoundException;
import pl.sudoku.game.InvalidMoveException;
import pl.sudoku.solver.UnsolvablePuzzleException;

/** Maps domain errors to RFC 9457 problem details; validation errors are handled by the base class. */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(GameNotFoundException.class)
    ProblemDetail notFound(GameNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "Game not found", e.getMessage());
    }

    @ExceptionHandler(InvalidMoveException.class)
    ProblemDetail invalidMove(InvalidMoveException e) {
        return problem(HttpStatus.CONFLICT, "Invalid move", e.getMessage());
    }

    @ExceptionHandler(UnsolvablePuzzleException.class)
    ProblemDetail unsolvable(UnsolvablePuzzleException e) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "Unsolvable puzzle", e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException e) {
        return problem(HttpStatus.BAD_REQUEST, "Bad request", e.getMessage());
    }

    /** Last resort: unexpected failures get the same problem format, without leaking internals. */
    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception e) {
        log.error("Unexpected error", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error", "Unexpected error; please try again later");
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
