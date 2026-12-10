"""Read a Sudoku puzzle from a photo: find the grid, recognise the digits, optionally solve it."""

from .scan import scan_image, scan_file

__all__ = ["scan_image", "scan_file"]
