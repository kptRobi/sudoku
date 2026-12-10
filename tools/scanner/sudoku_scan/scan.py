"""Photo -> puzzle string."""

import cv2
import numpy as np

from .digits import ink_threshold, recognise
from .grid import CELL, flatten_grid


def scan_image(image: np.ndarray) -> str:
    """The puzzle in the image as 81 characters, row by row, 0 for an empty cell."""
    grid = flatten_grid(image)
    threshold = ink_threshold(grid)
    digits = []
    for row in range(9):
        for col in range(9):
            cell = grid[row * CELL:(row + 1) * CELL, col * CELL:(col + 1) * CELL]
            digits.append(str(recognise(cell, threshold)))
    return "".join(digits)


def scan_file(path: str) -> str:
    image = cv2.imread(path, cv2.IMREAD_COLOR)
    if image is None:
        raise ValueError(f"cannot read an image from {path}")
    return scan_image(image)


def conflicts(puzzle: str) -> list[tuple[int, int]]:
    """Cells (row, col) whose digit repeats in their row, column or box: almost always misread digits."""
    bad = set()
    for i in range(81):
        if puzzle[i] == "0":
            continue
        for j in range(i + 1, 81):
            if puzzle[j] == puzzle[i] and (i // 9 == j // 9 or i % 9 == j % 9
                                           or (i // 27 == j // 27 and (i % 9) // 3 == (j % 9) // 3)):
                bad.update(((i // 9, i % 9), (j // 9, j % 9)))
    return sorted(bad)
