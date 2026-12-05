# Sudoku API – notes for Claude Code

## Commands
- Build and run all tests: `./mvnw verify`
- Unit and API tests only: `./mvnw test`
- Run locally (H2 in memory): `./mvnw spring-boot:run`, docs at http://localhost:8080/swagger-ui.html
- Run with PostgreSQL: `docker compose up --build`

## Stack
Java 21, Spring Boot 4 (webmvc, data-jpa, validation, actuator), springdoc-openapi, H2 / PostgreSQL, JUnit 5, AssertJ, MockMvc, Testcontainers 2.

## Structure and rules
- `pl.sudoku.domain`: pure Java, no Spring. `Board` is immutable; keep it that way.
- `pl.sudoku.game`: `Game` entity holds the game rules (place, hint, mistakes). Services only orchestrate.
- `pl.sudoku.game.api` and `pl.sudoku.solver`: controllers and request/response records. Never expose the solution of a game.
- Errors are returned as `ProblemDetail` from `common.ApiExceptionHandler`.
- Inject `RandomGenerator` and `Clock`; do not call `new Random()` or `Instant.now()` in code under test.
- Integration tests that need Docker end with `IT` and use `@Testcontainers(disabledWithoutDocker = true)`.
- Every change comes with tests; `./mvnw verify` must pass before committing.
