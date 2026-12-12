"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const A = require("../../main/resources/static/a11y.js");

const none = { given: false, conflict: false, mistake: false };

test("cell label names the position and the content", () => {
    assert.equal(A.cellLabel(0, 0, 0, none, [], false), "Wiersz 1, kolumna 1, puste");
    assert.equal(A.cellLabel(8, 4, 7, none, [], false), "Wiersz 9, kolumna 5, cyfra 7");
});

test("cell label lists notes, givens, conflicts and mistakes", () => {
    assert.equal(A.cellLabel(1, 2, 0, none, [2, 5], false), "Wiersz 2, kolumna 3, puste, notatki: 2, 5");
    assert.equal(
        A.cellLabel(1, 2, 4, { given: true, conflict: true, mistake: true }, [], false),
        "Wiersz 2, kolumna 3, cyfra 4, z łamigłówki, konflikt, błędna cyfra"
    );
});

test("a paused board does not reveal digits or notes to a screen reader", () => {
    const label = A.cellLabel(3, 3, 9, { given: true, conflict: true, mistake: false }, [1, 2], true);
    assert.equal(label, "Wiersz 4, kolumna 4, pole ukryte, gra wstrzymana");
    assert.doesNotMatch(label, /9|1, 2/);
});

test("key labels follow the notes mode", () => {
    assert.equal(A.keyLabel(5, false), "Wpisz 5");
    assert.equal(A.keyLabel(5, true), "Przełącz notatkę 5");
    assert.equal(A.keyLabel(0, true), "Wyczyść pole");
    assert.equal(A.keyLabel(0, false), "Wyczyść pole");
});

test("announcements describe the change and its place", () => {
    assert.equal(A.announceChange("place", 2, 3, 6), "Wpisano 6, wiersz 3, kolumna 4");
    assert.equal(A.announceChange("place", 2, 3, 0), "Wyczyszczono pole, wiersz 3, kolumna 4");
    assert.equal(A.announceChange("note", 0, 0), "Zmieniono notatki, wiersz 1, kolumna 1");
    assert.equal(A.announceChange("clearNotes", 0, 8), "Usunięto notatki, wiersz 1, kolumna 9");
    assert.equal(A.announceChange("undo", 8, 8), "Cofnięto ruch, wiersz 9, kolumna 9");
    assert.equal(A.announceChange("nope", 0, 0), "");
});
