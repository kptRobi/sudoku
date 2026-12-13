"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const S = require("../../main/resources/static/scan.js");

// Synthetic photos: a 5x7 bitmap font scaled up, a printed grid, a perspective warp, noise and uneven light.
const FONT = {
    1: ["..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."],
    2: [".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"],
    3: [".###.", "#...#", "....#", "..##.", "....#", "#...#", ".###."],
    4: ["...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."],
    5: ["#####", "#....", "####.", "....#", "....#", "#...#", ".###."],
    6: [".###.", "#....", "#....", "####.", "#...#", "#...#", ".###."],
    7: ["#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."],
    8: [".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."],
    9: [".###.", "#...#", "#...#", ".####", "....#", "....#", ".###."],
};

function drawDigit(image, side, digit, x0, y0, size, thick = 0) {
    const rows = FONT[digit], px = size / 7;
    for (let y = 0; y < size; y++) {
        for (let x = 0; x < px * 5; x++) {
            const fy = Math.floor(y / px), fx = Math.floor(x / px);
            if (rows[fy][fx] === "#") image[(y0 + y) * side + Math.round(x0 + x)] = 20;
        }
    }
    if (thick) { // fatten by one pixel to the right, from a copy so it does not smear along the row
        const before = image.slice();
        for (let y = 0; y < size; y++) for (let x = 0; x < px * 5; x++) {
            const i = (y0 + y) * side + Math.round(x0 + x);
            if (before[i] === 20) image[i + 1] = 20;
        }
    }
}

/** Flat SIDE x SIDE picture of a printed puzzle. */
function flatPuzzle(puzzle) {
    const side = S.SIDE, image = new Uint8Array(side * side).fill(235);
    for (let i = 0; i <= 9; i++) {
        const w = i % 3 === 0 ? 4 : 1, p = Math.min(side - w, Math.round(i * S.CELL));
        for (let k = 0; k < side; k++) for (let t = 0; t < w; t++) {
            image[(p + t) * side + k] = 25;
            image[k * side + p + t] = 25;
        }
    }
    for (let i = 0; i < 81; i++) {
        if (puzzle[i] === "0") continue;
        const r = Math.floor(i / 9), c = i % 9;
        drawDigit(image, side, Number(puzzle[i]), Math.round(c * S.CELL + 17), Math.round(r * S.CELL + 11), 28);
    }
    return image;
}

/** A W x H frame (paper on a darker table) that shows the flat puzzle through the given corner positions. */
function photo(puzzle, corners, { width = 640, height = 480, noise = 6, seed = 7 } = {}) {
    const flat = flatPuzzle(puzzle), frame = new Uint8Array(width * height);
    const h = S.homography(corners, [[0, 0], [S.SIDE, 0], [S.SIDE, S.SIDE], [0, S.SIDE]]); // frame -> flat
    let rnd = seed;
    const random = () => (rnd = (rnd * 1664525 + 1013904223) >>> 0) / 4294967296;
    const margin = 14;
    const [minX, maxX] = [Math.min(...corners.map((p) => p[0])) - margin, Math.max(...corners.map((p) => p[0])) + margin];
    const [minY, maxY] = [Math.min(...corners.map((p) => p[1])) - margin, Math.max(...corners.map((p) => p[1])) + margin];
    for (let y = 0; y < height; y++) {
        for (let x = 0; x < width; x++) {
            const [fx, fy] = S.project(h, x + 0.5, y + 0.5);
            let v;
            if (fx >= 0 && fy >= 0 && fx < S.SIDE - 1 && fy < S.SIDE - 1) v = flat[Math.floor(fy) * S.SIDE + Math.floor(fx)];
            else if (x > minX && x < maxX && y > minY && y < maxY) v = 235; // paper margin
            else v = 90; // table
            v = v * (0.75 + 0.25 * x / width) + (random() - 0.5) * 2 * noise; // uneven light, noise
            frame[y * width + x] = Math.max(0, Math.min(255, v));
        }
    }
    return { frame, width, height };
}

const PUZZLE = "530070000600195000098000060800060003400803001700020006060000280000419005000080079";

/** Templates from the same bitmap font, but another size and weight than the photo uses. */
function classifier() {
    return S.buildClassifier((digit, variant) => {
        const image = new Uint8Array(S.CELL * S.CELL).fill(235);
        drawDigit(image, S.CELL, digit, 15 + variant, 9, 30 - 2 * variant, variant);
        return image;
    }, 2);
}

function nearly(actual, expected, tolerance) {
    actual.forEach((p, i) => assert.ok(Math.hypot(p[0] - expected[i][0], p[1] - expected[i][1]) <= tolerance,
        `corner ${i}: ${p} vs ${expected[i]}`));
}

test("reads a straight-on grid", () => {
    const corners = [[80, 30], [520, 30], [520, 470], [80, 470]];
    const { frame, width, height } = photo(PUZZLE, corners);
    const found = S.findGrid(frame, width, height);
    assert.ok(found, "grid found");
    nearly(found, corners, 6);
    assert.equal(S.readDigits(S.warp(frame, width, height, found), classifier()), PUZZLE);
});

test("reads a grid seen in perspective", () => {
    const corners = [[110, 40], [540, 70], [500, 450], [70, 420]];
    const { frame, width, height } = photo(PUZZLE, corners);
    const found = S.findGrid(frame, width, height);
    assert.ok(found, "grid found");
    nearly(found, corners, 8);
    assert.equal(S.readDigits(S.warp(frame, width, height, found), classifier()), PUZZLE);
});

test("reads the perspective grid with other noise and a dimmer, noisier photo", () => {
    const corners = [[110, 40], [540, 70], [500, 450], [70, 420]];
    for (const [seed, noise] of [[1, 6], [2, 10], [3, 14]]) {
        const { frame, width, height } = photo(PUZZLE, corners, { seed, noise });
        const found = S.findGrid(frame, width, height);
        assert.ok(found, `grid found (seed ${seed})`);
        assert.equal(S.readDigits(S.warp(frame, width, height, found), classifier()), PUZZLE, `seed ${seed}`);
    }
});

test("finds no grid in a blank frame or a frame with only text-sized specks", () => {
    const blank = new Uint8Array(640 * 480).fill(200);
    assert.equal(S.findGrid(blank, 640, 480), null);
    const speckled = blank.slice();
    for (let i = 0; i < 300; i++) speckled[(20 + (i * 37) % 300) * 640 + 30 + (i * 91) % 400] = 30;
    assert.equal(S.findGrid(speckled, 640, 480), null);
});

test("an empty grid reads as all zeros", () => {
    const corners = [[80, 30], [520, 30], [520, 470], [80, 470]];
    const { frame, width, height } = photo("0".repeat(81), corners);
    const found = S.findGrid(frame, width, height);
    assert.equal(S.readDigits(S.warp(frame, width, height, found), classifier()), "0".repeat(81));
});

test("conflicts lists cells that repeat a digit in a row, column or box", () => {
    assert.deepEqual(S.conflicts(PUZZLE), []);
    const bad = "55" + PUZZLE.slice(2);
    assert.deepEqual(S.conflicts(bad).sort(), ["0,0", "0,1"]);
});

test("stabilizer locks after three equal plausible reads and ignores stray reads", () => {
    const s = S.createStabilizer();
    const other = PUZZLE.replace("5", "0");
    assert.equal(s.feed(PUZZLE).locked, null);
    assert.equal(s.feed(PUZZLE).locked, null);
    assert.equal(s.feed(PUZZLE).locked, PUZZLE);
    for (let i = 0; i < 5; i++) assert.equal(s.feed(other).locked, PUZZLE, "a few different reads do not unlock");
    assert.equal(s.feed(PUZZLE).locked, PUZZLE);
    for (let i = 0; i < 5; i++) s.feed(other);
    assert.equal(s.feed(other).locked, null, "six different reads in a row unlock");
});

test("stabilizer rejects implausible reads (too few givens, repeated digits)", () => {
    const s = S.createStabilizer();
    for (let i = 0; i < 5; i++) assert.equal(s.feed("0".repeat(80) + "1").locked, null);
    for (let i = 0; i < 5; i++) assert.equal(s.feed("55" + PUZZLE.slice(2)).locked, null);
    for (let i = 0; i < 5; i++) assert.equal(s.feed(null).locked, null);
});

test("stabilizer needs the reads to be consecutive", () => {
    const s = S.createStabilizer();
    const other = PUZZLE.replace("5", "0");
    s.feed(PUZZLE); s.feed(other); s.feed(PUZZLE); s.feed(other);
    assert.equal(s.locked, null);
});

test("smoothCorners damps small moves and follows big jumps at once", () => {
    const a = [[0, 0], [100, 0], [100, 100], [0, 100]];
    const b = a.map(([x, y]) => [x + 4, y]);
    assert.deepEqual(S.smoothCorners(a, b)[0], [2, 0]);
    const far = a.map(([x, y]) => [x + 60, y]);
    assert.deepEqual(S.smoothCorners(a, far), far);
    assert.equal(S.smoothCorners(null, a), a);
});

test("cellTransform maps the unit square of a cell onto the frame", () => {
    const corners = [[100, 50], [550, 50], [550, 500], [100, 500]]; // scale 1 on a 450 grid
    const [a, b, c, d, e, f] = S.cellTransform(corners, 2, 3);
    assert.deepEqual([a, b, c, d].map(Math.round), [50, 0, 0, 50]);
    assert.deepEqual([Math.round(e), Math.round(f)], [250, 150]);
});
