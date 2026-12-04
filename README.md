# Sudoku API

[![CI](https://github.com/kptRobi/sudoku/actions/workflows/ci.yml/badge.svg)](https://github.com/kptRobi/sudoku/actions/workflows/ci.yml)

A REST API for playing Sudoku: it generates puzzles with exactly one solution, keeps game sessions in a database, validates moves, gives hints and solves any puzzle you send it.

Built with Java 21 and Spring Boot 4.

## Features

- **Puzzle generator** with three difficulty levels (40, 32 and about 26 givens). Every generated puzzle has a unique solution.
- **Solver** based on backtracking with bit masks and the "fewest candidates first" heuristic; it also detects puzzles with several solutions or none.
- **Game sessions**: place or clear values, get the list of conflicting cells after each move, ask for a hint, check mistakes. A game switches to `SOLVED` when the board matches the solution.
- **Errors as RFC 9457 problem details** (`404` unknown game, `409` move on a given cell or a finished game, `422` unsolvable puzzle, `400` invalid input).
- **OpenAPI docs** with Swagger UI, health endpoint from Spring Boot Actuator.
- **H2** in memory by default, **PostgreSQL** with the `postgres` profile.

## Running

Requirements: Java 21. Docker is optional.

```bash
./mvnw spring-boot:run
```

Or with PostgreSQL in Docker:

```bash
docker compose up --build
```

Then open http://localhost:8080/swagger-ui.html.

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/games` | Start a game: `{"difficulty": "EASY" \| "MEDIUM" \| "HARD"}` |
| `GET` | `/api/games/{id}` | Current state of a game |
| `PUT` | `/api/games/{id}/cells/{row}/{col}` | Place a value: `{"value": 1-9}`, or `0` to clear; rows and columns are 0-8 |
| `POST` | `/api/games/{id}/hint` | Fill one empty or wrong cell with the correct value |
| `GET` | `/api/games/{id}/check` | List filled cells that do not match the solution |
| `POST` | `/api/solver` | Solve a puzzle: `{"puzzle": "<81 characters, 0 or . for empty>"}` |

Example:

```bash
curl -s -X POST localhost:8080/api/games \
  -H 'Content-Type: application/json' -d '{"difficulty": "MEDIUM"}'

curl -s -X PUT localhost:8080/api/games/<id>/cells/0/2 \
  -H 'Content-Type: application/json' -d '{"value": 4}'
```

A move response contains the updated game and the cells that already hold the same value in the same row, column or box, so a client can highlight them.

## Design

```
pl.sudoku
├── domain     Board (immutable 9x9), SudokuSolver, PuzzleGenerator, Difficulty
├── game       Game entity with the move/hint/check rules, GameService, repository
│   └── api    REST controller and request/response records
├── solver     REST endpoint for solving arbitrary puzzles
└── common     mapping of exceptions to problem details
```

- The domain package has no Spring dependencies and is covered by plain unit tests.
- Game rules live in the `Game` entity; the service only loads, saves and supplies the clock and random generator, which keeps the rules easy to test.
- The solution of a game is stored but never returned by the games API.
- `RandomGenerator` and `Clock` are injected, so generation and timestamps are deterministic in tests.

## Tests

```bash
./mvnw verify
```

- Unit tests for the board, solver, generator and game rules.
- API tests with MockMvc that play a whole game from start to `SOLVED`.
- `PostgresPersistenceIT` runs against a real PostgreSQL with Testcontainers; it is skipped when Docker is not available and always runs in CI.

GitHub Actions runs the full build and builds the Docker image on every push and pull request.

## Roadmap

- Database migrations with Flyway instead of `ddl-auto`
- Difficulty rating based on the solving techniques a puzzle needs, not only the number of givens
- Simple web front end
