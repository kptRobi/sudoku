"use strict";

// Checks that the colour pairs defined in style.css keep WCAG 2.1 contrast:
// 4.5:1 for text (AA), 3:1 for UI components such as borders and the focus ring (1.4.11).

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const css = fs.readFileSync(path.join(__dirname, "../../main/resources/static/style.css"), "utf8");
const rootBlock = css.slice(css.indexOf(":root"), css.indexOf("}", css.indexOf(":root")));
const colors = {};
for (const m of rootBlock.matchAll(/--([\w-]+):\s*(#[0-9a-fA-F]{6})\b/g)) {
    colors[m[1]] = m[2];
}

function luminance(hex) {
    const [r, g, b] = [1, 3, 5]
        .map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
        .map((x) => (x <= 0.03928 ? x / 12.92 : ((x + 0.055) / 1.055) ** 2.4));
    return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

function ratio(a, b) {
    const [hi, lo] = [luminance(colors[a]), luminance(colors[b])].sort((x, y) => y - x);
    return (hi + 0.05) / (lo + 0.05);
}

const TEXT = [
    ["text", "bg"], ["text", "surface"], ["muted", "bg"], ["muted", "surface"],
    ["user-text", "surface"], ["user-text", "peer-bg"], ["user-text", "same-bg"], ["user-text", "selected-bg"],
    ["user-text", "conflict-bg"], ["user-text", "hint-bg"],
    ["given-text", "given-bg"], ["given-text", "peer-bg"], ["given-text", "given-peer-bg"],
    ["text", "selected-bg"], ["text", "same-bg"],
    ["conflict-text", "conflict-bg"], ["mistake-text", "mistake-bg"],
    ["primary-text", "primary"], ["primary", "bg"], ["error", "bg"], ["success", "bg"],
];

const COMPONENTS = [
    ["line", "surface"], ["line", "bg"], ["line-strong", "surface"],
    ["focus", "surface"], ["focus", "bg"], ["focus", "selected-bg"], ["focus", "given-bg"], ["focus", "same-bg"],
    ["focus", "conflict-bg"], ["focus", "mistake-bg"],
];

for (const [fg, bg] of TEXT) {
    test(`text ${fg} on ${bg} has contrast of at least 4.5`, () => {
        assert.ok(colors[fg] && colors[bg], `missing colour variable for ${fg} or ${bg}`);
        assert.ok(ratio(fg, bg) >= 4.5, `${fg} on ${bg} is ${ratio(fg, bg).toFixed(2)}`);
    });
}

for (const [fg, bg] of COMPONENTS) {
    test(`component ${fg} against ${bg} has contrast of at least 3`, () => {
        assert.ok(colors[fg] && colors[bg], `missing colour variable for ${fg} or ${bg}`);
        assert.ok(ratio(fg, bg) >= 3, `${fg} against ${bg} is ${ratio(fg, bg).toFixed(2)}`);
    });
}
