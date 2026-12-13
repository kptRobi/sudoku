"use strict";

// Keyboard map of the board. Pure functions only (no DOM), so it can be unit tested with `node --test`.
// resolve() turns a key press into an action object, or null when the key means nothing to the game.

(function (root) {
    const SIZE = 9;
    const BOX = 3;

    const ARROWS = {
        ArrowUp: [-1, 0],
        ArrowDown: [1, 0],
        ArrowLeft: [0, -1],
        ArrowRight: [0, 1],
    };

    const clamp = (n) => Math.min(SIZE - 1, Math.max(0, n));

    // Digit of a key press. event.code is used when present, because with Shift held event.key is
    // a symbol ("!" for 1 on a US layout) and differs between keyboard layouts.
    function digitOf(event) {
        const m = /^(?:Digit|Numpad)([0-9])$/.exec(event.code || "");
        if (m) {
            return Number(m[1]);
        }
        return /^[0-9]$/.test(event.key) ? Number(event.key) : null;
    }

    // Where the selection goes for a navigation key; the selection never leaves the board.
    //   arrows           one cell
    //   Ctrl + arrows    one 3x3 box
    //   Home / End       first / last cell of the row (Ctrl: of the board)
    //   PageUp / PageDown  top / bottom cell of the column
    function move(selected, event) {
        const { row, col } = selected;
        const ctrl = Boolean(event.ctrlKey || event.metaKey);
        if (event.key in ARROWS) {
            const [dr, dc] = ARROWS[event.key];
            const step = ctrl ? BOX : 1;
            return { row: clamp(row + dr * step), col: clamp(col + dc * step) };
        }
        switch (event.key) {
            case "Home":
                return { row: ctrl ? 0 : row, col: 0 };
            case "End":
                return { row: ctrl ? SIZE - 1 : row, col: SIZE - 1 };
            case "PageUp":
                return { row: 0, col };
            case "PageDown":
                return { row: SIZE - 1, col };
            default:
                return null;
        }
    }

    // ctx: { selected: {row, col}, notesMode: boolean, shortcuts: boolean }
    // `shortcuts` says whether single-letter shortcuts are active (only while the focus is on the
    // board, so they never fire while the user is on another control, see WCAG 2.1.4).
    function resolve(event, ctx) {
        if (event.altKey) {
            return null;
        }
        const ctrl = Boolean(event.ctrlKey || event.metaKey);
        const key = event.key;

        if (ctrl && !event.shiftKey && key.toLowerCase() === "z") {
            return { type: "undo" };
        }
        const target = move(ctx.selected, event);
        if (target !== null) {
            return { type: "move", row: target.row, col: target.col };
        }
        if (ctrl) {
            return null;
        }
        const digit = digitOf(event);
        if (digit !== null && digit >= 1) {
            // Shift flips the notes mode for this one press.
            return { type: "digit", value: digit, asNote: ctx.notesMode !== Boolean(event.shiftKey) };
        }
        if (digit === 0 || key === "Backspace" || key === "Delete") {
            return { type: "clear" };
        }
        if (key === "Escape" && ctx.notesMode) {
            return { type: "toggleNotes" };
        }
        if (ctx.shortcuts && !event.shiftKey) {
            switch (key.toLowerCase()) {
                case "n":
                    return { type: "toggleNotes" };
                case "h":
                    return { type: "hint" };
                case "c":
                    return { type: "check" };
                case "p":
                    return { type: "pause" };
                default:
                    return null;
            }
        }
        return null;
    }

    const api = { resolve, move, digitOf, SIZE };
    if (typeof module !== "undefined" && module.exports) {
        module.exports = api;
    } else {
        root.SudokuKeys = api;
    }
})(typeof globalThis !== "undefined" ? globalThis : this);
