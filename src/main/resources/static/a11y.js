"use strict";

// Texts read out by screen readers: labels of cells and keys, and announcements of moves.
// Pure functions only (no DOM), so they can be unit tested with `node --test`.

(function (root) {
    // flags: { given, conflict, mistake } booleans; paused hides the digits, as the board is hidden on screen.
    function cellLabel(row, col, value, flags, noteDigits, paused) {
        const parts = [`Wiersz ${row + 1}, kolumna ${col + 1}`];
        if (paused) {
            parts.push("pole ukryte, gra wstrzymana");
            return parts.join(", ");
        }
        parts.push(value === 0 ? "puste" : `cyfra ${value}`);
        if (noteDigits && noteDigits.length > 0) {
            parts.push(`notatki: ${noteDigits.join(", ")}`);
        }
        if (flags.given) {
            parts.push("z łamigłówki");
        }
        if (flags.conflict) {
            parts.push("konflikt");
        }
        if (flags.mistake) {
            parts.push("błędna cyfra");
        }
        return parts.join(", ");
    }

    // value 0 is the "clear" key.
    function keyLabel(value, notesMode) {
        if (value === 0) {
            return "Wyczyść pole";
        }
        return notesMode ? `Przełącz notatkę ${value}` : `Wpisz ${value}`;
    }

    // What is announced (in a polite live region) after a change of the selected cell.
    function announceChange(kind, row, col, value) {
        const where = `wiersz ${row + 1}, kolumna ${col + 1}`;
        switch (kind) {
            case "place":
                return value === 0 ? `Wyczyszczono pole, ${where}` : `Wpisano ${value}, ${where}`;
            case "note":
                return `Zmieniono notatki, ${where}`;
            case "clearNotes":
                return `Usunięto notatki, ${where}`;
            case "undo":
                return `Cofnięto ruch, ${where}`;
            default:
                return "";
        }
    }

    const api = { cellLabel, keyLabel, announceChange };
    if (typeof module !== "undefined" && module.exports) {
        module.exports = api;
    } else {
        root.SudokuA11y = api;
    }
})(typeof globalThis !== "undefined" ? globalThis : this);
