"""Digit recognition: a k-nearest-neighbours classifier (plain NumPy) trained on digits rendered from system fonts.

No model files are shipped; the training set is generated on first use (about a second).
"""

import glob
import os
from functools import lru_cache

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

from .grid import CELL

GLYPH = 28
K = 5  # neighbours that vote
MIN_INK = 0.03  # share of dark pixels in the cell centre below which the cell counts as empty

_FONT_GLOBS = [
    "/usr/share/fonts/**/*.ttf",
    "/usr/share/fonts/**/*.otf",
    "/System/Library/Fonts/**/*.ttf",
    "C:/Windows/Fonts/*.ttf",
]
_SKIP = ("wqy", "japanese", "symbol", "dingbat", "emoji", "math", "mono-oblique")


def ink_threshold(grid: np.ndarray) -> float:
    """Gray level that separates ink from paper, from the whole grid: a single empty cell has no ink to tell by."""
    value, _ = cv2.threshold(cv2.GaussianBlur(grid, (5, 5), 0), 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU)
    return value


def preprocess_cell(cell: np.ndarray, threshold: float | None = None) -> np.ndarray | None:
    """Normalised GLYPH x GLYPH image of the digit in a CELL x CELL gray cell, or None for an empty cell.

    ``threshold`` is the ink level of the whole grid; without it the cell is split by its own Otsu level.
    """
    margin = CELL // 8
    inner = cv2.GaussianBlur(cell, (3, 3), 0)[margin:-margin, margin:-margin]
    if threshold is None:
        _, binary = cv2.threshold(inner, 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
    else:
        _, binary = cv2.threshold(inner, threshold, 255, cv2.THRESH_BINARY_INV)
    binary = cv2.morphologyEx(binary, cv2.MORPH_OPEN, np.ones((2, 2), np.uint8))
    count, labels, stats, _ = cv2.connectedComponentsWithStats(binary)
    h, w = binary.shape
    best, best_area = None, 0
    for i in range(1, count):
        x, y, bw, bh, area = stats[i]
        # A grid line leftover runs across the whole crop and is thin; a digit may touch the crop edge
        # when the photo is a little misaligned, but it is never that thin.
        line = (bw >= w - 1 and bh <= 0.25 * h) or (bh >= h - 1 and bw <= 0.25 * w)
        if line or area < 0.02 * h * w or bh < 0.3 * h:
            continue  # grid line, speck or noise
        if area > best_area:
            best, best_area = i, area
    if best is None:
        return None
    x, y, bw, bh, _ = stats[best]
    digit = (labels[y:y + bh, x:x + bw] == best).astype(np.uint8) * 255
    scale = 20.0 / max(bw, bh)
    digit = cv2.resize(digit, (max(1, round(bw * scale)), max(1, round(bh * scale))), interpolation=cv2.INTER_AREA)
    canvas = np.zeros((GLYPH, GLYPH), np.uint8)
    top, left = (GLYPH - digit.shape[0]) // 2, (GLYPH - digit.shape[1]) // 2
    canvas[top:top + digit.shape[0], left:left + digit.shape[1]] = digit
    return canvas


def _font_files() -> list[str]:
    found = set()
    for pattern in _FONT_GLOBS:
        found.update(glob.glob(pattern, recursive=True))
    return sorted(f for f in found if not any(s in os.path.basename(f).lower() for s in _SKIP))[:80]


def _render_pil(path: str, digit: int, size: int, shift: tuple[int, int]) -> np.ndarray | None:
    try:
        font = ImageFont.truetype(path, size)
    except OSError:
        return None
    image = Image.new("L", (CELL, CELL), 255)
    draw = ImageDraw.Draw(image)
    box = draw.textbbox((0, 0), str(digit), font=font)
    x = (CELL - (box[2] - box[0])) // 2 - box[0] + shift[0]
    y = (CELL - (box[3] - box[1])) // 2 - box[1] + shift[1]
    draw.text((x, y), str(digit), font=font, fill=0)
    return np.array(image)


def _render_hershey(face: int, digit: int, scale: float, thickness: int) -> np.ndarray:
    image = np.full((CELL, CELL), 255, np.uint8)
    (tw, th), _ = cv2.getTextSize(str(digit), face, scale, thickness)
    cv2.putText(image, str(digit), ((CELL - tw) // 2, (CELL + th) // 2), face, scale, 0, thickness, cv2.LINE_AA)
    return image


@lru_cache(maxsize=1)
def _training_set() -> tuple[np.ndarray, np.ndarray]:
    samples, labels = [], []

    def add(cell, digit):
        glyph = None if cell is None else preprocess_cell(cell)
        if glyph is not None:
            samples.append(glyph.astype(np.float32).ravel() / 255.0)
            labels.append(digit)

    for digit in range(1, 10):
        for face in (cv2.FONT_HERSHEY_SIMPLEX, cv2.FONT_HERSHEY_DUPLEX, cv2.FONT_HERSHEY_TRIPLEX):
            for scale, thickness in ((1.0, 1), (1.2, 2), (1.4, 2)):
                add(_render_hershey(face, digit, scale, thickness), digit)
        for path in _font_files():
            for size in (26, 32, 38):
                for shift in ((0, 0), (2, -2), (-2, 2)):
                    add(_render_pil(path, digit, size, shift), digit)
    return np.array(samples, np.float32), np.array(labels, np.int32)


def recognise(cell: np.ndarray, threshold: float | None = None) -> int:
    """The digit 1-9 in a CELL x CELL gray cell, or 0 when the cell is empty."""
    glyph = preprocess_cell(cell, threshold)
    if glyph is None:
        return 0
    sample = glyph.astype(np.float32).reshape(1, -1) / 255.0
    samples, labels = _training_set()
    distances = ((samples - sample) ** 2).sum(axis=1)
    nearest = labels[np.argsort(distances)[:K]]
    return int(np.bincount(nearest, minlength=10).argmax())
