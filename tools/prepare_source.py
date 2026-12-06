#!/usr/bin/env python3
"""
Prepare a raw mandi CSV for the console application.

Adds two provenance columns (source, source_type) to the front of the file and writes
a prepared copy. The raw download is never modified.

The console application matches column names through an alias table, so the original
headers (State, District, Market, Commodity, Arrival_Date, Min_x0020_Price, ...) are
left untouched and still resolve correctly.

Usage:
  python3 tools/prepare_source.py data/raw/data_gov_in/foo.csv \
      --source "data.gov.in (Agmarknet daily price)" \
      --out data/prepared/data_gov_in_prices.csv
"""

import argparse
import csv
import sys
from pathlib import Path


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("raw", type=Path)
    parser.add_argument("--source", required=True, help="source label shown in the app")
    parser.add_argument("--source-type", default="OFFICIAL_DOWNLOADED")
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()

    if not args.raw.is_file():
        print(f"raw file not found: {args.raw}", file=sys.stderr)
        return 1

    with args.raw.open(newline="", encoding="utf-8-sig") as handle:
        reader = csv.reader(handle)
        try:
            header = next(reader)
        except StopIteration:
            print(f"raw file is empty: {args.raw}", file=sys.stderr)
            return 1

        lowered = [h.strip().lower() for h in header]
        if "source" in lowered:
            print("raw file already has a source column; nothing to add", file=sys.stderr)
            return 1

        rows = list(reader)

    args.out.parent.mkdir(parents=True, exist_ok=True)
    with args.out.open("w", newline="", encoding="utf-8") as handle:
        writer = csv.writer(handle)
        writer.writerow(["source", "source_type"] + header)
        for row in rows:
            if not any(cell.strip() for cell in row):
                continue
            writer.writerow([args.source, args.source_type] + row)

    print(f"{args.out}: {len(rows)} data rows")
    print(f"  source      : {args.source}")
    print(f"  source type : {args.source_type}")
    print(f"  columns     : {len(header) + 2}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
