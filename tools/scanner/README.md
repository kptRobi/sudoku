# sudoku_scan

Reads a Sudoku puzzle from a photo or a screenshot and prints it as the 81-character string the API's
`POST /api/solver` expects (`0` = empty cell). Optionally solves it with the running API.

```bash
cd tools/scanner
pip install -r requirements.txt
python -m sudoku_scan photo.jpg                 # prints the 81 characters
python -m sudoku_scan photo.jpg --solve         # also solves it with http://localhost:8080
python -m sudoku_scan photo.jpg --solve --api http://host:8080
```

The exit code is 1 when the scan contains repeated digits in a row, column or box (almost always a
misread digit) or the API refuses the puzzle; the warning lists the cells.

## How it works

1. **Grid**: OpenCV finds big four-sided shapes; the one that shows the grid lines, and is the smallest of those
   (so the frame and not the sheet of paper around it), is flattened to a square. A picture without a frame is
   used as it is.
2. **Digits**: each cell is cut out, the ink is separated from the paper with one threshold for the whole grid,
   and the digit is classified by k-nearest-neighbours (NumPy) against digits rendered from the fonts installed on
   the machine (plus OpenCV's built-in fonts). No model files are stored; training takes about a second.

Limits: printed digits only (no handwriting), a reasonably flat and well lit photo, at least one font with
regular digits installed.

## Tests

```bash
python -m pytest
```

The tests draw synthetic photos (clean, in perspective with noise, grid only, in a TrueType font, empty grid).
