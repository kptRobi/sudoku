"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const N = require("../../main/resources/static/notes.js");

test("toggle adds digits in ascending order and removes them again", () => {
    let notes = {};
    notes = N.toggle(notes, 0, 0, 5);
    notes = N.toggle(notes, 0, 0, 2);
    assert.deepEqual(N.get(notes, 0, 0), [2, 5]);
    notes = N.toggle(notes, 0, 0, 5);
    assert.deepEqual(N.get(notes, 0, 0), [2]);
    notes = N.toggle(notes, 0, 0, 2);
    assert.deepEqual(notes, {});
});

test("toggle does not mutate its input", () => {
    const before = { "1,1": [3] };
    N.toggle(before, 1, 1, 4);
    assert.deepEqual(before, { "1,1": [3] });
});

test("placing a digit clears the cell and the digit in its row, column and box only", () => {
    const notes = {
        "0,0": [1, 2],
        "0,8": [1, 5], // same row
        "8,0": [1, 6], // same column
        "1,1": [1, 7], // same box
        "4,4": [1, 9], // unrelated
    };
    const next = N.afterPlace(notes, 0, 0, 1);
    assert.deepEqual(next, { "0,8": [5], "8,0": [6], "1,1": [7], "4,4": [1, 9] });
});

test("clearing a value only drops the notes of that cell", () => {
    const next = N.afterPlace({ "0,0": [1], "0,1": [1] }, 0, 0, 0);
    assert.deepEqual(next, { "0,1": [1] });
});

test("history is a stack with a size limit", () => {
    let history = [];
    for (let i = 0; i < N.HISTORY_LIMIT + 5; i++) {
        history = N.pushEntry(history, { type: "note", row: 0, col: 0, notesBefore: {}, n: i });
    }
    assert.equal(history.length, N.HISTORY_LIMIT);
    const { entry, history: rest } = N.popEntry(history);
    assert.equal(entry.n, N.HISTORY_LIMIT + 4);
    assert.equal(rest.length, N.HISTORY_LIMIT - 1);
    assert.equal(N.popEntry([]).entry, null);
});

test("sanitize drops malformed stored data", () => {
    assert.deepEqual(N.sanitizeNotes("x"), {});
    assert.deepEqual(N.sanitizeNotes({ "9,9": [1], "0,0": [3, 3, 0, 12, "a", 1], "1,1": [] }), { "0,0": [1, 3] });
    const history = N.sanitizeHistory([
        { type: "value", row: 1, col: 2, prev: 4, notesBefore: { "0,0": [2] } },
        { type: "value", row: 1, col: 2, prev: 11 },
        { type: "other", row: 0, col: 0 },
        null,
    ]);
    assert.equal(history.length, 1);
    assert.deepEqual(history[0].notesBefore, { "0,0": [2] });
});
