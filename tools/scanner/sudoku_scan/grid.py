"""Finding the Sudoku grid in a photo and flattening it into a square image."""

import cv2
import numpy as np

CELL = 50
SIDE = CELL * 9


def order_corners(points: np.ndarray) -> np.ndarray:
    """Order four points as top-left, top-right, bottom-right, bottom-left."""
    pts = points.reshape(4, 2).astype(np.float32)
    s = pts.sum(axis=1)
    d = np.diff(pts, axis=1).ravel()
    return np.array([pts[np.argmin(s)], pts[np.argmin(d)], pts[np.argmax(s)], pts[np.argmax(d)]], dtype=np.float32)


def _line_groups(profile: np.ndarray) -> int:
    """Number of separate dark runs in a row (or column) brightness profile: the printed grid lines.

    Lines are the rows that are clearly darker than the typical row; thin lines are much fainter than the
    thick box borders, so the bar is a quarter of the strongest dip.
    """
    dip = np.median(profile) - profile
    strong = dip > 0.25 * dip.max() if dip.max() > 10 else np.zeros(len(profile), bool)
    return int(np.count_nonzero(strong[1:] & ~strong[:-1]) + int(strong[0]))


def _warp(gray: np.ndarray, corners: np.ndarray) -> np.ndarray:
    target = np.array([[0, 0], [SIDE - 1, 0], [SIDE - 1, SIDE - 1], [0, SIDE - 1]], dtype=np.float32)
    matrix = cv2.getPerspectiveTransform(corners, target)
    return cv2.warpPerspective(gray, matrix, (SIDE, SIDE), flags=cv2.INTER_AREA)


def _grid_score(flat: np.ndarray) -> int:
    """How many grid lines (up to 12 + 12) a flattened candidate shows. A sheet of paper shows about two."""
    flat = flat.astype(np.float32)
    return min(_line_groups(flat.mean(axis=1)), 12) + min(_line_groups(flat.mean(axis=0)), 12)


def find_grid_corners(gray: np.ndarray) -> np.ndarray | None:
    """Corners of the quadrilateral that looks most like a Sudoku grid, or None when there is none.

    Candidates are big convex quadrilaterals: the grid frame, but also the sheet of paper around it, which
    shows the grid lines too. Among the candidates that show (nearly) the most lines the smallest one wins,
    which is the frame itself.
    """
    blurred = cv2.GaussianBlur(gray, (7, 7), 0)
    binary = cv2.adaptiveThreshold(blurred, 255, cv2.ADAPTIVE_THRESH_GAUSSIAN_C, cv2.THRESH_BINARY_INV, 11, 2)
    contours, _ = cv2.findContours(binary, cv2.RETR_LIST, cv2.CHAIN_APPROX_SIMPLE)
    image_area = gray.shape[0] * gray.shape[1]
    candidates = []  # (score, area, corners)
    for contour in sorted(contours, key=cv2.contourArea, reverse=True)[:10]:
        area = cv2.contourArea(contour)
        if area < 0.1 * image_area:
            break
        approx = cv2.approxPolyDP(contour, 0.02 * cv2.arcLength(contour, True), True)
        if len(approx) != 4 or not cv2.isContourConvex(approx):
            continue
        corners = order_corners(approx)
        candidates.append((_grid_score(_warp(gray, corners)), area, corners))
    if not candidates:
        return None
    top = max(score for score, _, _ in candidates)
    if top < 12:
        return None
    good = [c for c in candidates if c[0] >= 0.8 * top]
    return min(good, key=lambda c: c[1])[2]


def flatten_grid(image: np.ndarray) -> np.ndarray:
    """Grayscale, square (SIDE x SIDE) view of the grid. Without a detectable frame the whole image is used."""
    gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY) if image.ndim == 3 else image
    corners = find_grid_corners(gray)
    if corners is None:
        return cv2.resize(gray, (SIDE, SIDE), interpolation=cv2.INTER_AREA)
    return _warp(gray, corners)
