# Sudoku API

[![CI](https://github.com/kptRobi/sudoku/actions/workflows/ci.yml/badge.svg)](https://github.com/kptRobi/sudoku/actions/workflows/ci.yml)

A REST API for playing Sudoku: it generates puzzles with exactly one solution, keeps game sessions in a database, validates moves, gives hints and solves any puzzle you send it.

Built with Java 21 and Spring Boot 4.

## Features

- **Puzzle generator** with three difficulty levels (about 40, 32 and 26 givens) that are also checked against the technique rating. Every generated puzzle has a unique solution.
- **Technique rating**: `POST /api/solver` and every game response include a `rating` that says how hard the puzzle is for a human: `EASY` (naked singles only), `MEDIUM` (needs hidden singles) or `HARD` (needs locked candidates, naked or hidden pairs or X-Wing, or the known techniques get stuck and advanced techniques or guessing are needed). A generated game of a given difficulty has exactly that rating: the generator starts from the number of givens and retries until the rating matches.
- **Solver** based on backtracking with bit masks and the "fewest candidates first" heuristic; it also detects puzzles with several solutions or none.
- **Game sessions**: place or clear values, get the list of conflicting cells after each move (and in every game response, so the web front end keeps highlighting all clashes), ask for a hint, check mistakes. A game switches to `SOLVED` when the board matches the solution.
- **Errors as RFC 9457 problem details** (`404` unknown game, `409` move on a given cell or a finished game, `422` unsolvable puzzle, `400` invalid input).
- **OpenAPI docs** with Swagger UI, health endpoint from Spring Boot Actuator.
- **H2** in memory by default, **PostgreSQL** with the `postgres` profile. The schema is managed by **Flyway** migrations in `src/main/resources/db/migration`; Hibernate only validates it. Databases created by earlier versions are adopted automatically (baseline at version 1). Change the schema by adding a new `V<n>__description.sql`, never by editing an applied one.

## Running

Requirements: Java 21. Docker is optional.

```bash
./mvnw spring-boot:run
```

Or with PostgreSQL in Docker:

```bash
docker compose up --build
```

Then open http://localhost:8080/ to play, or http://localhost:8080/swagger-ui.html for the API docs.

## Play in the browser

The application serves a small web front end at http://localhost:8080/. It is plain HTML, CSS and JavaScript in `src/main/resources/static` (no framework, no build step) and uses only the games API below, so it never sees the solution.

- Pick a difficulty (Easy, Medium, Hard) and start a new game. Puzzle cells are locked and shown in bold on a grey background; your digits are blue.
- Type digits **1-9** on the keyboard, clear a cell with **Backspace**, **Delete** or **0**, move with the **arrow keys**. On a phone, tap a cell and use the on-screen keypad.
- After each move the cells that clash with it (as returned by the API) are highlighted. The row, column and box of the selected cell and every cell with the same digit are highlighted too.
- **Pencil marks and undo**: press **N** (or the *Notatki* button) to switch to notes mode, where digits toggle small candidate notes in empty cells; placing a digit clears that cell's notes and removes the digit from the notes in its row, column and box. **Ctrl+Z** (or *Cofnij*) undoes the last move or note change. Notes and the undo history live in `localStorage` only; the API is unchanged.
- **Hint** fills one cell (`POST /hint`), **Check** marks wrong cells in red (`GET /check`).
- **Pauza / Wznów** stops the clock on the server and hides the board; moves and hints are refused until you resume.
- A timer, the number of hints and the number of empty cells are shown above the board; solving the puzzle shows a summary with your time and hints.
- The game id is kept in `localStorage`, so refreshing the page continues the same game. The time is the playing time counted by the server (`elapsedMillis`, without pauses), so it keeps running while the page is closed unless the game is paused.
- Errors such as an unknown game (for example after a restart with the in-memory database) or an unreachable server are shown above the board.

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/games` | Start a game: `{"difficulty": "EASY" \| "MEDIUM" \| "HARD"}` |
| `GET` | `/api/games/{id}` | Current state of a game |
| `PUT` | `/api/games/{id}/cells/{row}/{col}` | Place a value: `{"value": 1-9}`, or `0` to clear; rows and columns are 0-8 |
| `POST` | `/api/games/{id}/hint` | Fill one empty or wrong cell with the correct value |
| `POST` | `/api/games/{id}/pause` | Stop the clock; moves and hints return `409` until the game is resumed |
| `POST` | `/api/games/{id}/resume` | Start the clock again |
| `GET` | `/api/games/{id}/check` | List filled cells that do not match the solution |
| `POST` | `/api/solver` | Solve a puzzle: `{"puzzle": "<81 characters, 0 or . for empty>"}` |
| `GET` | `/api/print?difficulty=MEDIUM&count=4` | PDF for printing: 4 puzzles per page plus solution pages (count 1-40) |

Example:

```bash
curl -s -X POST localhost:8080/api/games \
  -H 'Content-Type: application/json' -d '{"difficulty": "MEDIUM"}'

curl -s -X PUT localhost:8080/api/games/<id>/cells/0/2 \
  -H 'Content-Type: application/json' -d '{"value": 4}'
```

Game responses carry `paused` and `elapsedMillis`, the playing time computed by the server without paused time (final once the game is solved).

A move response contains the updated game and the cells that already hold the same value in the same row, column or box, so a client can highlight them.

## Scanning a puzzle from a photo

`tools/scanner` is a small Python tool that reads a puzzle from a photo or screenshot and can solve it with this API: `python -m sudoku_scan photo.jpg --solve`. See [tools/scanner/README.md](tools/scanner/README.md).

## Live camera overlay
Open `/camera.html` (link "Kamera" on the main page), turn the camera on and point it at a printed or drawn Sudoku: once the grid is read, the missing digits are drawn over the picture, following the perspective of the page. "Wczytaj zdjęcie" does the same for a photo from disk, which also works where the browser refuses the camera.

Everything is plain JavaScript in the browser (`scan.js` finds the grid, flattens it and reads the digits by matching them against digits rendered from the fonts of the device; `camera.js` is the page). Frames never leave the browser; only the 81-character puzzle is sent to `POST /api/solver`, once per puzzle (read three times in a row, then cached). The browser allows the camera only on https or `localhost`.

## Design

```
pl.sudoku
├── domain     Board (immutable 9x9), SudokuSolver, PuzzleGenerator, Difficulty
├── game       Game entity with the move/hint/check rules, GameService, repository
│   └── api    REST controller and request/response records
├── solver     REST endpoint for solving arbitrary puzzles
└── common     mapping of exceptions to problem details

src/main/resources/static   web front end: index.html, style.css, app.js, notes.js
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
- A MockMvc test checks that the web front end (`/`, `index.html`, `app.js`, `notes.js`, `style.css`) is served.
- Unit tests of the pencil marks and undo logic (`src/main/resources/static/notes.js`) run with `node --test 'src/test/js/*.test.js'` (Node 20+); CI runs them before the Maven build.
- `PostgresPersistenceIT` runs against a real PostgreSQL with Testcontainers; it is skipped when Docker is not available and always runs in CI.

GitHub Actions runs the full build and builds the Docker image on every push and pull request.

## Roadmap
- More techniques in the rater (for example Y-Wing or swordfish) to tell apart the puzzles now rated `HARD`; the level stays `HARD` for all of them
