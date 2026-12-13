"use strict";

// Reading a Sudoku grid from a camera frame, in plain JavaScript (no OpenCV, no network, no DOM), so it can be
// unit tested with `node --test` on synthetic images (see src/test/js/scan.test.js).
//
// Pipeline: gray frame -> adaptive threshold -> biggest connected piece of ink that is not touching the frame
// edge (the printed grid lines are one connected piece) -> its four extreme points are the grid corners ->
// perspective warp to a square -> Otsu threshold -> per cell digit glyph -> nearest template.
// Templates are rendered by the caller (the page uses canvas fonts, the tests a small bitmap font).

(function (root) {
    const SIDE = 450;
    const CELL = SIDE / 9;
    const GLYPH = 16;

    // ---- small helpers -------------------------------------------------------------------------------------

    /** RGBA ImageData-like buffer to a gray Uint8Array. */
    function toGray(rgba, width, height) {
        const gray = new Uint8Array(width * height);
        for (let i = 0, j = 0; i < gray.length; i++, j += 4) {
            gray[i] = (rgba[j] * 77 + rgba[j + 1] * 150 + rgba[j + 2] * 29) >> 8;
        }
        return gray;
    }

    /** Ink mask: pixels clearly darker than the mean of their neighbourhood (integral image). */
    function adaptiveInk(gray, width, height) {
        const radius = Math.max(7, Math.round(width / 40));
        const integral = new Float64Array((width + 1) * (height + 1));
        for (let y = 0; y < height; y++) {
            let row = 0;
            for (let x = 0; x < width; x++) {
                row += gray[y * width + x];
                integral[(y + 1) * (width + 1) + x + 1] = integral[y * (width + 1) + x + 1] + row;
            }
        }
        const ink = new Uint8Array(width * height);
        for (let y = 0; y < height; y++) {
            const y0 = Math.max(0, y - radius), y1 = Math.min(height, y + radius + 1);
            for (let x = 0; x < width; x++) {
                const x0 = Math.max(0, x - radius), x1 = Math.min(width, x + radius + 1);
                const sum = integral[y1 * (width + 1) + x1] - integral[y0 * (width + 1) + x1]
                    - integral[y1 * (width + 1) + x0] + integral[y0 * (width + 1) + x0];
                const mean = sum / ((x1 - x0) * (y1 - y0));
                ink[y * width + x] = gray[y * width + x] < mean - 12 ? 1 : 0;
            }
        }
        return thinOnly(ink, width, height, radius);
    }

    /**
     * Keeps only thin strokes (printed lines, digits). The dark side of an edge, such as a sheet of paper on a
     * table, also passes the threshold but forms a band as wide as the window; it would glue the grid to the
     * paper edge. Everything covered by a solid square of ink (morphological opening) is dropped; a line
     * crossing is far smaller than that square.
     */
    function thinOnly(ink, width, height, radius) {
        const size = Math.max(4, Math.round(0.6 * radius));
        const W = width + 1;
        const sum = (img) => {
            const t = new Int32Array(W * (height + 1));
            for (let y = 0; y < height; y++) {
                let row = 0;
                for (let x = 0; x < width; x++) { row += img[y * width + x]; t[(y + 1) * W + x + 1] = t[y * W + x + 1] + row; }
            }
            return t;
        };
        const window = (t, x, y) => t[(y + size) * W + x + size] - t[y * W + x + size] - t[(y + size) * W + x] + t[y * W + x];
        const inkSum = sum(ink);
        const solid = new Uint8Array(width * height); // top-left corners of fully inked size x size squares
        for (let y = 0; y + size <= height; y++) {
            for (let x = 0; x + size <= width; x++) solid[y * width + x] = window(inkSum, x, y) === size * size ? 1 : 0;
        }
        const solidSum = sum(solid);
        const thin = new Uint8Array(width * height);
        for (let y = 0; y < height; y++) {
            for (let x = 0; x < width; x++) {
                if (!ink[y * width + x]) continue;
                const x0 = Math.max(0, x - size + 1), y0 = Math.max(0, y - size + 1);
                const covered = solidSum[(y + 1) * W + x + 1] - solidSum[y0 * W + x + 1] - solidSum[(y + 1) * W + x0] + solidSum[y0 * W + x0];
                thin[y * width + x] = covered > 0 ? 0 : 1;
            }
        }
        return thin;
    }

    /** Connected components (8-neighbourhood) of a 0/1 mask. */
    function components(mask, width, height) {
        const labels = new Int32Array(width * height);
        const stack = new Int32Array(width * height);
        const found = [];
        for (let start = 0; start < mask.length; start++) {
            if (!mask[start] || labels[start]) continue;
            const id = found.length + 1;
            const c = { id, count: 0, minX: width, minY: height, maxX: 0, maxY: 0, tl: null, tr: null, br: null, bl: null };
            let tlV = Infinity, brV = -Infinity, trV = -Infinity, blV = Infinity;
            let top = 0;
            stack[top++] = start;
            labels[start] = id;
            while (top > 0) {
                const p = stack[--top];
                const x = p % width, y = (p - x) / width;
                c.count++;
                if (x < c.minX) c.minX = x;
                if (x > c.maxX) c.maxX = x;
                if (y < c.minY) c.minY = y;
                if (y > c.maxY) c.maxY = y;
                if (x + y < tlV) { tlV = x + y; c.tl = [x, y]; }
                if (x + y > brV) { brV = x + y; c.br = [x, y]; }
                if (x - y > trV) { trV = x - y; c.tr = [x, y]; }
                if (x - y < blV) { blV = x - y; c.bl = [x, y]; }
                if (x > 0 && mask[p - 1] && !labels[p - 1]) { labels[p - 1] = id; stack[top++] = p - 1; }
                if (x < width - 1 && mask[p + 1] && !labels[p + 1]) { labels[p + 1] = id; stack[top++] = p + 1; }
                if (y > 0 && mask[p - width] && !labels[p - width]) { labels[p - width] = id; stack[top++] = p - width; }
                if (y < height - 1 && mask[p + width] && !labels[p + width]) { labels[p + width] = id; stack[top++] = p + width; }
                for (const q of [p - width - 1, p - width + 1, p + width - 1, p + width + 1]) { // diagonal neighbours
                    const qx = q % width;
                    if (q >= 0 && q < mask.length && Math.abs(qx - x) === 1 && mask[q] && !labels[q]) { labels[q] = id; stack[top++] = q; }
                }
            }
            found.push(c);
        }
        return { labels, found };
    }

    function polygonArea(points) {
        let area = 0;
        for (let i = 0; i < points.length; i++) {
            const [x1, y1] = points[i], [x2, y2] = points[(i + 1) % points.length];
            area += x1 * y2 - x2 * y1;
        }
        return Math.abs(area) / 2;
    }

    function isConvex(points) {
        let sign = 0;
        for (let i = 0; i < points.length; i++) {
            const a = points[i], b = points[(i + 1) % points.length], c = points[(i + 2) % points.length];
            const cross = (b[0] - a[0]) * (c[1] - b[1]) - (b[1] - a[1]) * (c[0] - b[0]);
            if (cross === 0) continue;
            if (sign === 0) sign = Math.sign(cross);
            else if (Math.sign(cross) !== sign) return false;
        }
        return true;
    }

    // ---- grid detection ------------------------------------------------------------------------------------

    /**
     * Corners [tl, tr, br, bl] (pixels of the given gray frame) of the Sudoku grid, or null.
     * The grid is the piece of ink with the most pixels that does not touch the frame edge (a sheet of paper
     * is just a thin outline, the grid is twenty lines), and is big and convex enough to be a grid.
     */
    function findGrid(gray, width, height) {
        const ink = adaptiveInk(gray, width, height);
        const { found } = components(ink, width, height);
        let best = null;
        for (const c of found) {
            if (c.minX <= 1 || c.minY <= 1 || c.maxX >= width - 2 || c.maxY >= height - 2) continue;
            if ((c.maxX - c.minX) * (c.maxY - c.minY) < 0.08 * width * height) continue;
            if (!best || c.count > best.count) best = c;
        }
        if (!best) return null;
        const corners = [best.tl, best.tr, best.br, best.bl];
        if (!isConvex(corners)) return null;
        const area = polygonArea(corners);
        if (area < 0.08 * width * height) return null;
        // A grid has about twenty lines: far more ink than the outline of its quadrilateral.
        const perimeter = corners.reduce((s, p, i) => s + Math.hypot(p[0] - corners[(i + 1) % 4][0], p[1] - corners[(i + 1) % 4][1]), 0);
        if (best.count < 3 * perimeter) return null;
        const sides = corners.map((p, i) => Math.hypot(p[0] - corners[(i + 1) % 4][0], p[1] - corners[(i + 1) % 4][1]));
        if (Math.max(...sides) > 2.2 * Math.min(...sides)) return null;
        return corners;
    }

    // ---- perspective ---------------------------------------------------------------------------------------

    /** Homography (3x3 as 9 numbers) mapping the four `from` points onto the four `to` points. */
    function homography(from, to) {
        const a = [], b = [];
        for (let i = 0; i < 4; i++) {
            const [x, y] = from[i], [u, v] = to[i];
            a.push([x, y, 1, 0, 0, 0, -u * x, -u * y]); b.push(u);
            a.push([0, 0, 0, x, y, 1, -v * x, -v * y]); b.push(v);
        }
        for (let col = 0; col < 8; col++) {
            let pivot = col;
            for (let r = col + 1; r < 8; r++) if (Math.abs(a[r][col]) > Math.abs(a[pivot][col])) pivot = r;
            [a[col], a[pivot]] = [a[pivot], a[col]];
            [b[col], b[pivot]] = [b[pivot], b[col]];
            for (let r = 0; r < 8; r++) {
                if (r === col) continue;
                const f = a[r][col] / a[col][col];
                for (let k = col; k < 8; k++) a[r][k] -= f * a[col][k];
                b[r] -= f * b[col];
            }
        }
        return [...b.map((v, i) => v / a[i][i]), 1];
    }

    function project(h, x, y) {
        const w = h[6] * x + h[7] * y + h[8];
        return [(h[0] * x + h[1] * y + h[2]) / w, (h[3] * x + h[4] * y + h[5]) / w];
    }

    const SQUARE = [[0, 0], [SIDE, 0], [SIDE, SIDE], [0, SIDE]];

    /** Square SIDE x SIDE gray view of the grid with the given corners (bilinear sampling). */
    function warp(gray, width, height, corners) {
        const h = homography(SQUARE, corners); // square pixel -> frame pixel
        const out = new Uint8Array(SIDE * SIDE);
        for (let y = 0; y < SIDE; y++) {
            for (let x = 0; x < SIDE; x++) {
                const [sx, sy] = project(h, x + 0.5, y + 0.5);
                const x0 = Math.floor(sx - 0.5), y0 = Math.floor(sy - 0.5);
                if (x0 < 0 || y0 < 0 || x0 >= width - 1 || y0 >= height - 1) { out[y * SIDE + x] = 255; continue; }
                const fx = sx - 0.5 - x0, fy = sy - 0.5 - y0, i = y0 * width + x0;
                out[y * SIDE + x] = gray[i] * (1 - fx) * (1 - fy) + gray[i + 1] * fx * (1 - fy)
                    + gray[i + width] * (1 - fx) * fy + gray[i + width + 1] * fx * fy;
            }
        }
        return out;
    }

    // ---- digits --------------------------------------------------------------------------------------------

    /** 3x3 box blur. */
    function blur(gray, width, height) {
        const out = new Uint8Array(gray.length);
        for (let y = 0; y < height; y++) {
            for (let x = 0; x < width; x++) {
                let sum = 0, n = 0;
                for (let dy = -1; dy <= 1; dy++) for (let dx = -1; dx <= 1; dx++) {
                    const xx = x + dx, yy = y + dy;
                    if (xx >= 0 && yy >= 0 && xx < width && yy < height) { sum += gray[yy * width + xx]; n++; }
                }
                out[y * width + x] = sum / n;
            }
        }
        return out;
    }

    /** Square gray image turned by `degrees` about its centre; uncovered corners become the brightest value. */
    function rotate(gray, size, degrees) {
        const out = new Uint8Array(gray.length).fill(255);
        const a = degrees * Math.PI / 180, cos = Math.cos(a), sin = Math.sin(a), mid = (size - 1) / 2;
        for (let y = 0; y < size; y++) {
            for (let x = 0; x < size; x++) {
                const sx = Math.round(mid + (x - mid) * cos + (y - mid) * sin);
                const sy = Math.round(mid - (x - mid) * sin + (y - mid) * cos);
                if (sx >= 0 && sy >= 0 && sx < size && sy < size) out[y * size + x] = gray[sy * size + sx];
            }
        }
        return out;
    }

    /** Square gray image sheared horizontally about its centre (what perspective does to a digit). */
    function shearX(gray, size, k) {
        const out = new Uint8Array(gray.length).fill(255);
        const mid = (size - 1) / 2;
        for (let y = 0; y < size; y++) {
            for (let x = 0; x < size; x++) {
                const sx = Math.round(x - k * (y - mid));
                if (sx >= 0 && sx < size) out[y * size + x] = gray[y * size + sx];
            }
        }
        return out;
    }

    function otsu(gray) {
        const hist = new Float64Array(256);
        for (const v of gray) hist[v]++;
        let total = gray.length, sum = 0;
        for (let i = 0; i < 256; i++) sum += i * hist[i];
        let sumB = 0, wB = 0, best = 0, threshold = 128;
        for (let t = 0; t < 256; t++) {
            wB += hist[t];
            if (!wB) continue;
            const wF = total - wB;
            if (!wF) break;
            sumB += t * hist[t];
            const between = wB * wF * (sumB / wB - (sum - sumB) / wF) ** 2;
            if (between > best) { best = between; threshold = t; }
        }
        return threshold;
    }

    /**
     * Normalised GLYPH x GLYPH Float32Array of the digit in a CELL x CELL gray cell (given as a view into a
     * bigger image: data, offset of the cell's top-left pixel, row stride), or null for an empty cell.
     */
    function glyphOf(data, offset, stride, threshold, size = CELL) {
        const margin = Math.round(size / 7);
        const w = Math.round(size) - 2 * margin, h = w;
        const mask = new Uint8Array(w * h);
        for (let y = 0; y < h; y++) {
            for (let x = 0; x < w; x++) {
                mask[y * w + x] = data[offset + (y + margin) * stride + x + margin] <= threshold ? 1 : 0;
            }
        }
        const { labels, found } = components(mask, w, h);
        let best = null;
        for (const c of found) {
            const bw = c.maxX - c.minX + 1, bh = c.maxY - c.minY + 1;
            // leftover of a grid line: touches the crop edge and is thin; speck: small
            const line = (bw >= w - 1 && bh <= 0.25 * h) || (bh >= h - 1 && bw <= 0.25 * w);
            if (line || bh < 0.3 * h || c.count < 0.02 * w * h) continue;
            if (!best || c.count > best.count) best = c;
        }
        if (!best) return null;
        const bw = best.maxX - best.minX + 1, bh = best.maxY - best.minY + 1;
        const target = 12, scale = target / Math.max(bw, bh);
        const ow = Math.max(1, Math.round(bw * scale)), oh = Math.max(1, Math.round(bh * scale));
        const glyph = new Float32Array(GLYPH * GLYPH);
        const left = Math.floor((GLYPH - ow) / 2), top = Math.floor((GLYPH - oh) / 2);
        for (let y = 0; y < oh; y++) {
            for (let x = 0; x < ow; x++) {
                // box average of the source pixels that fall into this output pixel
                const sx0 = best.minX + Math.floor(x / scale), sx1 = Math.max(sx0 + 1, best.minX + Math.floor((x + 1) / scale));
                const sy0 = best.minY + Math.floor(y / scale), sy1 = Math.max(sy0 + 1, best.minY + Math.floor((y + 1) / scale));
                let on = 0, n = 0;
                for (let sy = sy0; sy < sy1 && sy <= best.maxY; sy++) {
                    for (let sx = sx0; sx < sx1 && sx <= best.maxX; sx++) { n++; if (labels[sy * w + sx] === best.id) on++; }
                }
                glyph[(top + y) * GLYPH + left + x] = n ? on / n : 0;
            }
        }
        return smoothGlyph(glyph);
    }

    /** 3x3 box blur of a glyph: tolerates a stroke that is a pixel off. */
    function smoothGlyph(glyph) {
        const out = new Float32Array(glyph.length);
        for (let y = 0; y < GLYPH; y++) {
            for (let x = 0; x < GLYPH; x++) {
                let sum = 0, n = 0;
                for (let dy = -1; dy <= 1; dy++) for (let dx = -1; dx <= 1; dx++) {
                    const xx = x + dx, yy = y + dy;
                    if (xx >= 0 && yy >= 0 && xx < GLYPH && yy < GLYPH) { sum += glyph[yy * GLYPH + xx]; n++; }
                }
                out[y * GLYPH + x] = sum / n;
            }
        }
        return out;
    }

    /**
     * Digit classifier. `render(digit, variant)` must return a Uint8Array CELL*CELL (450/9 = 50) gray image
     * (dark digit on a light background) of the digit; variant is 0..variants-1 (other font / thickness).
     */
    function buildClassifier(render, variants) {
        const samples = [];
        for (let digit = 1; digit <= 9; digit++) {
            for (let v = 0; v < variants; v++) {
                const cell = render(digit, v);
                // sharp and blurred: a camera frame is never as crisp as a rendered digit
                // and slightly turned, because the page is rarely held square to the camera
                for (const [angle, shear] of [[0, 0], [-6, 0], [6, 0], [0, -0.15], [0, 0.15]]) {
                    const turned = shear ? shearX(cell, CELL, shear) : angle ? rotate(cell, CELL, angle) : cell;
                    for (const image of [turned, blur(turned, CELL, CELL)]) {
                        const glyph = glyphOf(image, 0, CELL, otsu(image));
                        if (glyph) samples.push({ digit, glyph });
                    }
                }
            }
        }
        return function classify(glyph) {
            let bestDigit = 0, bestDist = Infinity;
            for (const s of samples) {
                let d = 0;
                for (let i = 0; i < glyph.length; i++) { const e = glyph[i] - s.glyph[i]; d += e * e; }
                if (d < bestDist) { bestDist = d; bestDigit = s.digit; }
            }
            return bestDigit;
        };
    }

    /** 81 characters (0 = empty) read from a flattened SIDE x SIDE grid. */
    function readDigits(flat, classify) {
        const threshold = otsu(flat);
        let text = "";
        for (let r = 0; r < 9; r++) {
            for (let c = 0; c < 9; c++) {
                const glyph = glyphOf(flat, Math.round(r * CELL) * SIDE + Math.round(c * CELL), SIDE, threshold);
                text += glyph ? classify(glyph) : 0;
            }
        }
        return text;
    }

    /** Cells (as "row,col" strings) that repeat a digit of their row, column or box. */
    function conflicts(text) {
        const bad = new Set();
        for (let i = 0; i < 81; i++) {
            if (text[i] === "0") continue;
            for (let j = i + 1; j < 81; j++) {
                if (text[j] !== text[i]) continue;
                const ri = Math.floor(i / 9), ci = i % 9, rj = Math.floor(j / 9), cj = j % 9;
                if (ri === rj || ci === cj || (Math.floor(ri / 3) === Math.floor(rj / 3) && Math.floor(ci / 3) === Math.floor(cj / 3))) {
                    bad.add(`${ri},${ci}`);
                    bad.add(`${rj},${cj}`);
                }
            }
        }
        return [...bad];
    }

    // ---- stabilisation -------------------------------------------------------------------------------------

    /**
     * Decides when a stream of noisy reads is a real puzzle. A puzzle is accepted ("locked") after `needed`
     * identical, plausible reads in a row (at least 17 givens, no repeated digits). Once locked, stray
     * different reads are ignored; only `forget` different plausible reads in a row unlock it, so the
     * solver is called once per puzzle and the overlay does not flicker.
     */
    function createStabilizer({ needed = 3, forget = 6 } = {}) {
        let candidate = null, streak = 0, locked = null, other = 0;
        const plausible = (t) => typeof t === "string" && t.length === 81
            && [...t].filter((ch) => ch !== "0").length >= 17 && conflicts(t).length === 0;
        return {
            feed(text) {
                const ok = plausible(text);
                if (locked) {
                    if (ok && text === locked) { other = 0; }
                    else if (ok) { other++; if (other >= forget) { locked = null; candidate = text; streak = 1; other = 0; } }
                    return { locked };
                }
                if (!ok) { candidate = null; streak = 0; return { locked }; }
                if (text === candidate) streak++; else { candidate = text; streak = 1; }
                if (streak >= needed) { locked = text; other = 0; }
                return { locked };
            },
            get locked() { return locked; },
            reset() { candidate = null; streak = 0; locked = null; other = 0; },
        };
    }

    /** Moves corners towards a new detection so the overlay does not jitter; a big jump is taken at once. */
    function smoothCorners(previous, next, alpha = 0.5) {
        if (!previous) return next;
        const size = Math.hypot(next[2][0] - next[0][0], next[2][1] - next[0][1]);
        const jump = Math.max(...next.map((p, i) => Math.hypot(p[0] - previous[i][0], p[1] - previous[i][1])));
        if (jump > 0.2 * size) return next;
        return next.map((p, i) => [previous[i][0] + alpha * (p[0] - previous[i][0]), previous[i][1] + alpha * (p[1] - previous[i][1])]);
    }

    /** Affine matrix [a,b,c,d,e,f] (for canvas setTransform) that maps a unit square drawn in cell (row, col) onto the frame. */
    function cellTransform(corners, row, col) {
        const h = homography(SQUARE, corners);
        const at = (r, c) => project(h, c * CELL, r * CELL);
        const [x0, y0] = at(row, col), [x1, y1] = at(row, col + 1), [x2, y2] = at(row + 1, col);
        return [x1 - x0, y1 - y0, x2 - x0, y2 - y0, x0, y0];
    }

    const api = {
        SIDE, CELL, toGray, findGrid, warp, homography, project, buildClassifier, readDigits, conflicts,
        createStabilizer, smoothCorners, cellTransform, otsu,
    };
    if (typeof module !== "undefined" && module.exports) {
        module.exports = api;
    } else {
        root.SudokuScan = api;
    }
})(typeof globalThis !== "undefined" ? globalThis : this);
