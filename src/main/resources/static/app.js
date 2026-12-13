"use strict";

// Sudoku in the browser: talks only to the games API (/api/games) and never sees the solution.

const SIZE = 9;
const STORAGE_KEY = "sudoku.gameId";
const NOTES_PREFIX = "sudoku.notes.";
const A11y = window.SudokuA11y; // a11y.js: texts for screen readers
const Notes = window.SudokuNotes; // notes.js: pure helpers for pencil marks and the undo history
const DIFFICULTY_LABELS = { EASY: "Easy", MEDIUM: "Medium", HARD: "Hard" };

// ---------------------------------------------------------------------------
// API client
// ---------------------------------------------------------------------------

class ApiError extends Error {
    constructor(status, title, detail) {
        super(detail || title);
        this.status = status;
        this.title = title;
        this.detail = detail;
    }
}

async function request(method, path, body) {
    const options = { method, headers: { Accept: "application/json, application/problem+json" } };
    if (body !== undefined) {
        options.headers["Content-Type"] = "application/json";
        options.body = JSON.stringify(body);
    }
    let response;
    try {
        response = await fetch(path, options);
    } catch (e) {
        throw new ApiError(0, "Serwer nie odpowiada", "Sprawdź, czy aplikacja działa, i spróbuj ponownie.");
    }
    const text = await response.text();
    let data = null;
    if (text) {
        try {
            data = JSON.parse(text);
        } catch (e) {
            data = null;
        }
    }
    if (!response.ok) {
        // Errors come as RFC 9457 problem details: { status, title, detail }.
        const title = (data && data.title) || `Błąd serwera (${response.status})`;
        const detail = data && data.detail;
        throw new ApiError(response.status, title, detail);
    }
    return data;
}

const api = {
    createGame: (difficulty) => request("POST", "/api/games", { difficulty }),
    loadGame: (id) => request("GET", `/api/games/${encodeURIComponent(id)}`),
    placeValue: (id, row, col, value) =>
        request("PUT", `/api/games/${encodeURIComponent(id)}/cells/${row}/${col}`, { value }),
    requestHint: (id) => request("POST", `/api/games/${encodeURIComponent(id)}/hint`),
    pauseGame: (id) => request("POST", `/api/games/${encodeURIComponent(id)}/pause`),
    resumeGame: (id) => request("POST", `/api/games/${encodeURIComponent(id)}/resume`),
    checkGame: (id) => request("GET", `/api/games/${encodeURIComponent(id)}/check`),
};

// Requests that change or read a game run one after another, so quick typing never sends
// parallel updates of the same game and responses are applied in the order of the moves.
let queue = Promise.resolve();

function enqueue(task) {
    const run = queue.then(task);
    queue = run.catch(() => {});
    return run;
}

// ---------------------------------------------------------------------------
// State
// ---------------------------------------------------------------------------

const state = {
    game: null, // last GameResponse from the server: the only source of truth for the board
    selected: { row: 0, col: 0 },
    mistakes: new Set(), // "r,c" keys from the last check, removed when the cell changes
    hintCell: null, // "r,c" of the last hint, highlighted for a moment
    busy: false, // true while a game is being created or loaded
    notes: {}, // pencil marks of the current game: { "r,c": [digits] }, kept in localStorage only
    history: [], // undo stack of the current game, kept in localStorage only
    notesMode: false, // digits toggle pencil marks instead of placing values
};

const key = (row, col) => `${row},${col}`;
const isSolved = () => state.game !== null && state.game.status === "SOLVED";
const isGiven = (row, col) => state.game !== null && state.game.puzzle[row][col] !== 0;
const isPaused = () => state.game !== null && state.game.paused === true;
const canPlay = () => state.game !== null && !state.busy && !isSolved() && !isPaused();

// The server counts the playing time without pauses (elapsedMillis, as of the response). The browser only
// adds the time since the response arrived while the game is running, so a wrong local clock changes nothing.
function stamp(game) {
    game.receivedAt = Date.now();
    return game;
}

// The server lists every cell that clashes with another one in its row, column or box, so the
// highlighting follows the whole board (every move, hints, a reload), not only the last move.
function conflictKeys(game) {
    return new Set(game && Array.isArray(game.conflicts) ? game.conflicts.map((c) => key(c.row, c.col)) : []);
}

// ---------------------------------------------------------------------------
// DOM
// ---------------------------------------------------------------------------

const el = {
    board: document.getElementById("board"),
    difficulty: document.getElementById("difficulty"),
    newGame: document.getElementById("new-game"),
    hint: document.getElementById("hint"),
    check: document.getElementById("check"),
    pause: document.getElementById("pause"),
    notesToggle: document.getElementById("notes-toggle"),
    undo: document.getElementById("undo"),
    keypad: document.querySelector(".keypad"),
    timer: document.getElementById("timer"),
    hintsUsed: document.getElementById("hints-used"),
    emptyCells: document.getElementById("empty-cells"),
    message: document.getElementById("message"),
    announce: document.getElementById("sr-announce"),
    keys: Array.from(document.querySelectorAll(".key")),
    dialog: document.getElementById("solved-dialog"),
    dialogSummary: document.getElementById("solved-summary"),
    dialogNewGame: document.getElementById("dialog-new-game"),
    dialogClose: document.getElementById("dialog-close"),
};

const cells = [];

function buildBoard() {
    for (let row = 0; row < SIZE; row++) {
        const rowEl = document.createElement("div");
        rowEl.setAttribute("role", "row");
        rowEl.setAttribute("aria-rowindex", String(row + 1));
        rowEl.className = "board-row";
        cells.push([]);
        for (let col = 0; col < SIZE; col++) {
            const cell = document.createElement("button");
            cell.type = "button";
            cell.className = `cell r${row} c${col}`;
            cell.setAttribute("role", "gridcell");
            cell.setAttribute("aria-colindex", String(col + 1));
            cell.dataset.row = row;
            cell.dataset.col = col;
            cell.tabIndex = -1;
            rowEl.appendChild(cell);
            cells[row].push(cell);
        }
        el.board.appendChild(rowEl);
    }
}

function showMessage(text, kind) {
    el.message.textContent = text || "";
    el.message.className = "message" + (kind ? ` ${kind}` : "");
}

// Short status for screen readers in a separate live region, so the visible message stays clean.
function announce(text) {
    el.announce.textContent = "";
    // Clearing first makes a repeated identical text be read again.
    setTimeout(() => (el.announce.textContent = text), 50);
}

function showError(error) {
    if (error instanceof ApiError) {
        const text = error.detail && error.detail !== error.title ? `${error.title}: ${error.detail}` : error.title;
        showMessage(text, "error");
    } else {
        console.error(error);
        showMessage("Wystąpił nieoczekiwany błąd.", "error");
    }
}

function formatTime(ms) {
    const total = Math.max(0, Math.floor(ms / 1000));
    const hours = Math.floor(total / 3600);
    const minutes = Math.floor((total % 3600) / 60);
    const seconds = total % 60;
    const mmss = `${String(minutes).padStart(2, "0")}:${String(seconds).padStart(2, "0")}`;
    return hours > 0 ? `${hours}:${mmss}` : mmss;
}

// The time comes from the server, so it survives a page refresh and does not run while the game is
// paused or solved.
function elapsedMs() {
    if (!state.game) {
        return 0;
    }
    const running = !isSolved() && !isPaused();
    return state.game.elapsedMillis + (running ? Date.now() - state.game.receivedAt : 0);
}

function renderTimer() {
    el.timer.textContent = formatTime(elapsedMs());
}

function renderCellContent(cell, value, noteDigits) {
    if (noteDigits.length === 0) {
        cell.textContent = value === 0 ? "" : String(value);
        return;
    }
    cell.textContent = "";
    for (let d = 1; d <= 9; d++) {
        const mark = document.createElement("span");
        mark.className = "note";
        mark.textContent = noteDigits.includes(d) ? String(d) : "";
        cell.appendChild(mark);
    }
}

function render() {
    const game = state.game;
    const { row: selRow, col: selCol } = state.selected;
    const selValue = game ? game.board[selRow][selCol] : 0;
    const selBox = boxOf(selRow, selCol);
    const conflicts = conflictKeys(game);

    for (let row = 0; row < SIZE; row++) {
        for (let col = 0; col < SIZE; col++) {
            const cell = cells[row][col];
            const value = game ? game.board[row][col] : 0;
            const k = key(row, col);
            const classes = new Set();
            if (game) {
                classes.add(isGiven(row, col) ? "given" : "user");
                if (row === selRow && col === selCol) {
                    classes.add("selected");
                } else if (row === selRow || col === selCol || boxOf(row, col) === selBox) {
                    classes.add("peer");
                }
                if (selValue !== 0 && value === selValue && !(row === selRow && col === selCol)) {
                    classes.add("same-value");
                }
                if (conflicts.has(k)) {
                    classes.add("conflict");
                }
                if (state.mistakes.has(k)) {
                    classes.add("mistake");
                }
                if (state.hintCell === k) {
                    classes.add("hint");
                }
            }
            cell.className = `cell r${row} c${col} ${Array.from(classes).join(" ")}`.trim();
            const noteDigits = value === 0 && game ? Notes.get(state.notes, row, col) : [];
            renderCellContent(cell, value, noteDigits);
            cell.classList.toggle("has-notes", noteDigits.length > 0);
            cell.setAttribute(
                "aria-label",
                A11y.cellLabel(
                    row, col, value,
                    { given: classes.has("given"), conflict: classes.has("conflict"), mistake: classes.has("mistake") },
                    noteDigits, isPaused()
                )
            );
            cell.setAttribute("aria-selected", String(row === selRow && col === selCol));
            cell.setAttribute("aria-readonly", String(!game || isGiven(row, col) || isSolved()));
            cell.tabIndex = row === selRow && col === selCol ? 0 : -1;
        }
    }

    el.board.classList.toggle("solved", isSolved());
    el.board.setAttribute("aria-busy", String(state.busy));
    el.hintsUsed.textContent = game ? String(game.hintsUsed) : "0";
    el.emptyCells.textContent = game ? String(game.emptyCells) : "–";
    el.newGame.disabled = state.busy;
    el.hint.disabled = !canPlay();
    el.check.disabled = !canPlay();
    el.keys.forEach((k) => {
        k.disabled = !canPlay();
        k.setAttribute("aria-label", A11y.keyLabel(Number(k.dataset.value), state.notesMode));
    });
    el.pause.disabled = state.game === null || state.busy || isSolved();
    el.pause.textContent = isPaused() ? "Wznów" : "Pauza";
    el.board.classList.toggle("paused", isPaused());
    el.notesToggle.disabled = !canPlay();
    el.notesToggle.setAttribute("aria-pressed", String(state.notesMode));
    el.keypad.classList.toggle("notes-mode", state.notesMode);
    el.undo.disabled = !canPlay() || state.history.length === 0;
    renderTimer();
}

function boxOf(row, col) {
    return Math.floor(row / 3) * 3 + Math.floor(col / 3);
}

function focusSelected() {
    cells[state.selected.row][state.selected.col].focus();
}

// ---------------------------------------------------------------------------
// Game actions
// ---------------------------------------------------------------------------

function saveLocal() {
    if (!state.game) {
        return;
    }
    try {
        localStorage.setItem(
            NOTES_PREFIX + state.game.id,
            JSON.stringify({ notes: state.notes, history: state.history })
        );
    } catch (e) {
        // Storage full or blocked: notes then only live until the page is closed.
    }
}

function loadLocal(id) {
    let stored = null;
    try {
        stored = JSON.parse(localStorage.getItem(NOTES_PREFIX + id));
    } catch (e) {
        stored = null;
    }
    state.notes = Notes.sanitizeNotes(stored && stored.notes);
    state.history = Notes.sanitizeHistory(stored && stored.history);
}

function forgetLocal(id) {
    if (id) {
        localStorage.removeItem(NOTES_PREFIX + id);
    }
}

function setGame(game) {
    state.game = stamp(game);
    localStorage.setItem(STORAGE_KEY, game.id);
    el.difficulty.value = game.difficulty;
}

function resetHighlights() {
    state.mistakes = new Set();
    state.hintCell = null;
}

function startNewGame(difficulty) {
    state.busy = true;
    showMessage("Generuję nową planszę…");
    render();
    const previousId = state.game ? state.game.id : localStorage.getItem(STORAGE_KEY);
    return enqueue(() => api.createGame(difficulty))
        .then((game) => {
            forgetLocal(previousId);
            state.notes = {};
            state.history = [];
            setGame(game);
            resetHighlights();
            state.selected = firstEmptyCell(game);
            showMessage(`Nowa gra: ${DIFFICULTY_LABELS[game.difficulty]}. Powodzenia!`);
        })
        .catch(showError)
        .finally(() => {
            state.busy = false;
            render();
        });
}

function firstEmptyCell(game) {
    for (let row = 0; row < SIZE; row++) {
        for (let col = 0; col < SIZE; col++) {
            if (game.board[row][col] === 0) {
                return { row, col };
            }
        }
    }
    return { row: 0, col: 0 };
}

async function restoreOrStart() {
    const savedId = localStorage.getItem(STORAGE_KEY);
    if (!savedId) {
        await startNewGame(el.difficulty.value);
        return;
    }
    state.busy = true;
    render();
    try {
        const game = await enqueue(() => api.loadGame(savedId));
        setGame(game);
        loadLocal(game.id);
        state.selected = firstEmptyCell(game);
        state.busy = false;
        if (isSolved()) {
            showMessage(`Ta gra jest już rozwiązana (czas ${formatTime(elapsedMs())}). Zacznij nową grę.`, "success");
        } else if (isPaused()) {
            showMessage("Wczytano zapisaną grę. Jest wstrzymana, kliknij „Wznów”.");
        } else {
            showMessage("Wczytano zapisaną grę.");
        }
        render();
    } catch (error) {
        state.busy = false;
        if (error instanceof ApiError && (error.status === 404 || error.status === 400)) {
            localStorage.removeItem(STORAGE_KEY);
            forgetLocal(savedId);
            await startNewGame(el.difficulty.value);
            if (state.game) {
                showMessage("Poprzednia gra nie istnieje (np. serwer został zrestartowany). Zaczynamy nową.", "error");
            }
        } else {
            showError(error);
            render();
        }
    }
}

// The game was removed on the server (e.g. after a restart with the in-memory database).
function handleGameError(error) {
    if (error instanceof ApiError && error.status === 404) {
        localStorage.removeItem(STORAGE_KEY);
        if (state.game) {
            forgetLocal(state.game.id);
        }
        state.game = null;
        state.notes = {};
        state.history = [];
        resetHighlights();
        showMessage("Ta gra już nie istnieje na serwerze. Kliknij „Nowa gra”, aby zacząć od nowa.", "error");
        render();
        return;
    }
    showError(error);
    if (error instanceof ApiError && error.status === 409 && state.game) {
        // The server rejected the move; reload the game so the board matches the server again.
        const id = state.game.id;
        enqueue(() => api.loadGame(id))
            .then((game) => {
                if (state.game && state.game.id === id) {
                    state.game = stamp(game);
                    render();
                }
            })
            .catch(() => {});
    }
}

// asNote: true/false forces notes on/off for this one press (Shift+digit); undefined follows the mode.
function placeValue(value, asNote) {
    if (!canPlay()) {
        return;
    }
    const { row, col } = state.selected;
    if (isGiven(row, col)) {
        showMessage("To pole jest częścią łamigłówki i nie można go zmienić.");
        return;
    }
    const current = state.game.board[row][col];
    if (value !== 0 && (asNote === undefined ? state.notesMode : asNote)) {
        toggleNote(row, col, value, current);
        return;
    }
    if (value === 0 && current === 0 && Notes.get(state.notes, row, col).length > 0) {
        pushHistory({ type: "note", row, col });
        state.notes = Notes.clearCell(state.notes, row, col);
        saveLocal();
        announce(A11y.announceChange("clearNotes", row, col));
        render();
        return;
    }
    if (current === value) {
        return;
    }
    const id = state.game.id;
    const notesBefore = state.notes;
    enqueue(() => api.placeValue(id, row, col, value))
        .then((response) => {
            if (!state.game || state.game.id !== id) {
                return; // a new game was started in the meantime
            }
            state.game = stamp(response.game);
            pushHistory({ type: "value", row, col, prev: current }, notesBefore);
            state.notes = Notes.afterPlace(state.notes, row, col, value);
            saveLocal();
            announce(A11y.announceChange("place", row, col, value));
            const k = key(row, col);
            state.mistakes.delete(k);
            state.hintCell = null;
            if (response.conflicts.length > 0) {
                showMessage(`Cyfra ${value} powtarza się w wierszu, kolumnie lub kwadracie.`, "error");
            } else {
                showMessage("");
            }
            render();
            if (isSolved()) {
                onSolved();
            }
        })
        .catch(handleGameError);
}

function pushHistory(entry, notesBefore) {
    state.history = Notes.pushEntry(state.history, { ...entry, notesBefore: notesBefore || state.notes });
}

function toggleNote(row, col, digit, current) {
    if (current !== 0) {
        showMessage("Notatki można dodawać tylko w pustych polach.");
        return;
    }
    pushHistory({ type: "note", row, col });
    state.notes = Notes.toggle(state.notes, row, col, digit);
    saveLocal();
    announce(`${A11y.announceChange("note", row, col)}: ${Notes.get(state.notes, row, col).join(", ") || "brak"}`);
    render();
}

function toggleNotesMode() {
    state.notesMode = !state.notesMode;
    showMessage(state.notesMode ? "Tryb notatek: cyfry dodają i usuwają małe notatki." : "");
    render();
}

function undo() {
    if (!canPlay()) {
        return;
    }
    const { entry, history } = Notes.popEntry(state.history);
    if (!entry) {
        return;
    }
    state.history = history;
    state.selected = { row: entry.row, col: entry.col };
    if (entry.type === "note") {
        state.notes = entry.notesBefore;
        state.hintCell = null;
        saveLocal();
        render();
        return;
    }
    const id = state.game.id;
    enqueue(() => api.placeValue(id, entry.row, entry.col, entry.prev))
        .then((response) => {
            if (!state.game || state.game.id !== id) {
                return;
            }
            state.game = stamp(response.game);
            state.notes = entry.notesBefore;
            state.mistakes.delete(key(entry.row, entry.col));
            state.hintCell = null;
            saveLocal();
            showMessage("Cofnięto ruch.");
            announce(A11y.announceChange("undo", entry.row, entry.col));
            render();
        })
        .catch((error) => {
            state.history = Notes.pushEntry(state.history, entry); // the move is still there to undo
            saveLocal();
            handleGameError(error);
            render();
        });
    saveLocal();
    render();
}

function requestHint() {
    if (!canPlay()) {
        return;
    }
    const id = state.game.id;
    enqueue(() => api.requestHint(id))
        .then((response) => {
            if (!state.game || state.game.id !== id) {
                return;
            }
            state.game = stamp(response.game);
            const k = key(response.cell.row, response.cell.col);
            state.selected = { row: response.cell.row, col: response.cell.col };
            state.mistakes.delete(k);
            state.notes = Notes.afterPlace(state.notes, response.cell.row, response.cell.col, response.value);
            saveLocal();
            state.hintCell = k;
            showMessage(`Podpowiedź: wiersz ${response.cell.row + 1}, kolumna ${response.cell.col + 1} to ${response.value}.`);
            render();
            setTimeout(() => {
                if (state.hintCell === k) {
                    state.hintCell = null;
                    render();
                }
            }, 1500);
            if (isSolved()) {
                onSolved();
            }
        })
        .catch(handleGameError);
}

function checkGame() {
    if (!canPlay()) {
        return;
    }
    const id = state.game.id;
    enqueue(() => api.checkGame(id))
        .then((response) => {
            if (!state.game || state.game.id !== id) {
                return;
            }
            state.mistakes = new Set(response.mistakes.map((c) => key(c.row, c.col)));
            const count = response.mistakes.length;
            if (count === 0) {
                showMessage("Brak błędów. Tak trzymaj!", "success");
            } else {
                showMessage(`Błędne pola: ${count}. Zaznaczono je na czerwono.`, "error");
            }
            render();
        })
        .catch(handleGameError);
}

function togglePause() {
    if (!state.game || state.busy || isSolved()) {
        return;
    }
    const id = state.game.id;
    const resuming = isPaused();
    enqueue(() => (resuming ? api.resumeGame(id) : api.pauseGame(id)))
        .then((game) => {
            if (!state.game || state.game.id !== id) {
                return;
            }
            state.game = stamp(game);
            showMessage(resuming ? "" : "Gra wstrzymana. Czas stoi, plansza jest ukryta.");
            render();
        })
        .catch(handleGameError);
}

function onSolved() {
    const game = state.game;
    const hints = game.hintsUsed;
    const time = formatTime(elapsedMs());
    el.dialogSummary.textContent =
        `Rozwiązano łamigłówkę (${DIFFICULTY_LABELS[game.difficulty]}) w czasie ${time}. ` +
        `Użyte podpowiedzi: ${hints}.`;
    showMessage(`Rozwiązane! Czas ${time}, podpowiedzi: ${hints}.`, "success");
    if (typeof el.dialog.showModal === "function" && !el.dialog.open) {
        el.dialog.showModal();
        el.dialogNewGame.focus();
    }
}

// ---------------------------------------------------------------------------
// Input
// ---------------------------------------------------------------------------

function select(row, col, focus) {
    state.selected = { row, col };
    render();
    if (focus) {
        focusSelected();
    }
}

const Keys = window.SudokuKeys; // keys.js: pure key map of the board

// Single-letter shortcuts are active only when the focus is on the board (or nowhere), so they
// never fire while the user is on another control.
function shortcutsActive(target) {
    return target === document.body || el.board.contains(target);
}

function onKeyDown(event) {
    if (el.dialog.open || event.defaultPrevented) {
        return;
    }
    const target = event.target;
    if (target instanceof HTMLSelectElement || target instanceof HTMLInputElement || target instanceof HTMLTextAreaElement) {
        return;
    }
    if (!state.game) {
        return;
    }
    const action = Keys.resolve(event, {
        selected: state.selected,
        notesMode: state.notesMode,
        shortcuts: shortcutsActive(target),
    });
    if (action === null) {
        return;
    }
    event.preventDefault();
    switch (action.type) {
        case "move":
            select(action.row, action.col, true);
            break;
        case "digit":
            placeValue(action.value, action.asNote);
            break;
        case "clear":
            placeValue(0);
            break;
        case "undo":
            undo();
            break;
        case "toggleNotes":
            if (canPlay()) {
                toggleNotesMode();
            }
            break;
        case "hint":
            requestHint();
            break;
        case "check":
            checkGame();
            break;
        case "pause":
            togglePause();
            break;
    }
}

function bindEvents() {
    el.board.addEventListener("click", (event) => {
        const cell = event.target.closest(".cell");
        if (cell) {
            select(Number(cell.dataset.row), Number(cell.dataset.col), true);
        }
    });
    document.addEventListener("keydown", onKeyDown);
    el.keys.forEach((k) => k.addEventListener("click", () => placeValue(Number(k.dataset.value))));
    el.newGame.addEventListener("click", () => startNewGame(el.difficulty.value));
    el.hint.addEventListener("click", requestHint);
    el.pause.addEventListener("click", togglePause);
    el.check.addEventListener("click", checkGame);
    el.notesToggle.addEventListener("click", toggleNotesMode);
    el.undo.addEventListener("click", undo);
    el.dialogClose.addEventListener("click", () => el.dialog.close());
    el.dialogNewGame.addEventListener("click", () => {
        el.dialog.close();
        startNewGame(el.difficulty.value);
    });
}

buildBoard();
bindEvents();
render();
setInterval(() => {
    if (state.game && !isSolved() && !isPaused()) {
        renderTimer();
    }
}, 1000);
restoreOrStart();
