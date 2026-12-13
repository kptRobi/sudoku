"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const K = require("../../main/resources/static/keys.js");

const ctx = (over) => ({ selected: { row: 4, col: 4 }, notesMode: false, shortcuts: true, ...over });
const press = (key, extra, c) => K.resolve({ key, ...extra }, ctx(c));

test("arrows move by one cell and stop at the edges", () => {
    assert.deepEqual(press("ArrowUp"), { type: "move", row: 3, col: 4 });
    assert.deepEqual(press("ArrowRight"), { type: "move", row: 4, col: 5 });
    assert.deepEqual(press("ArrowLeft", {}, { selected: { row: 2, col: 0 } }), { type: "move", row: 2, col: 0 });
    assert.deepEqual(press("ArrowDown", {}, { selected: { row: 8, col: 3 } }), { type: "move", row: 8, col: 3 });
});

test("Ctrl+arrow jumps a whole box, clamped to the board", () => {
    assert.deepEqual(press("ArrowDown", { ctrlKey: true }), { type: "move", row: 7, col: 4 });
    assert.deepEqual(press("ArrowDown", { ctrlKey: true }, { selected: { row: 7, col: 4 } }), { type: "move", row: 8, col: 4 });
    assert.deepEqual(press("ArrowLeft", { metaKey: true }, { selected: { row: 0, col: 1 } }), { type: "move", row: 0, col: 0 });
});

test("Home, End, PageUp and PageDown jump to the ends of the row and column", () => {
    assert.deepEqual(press("Home"), { type: "move", row: 4, col: 0 });
    assert.deepEqual(press("End"), { type: "move", row: 4, col: 8 });
    assert.deepEqual(press("Home", { ctrlKey: true }), { type: "move", row: 0, col: 0 });
    assert.deepEqual(press("End", { ctrlKey: true }), { type: "move", row: 8, col: 8 });
    assert.deepEqual(press("PageUp"), { type: "move", row: 0, col: 4 });
    assert.deepEqual(press("PageDown"), { type: "move", row: 8, col: 4 });
});

test("digits place a value, or a note while the notes mode is on", () => {
    assert.deepEqual(press("5"), { type: "digit", value: 5, asNote: false });
    assert.deepEqual(press("5", {}, { notesMode: true }), { type: "digit", value: 5, asNote: true });
});

test("Shift flips the notes mode for one press, using the physical key", () => {
    assert.deepEqual(press("!", { code: "Digit1", shiftKey: true }), { type: "digit", value: 1, asNote: true });
    assert.deepEqual(press("!", { code: "Digit1", shiftKey: true }, { notesMode: true }), {
        type: "digit", value: 1, asNote: false,
    });
    assert.deepEqual(press("7", { code: "Numpad7" }), { type: "digit", value: 7, asNote: false });
});

test("0, Backspace and Delete clear the cell", () => {
    for (const k of ["0", "Backspace", "Delete"]) {
        assert.deepEqual(press(k), { type: "clear" });
    }
    assert.deepEqual(press("0", { code: "Numpad0" }), { type: "clear" });
});

test("Ctrl+Z and Cmd+Z undo, Ctrl+Shift+Z does not", () => {
    assert.deepEqual(press("z", { ctrlKey: true }), { type: "undo" });
    assert.deepEqual(press("Z", { metaKey: true }), { type: "undo" });
    assert.equal(press("z", { ctrlKey: true, shiftKey: true }), null);
});

test("letter shortcuts work only while shortcuts are enabled", () => {
    assert.deepEqual(press("n"), { type: "toggleNotes" });
    assert.deepEqual(press("N"), { type: "toggleNotes" });
    assert.deepEqual(press("h"), { type: "hint" });
    assert.deepEqual(press("c"), { type: "check" });
    assert.deepEqual(press("p"), { type: "pause" });
    for (const k of ["n", "h", "c", "p"]) {
        assert.equal(press(k, {}, { shortcuts: false }), null);
    }
});

test("Escape leaves the notes mode and is ignored otherwise", () => {
    assert.deepEqual(press("Escape", {}, { notesMode: true, shortcuts: false }), { type: "toggleNotes" });
    assert.equal(press("Escape"), null);
});

test("Alt combinations and other keys are left to the browser", () => {
    assert.equal(press("ArrowUp", { altKey: true }), null);
    assert.equal(press("1", { altKey: true }), null);
    assert.equal(press("a"), null);
    assert.equal(press("Tab"), null);
    assert.equal(press("c", { ctrlKey: true }), null); // copy
});
