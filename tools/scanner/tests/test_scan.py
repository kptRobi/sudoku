import cv2
import numpy as np
import pytest

from sudoku_scan import scan_image
from sudoku_scan.scan import conflicts

PUZZLE = "530070000600195000098000060800060003400803001700020006060000280000419005000080079"


def render(puzzle: str, face=cv2.FONT_HERSHEY_SIMPLEX, side=630, margin=80, warp=False, noise=0.0, seed=1):
    """A synthetic photo: a sheet of paper with a printed grid, optionally in perspective and noisy."""
    rng = np.random.default_rng(seed)
    size = side + 2 * margin
    image = np.full((size, size, 3), 235, np.uint8)
    cell = side / 9
    for i in range(10):
        thickness = 4 if i % 3 == 0 else 1
        p = int(margin + i * cell)
        cv2.line(image, (margin, p), (margin + side, p), (20, 20, 20), thickness)
        cv2.line(image, (p, margin), (p, margin + side), (20, 20, 20), thickness)
    for i, ch in enumerate(puzzle):
        if ch == "0":
            continue
        (tw, th), _ = cv2.getTextSize(ch, face, 1.9, 3)
        x = int(margin + (i % 9) * cell + (cell - tw) / 2)
        y = int(margin + (i // 9) * cell + (cell + th) / 2)
        cv2.putText(image, ch, (x, y), face, 1.9, (20, 20, 20), 3, cv2.LINE_AA)
    if warp:
        src = np.float32([[0, 0], [size, 0], [size, size], [0, size]])
        dst = np.float32([[40, 25], [size - 15, 60], [size - 50, size - 20], [10, size - 70]])
        image = cv2.warpPerspective(image, cv2.getPerspectiveTransform(src, dst), (size, size),
                                    borderValue=(90, 110, 130))
    if noise:
        image = np.clip(image + rng.normal(0, noise, image.shape), 0, 255).astype(np.uint8)
    return image


@pytest.mark.parametrize("face", [cv2.FONT_HERSHEY_SIMPLEX, cv2.FONT_HERSHEY_DUPLEX])
def test_reads_a_clean_grid(face):
    assert scan_image(render(PUZZLE, face)) == PUZZLE


def test_reads_a_grid_in_perspective_with_noise():
    assert scan_image(render(PUZZLE, warp=True, noise=12)) == PUZZLE


def test_reads_a_picture_that_is_only_the_grid():
    image = render(PUZZLE, margin=0)
    assert scan_image(image) == PUZZLE


def test_blank_grid_gives_all_zeros():
    assert scan_image(render("0" * 81)) == "0" * 81


def test_conflicts_finds_repeated_digits():
    broken = "55" + PUZZLE[2:]  # two 5s in the first row and box
    assert (0, 0) in conflicts(broken) and (0, 1) in conflicts(broken)
    assert conflicts(PUZZLE) == []


def test_reads_a_grid_printed_in_a_truetype_font():
    from PIL import Image, ImageDraw, ImageFont
    import os

    path = "/usr/share/fonts/truetype/liberation/LiberationSerif-Bold.ttf"
    if not os.path.exists(path):
        pytest.skip("font not installed")
    side, margin = 630, 60
    image = Image.new("RGB", (side + 2 * margin,) * 2, (240, 240, 235))
    draw = ImageDraw.Draw(image)
    cell = side / 9
    for i in range(10):
        width = 4 if i % 3 == 0 else 1
        p = margin + i * cell
        draw.line([(margin, p), (margin + side, p)], fill=(10, 10, 10), width=width)
        draw.line([(p, margin), (p, margin + side)], fill=(10, 10, 10), width=width)
    font = ImageFont.truetype(path, 46)
    for i, ch in enumerate(PUZZLE):
        if ch != "0":
            draw.text((margin + (i % 9 + 0.5) * cell, margin + (i // 9 + 0.5) * cell), ch, font=font,
                      fill=(10, 10, 10), anchor="mm")
    assert scan_image(cv2.cvtColor(np.array(image), cv2.COLOR_RGB2BGR)) == PUZZLE


def test_command_line_prints_the_puzzle(tmp_path, capsys):
    from sudoku_scan.__main__ import main

    path = tmp_path / "photo.png"
    cv2.imwrite(str(path), render(PUZZLE))

    assert main([str(path)]) == 0
    assert capsys.readouterr().out.strip() == PUZZLE
