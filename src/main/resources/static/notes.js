"use strict";

// Pencil marks (candidate notes) and the undo history of the web front end. Pure functions only,
// no DOM and no network, so they can be unit tested with `node --test` (see src/test/js).
// Notes are a plain object { "row,col": [digits in ascending order] } and are never mutated.

(function (root) {
    const noteKey = (row, col) => `${row},${col}`;

    const sameBox = (r1, c1, r2, c2) =>
        Math.floor(r1 / 3) === Math.floor(r2 / 3) && Math.floor(c1 / 3) === Math.floor(c2 / 3);

    const isPeer = (r1, c1, r2, c2) =>
        !(r1 === r2 && c1 === c2) && (r1 === r2 || c1 === c2 || sameBox(r1, c1, r2, c2));

    function get(notes, row, col) {
        return notes[noteKey(row, col)] || [];
    }

    function withCell(notes, row, col, digits) {
        const next = { ...notes };
        const k = noteKey(row, col);
        if (digits.length === 0) {
            delete next[k];
        } else {
            next[k] = digits;
        }
        return next;
    }

    // Adds the digit to the cell's notes, or removes it when it is already there.
    function toggle(notes, row, col, digit) {
        const current = get(notes, row, col);
        const digits = current.includes(digit)
            ? current.filter((d) => d !== digit)
            : [...current, digit].sort((a, b) => a - b);
        return withCell(notes, row, col, digits);
    }

    function clearCell(notes, row, col) {
        return withCell(notes, row, col, []);
    }

    // After a digit is placed: the cell loses its own notes and the digit is removed from the
    // notes of every cell in the same row, column and box.
    function afterPlace(notes, row, col, value) {
        let next = clearCell(notes, row, col);
        if (value === 0) {
            return next;
        }
        for (const k of Object.keys(next)) {
            const [r, c] = k.split(",").map(Number);
            if (isPeer(row, col, r, c) && next[k].includes(value)) {
                next = withCell(next, r, c, next[k].filter((d) => d !== value));
            }
        }
        return next;
    }

    // Undo history: an immutable stack of entries, the newest last, with a size limit.
    const HISTORY_LIMIT = 200;

    function pushEntry(history, entry) {
        const next = [...history, entry];
        return next.length > HISTORY_LIMIT ? next.slice(next.length - HISTORY_LIMIT) : next;
    }

    function popEntry(history) {
        return history.length === 0
            ? { entry: null, history }
            : { entry: history[history.length - 1], history: history.slice(0, -1) };
    }

    // Stored data comes from localStorage, so anything unexpected is dropped instead of trusted.
    function sanitizeNotes(raw) {
        const result = {};
        if (raw === null || typeof raw !== "object" || Array.isArray(raw)) {
            return result;
        }
        for (const [k, digits] of Object.entries(raw)) {
            if (!/^[0-8],[0-8]$/.test(k) || !Array.isArray(digits)) {
                continue;
            }
            const clean = [...new Set(digits.filter((d) => Number.isInteger(d) && d >= 1 && d <= 9))].sort(
                (a, b) => a - b
            );
            if (clean.length > 0) {
                result[k] = clean;
            }
        }
        return result;
    }

    function sanitizeHistory(raw) {
        if (!Array.isArray(raw)) {
            return [];
        }
        return raw
            .filter(
                (e) =>
                    e !== null &&
                    typeof e === "object" &&
                    (e.type === "note" || (e.type === "value" && Number.isInteger(e.prev) && e.prev >= 0 && e.prev <= 9)) &&
                    Number.isInteger(e.row) && e.row >= 0 && e.row <= 8 &&
                    Number.isInteger(e.col) && e.col >= 0 && e.col <= 8
            )
            .map((e) => ({
                type: e.type,
                row: e.row,
                col: e.col,
                prev: e.type === "value" ? e.prev : undefined,
                notesBefore: sanitizeNotes(e.notesBefore),
            }))
            .slice(-HISTORY_LIMIT);
    }

    const api = {
        noteKey, get, toggle, clearCell, afterPlace, pushEntry, popEntry, sanitizeNotes, sanitizeHistory,
        HISTORY_LIMIT,
    };
    if (typeof module !== "undefined" && module.exports) {
        module.exports = api;
    } else {
        root.SudokuNotes = api;
    }
})(typeof globalThis !== "undefined" ? globalThis : this);
