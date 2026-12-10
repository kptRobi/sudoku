"""Usage: python -m sudoku_scan photo.jpg [--solve [--api http://localhost:8080]]"""

import argparse
import json
import sys
import urllib.error
import urllib.request

from .scan import conflicts, scan_file


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(prog="sudoku_scan", description="Read a Sudoku puzzle from a photo.")
    parser.add_argument("image")
    parser.add_argument("--solve", action="store_true", help="solve it with the Sudoku API (POST /api/solver)")
    parser.add_argument("--api", default="http://localhost:8080", help="base URL of the API")
    args = parser.parse_args(argv)

    puzzle = scan_file(args.image)
    print(puzzle)
    bad = conflicts(puzzle)
    if bad:
        print("warning: repeated digits (probably misread) at (row, col): "
              + ", ".join(f"({r + 1},{c + 1})" for r, c in bad), file=sys.stderr)
    if args.solve:
        request = urllib.request.Request(
            args.api.rstrip("/") + "/api/solver",
            data=json.dumps({"puzzle": puzzle}).encode(),
            headers={"Content-Type": "application/json"},
        )
        try:
            with urllib.request.urlopen(request, timeout=10) as response:
                body = json.load(response)
        except urllib.error.HTTPError as e:
            print(f"the API refused the puzzle: {e.code} {e.read().decode()[:200]}", file=sys.stderr)
            return 1
        except urllib.error.URLError as e:
            print(f"cannot reach the API at {args.api}: {e.reason}", file=sys.stderr)
            return 1
        print(body["solution"])
        if not body["unique"]:
            print("warning: the puzzle has more than one solution", file=sys.stderr)
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
