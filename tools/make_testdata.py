#!/usr/bin/env python3
"""
Generates SYNTHETIC test CSVs for the Crop Price Console.

These numbers are fabricated. They exist only so the program can be built, run and
demonstrated before a real Agmarknet export is available. They are NOT real mandi
prices and must never be presented as such.

Run:  python3 tools/make_testdata.py
Out:  data/testdata/SYNTHETIC_*.csv
"""

import csv
import math
import random
from datetime import date, timedelta
from pathlib import Path

SEED = 20261206
ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "data" / "testdata"

HEADER = [
    "source", "source_type", "crop", "market", "district", "state",
    "variety", "grade", "date", "min_price", "max_price", "modal_price", "unit",
]

CROP = "Tomato"
MARKET = "Azadpur"
DISTRICT = "North West Delhi"
STATE = "Delhi"
VARIETY = "Hybrid"
GRADE = "Grade A"
UNIT = "Rs/quintal"


def round5(value: float) -> int:
    return int(round(value / 5.0) * 5)


def modal_price(day: date, index: int, base: float, amplitude: float, drift: float) -> int:
    seasonal = amplitude * math.sin(2 * math.pi * (day.timetuple().tm_yday - 40) / 365.0)
    trend = drift * index
    noise = random.gauss(0, 90)
    return max(900, round5(base + seasonal + trend + noise))


def write_rows(path: Path, source: str, start: date, end: date, base: float,
               amplitude: float, drift: float, skip_weeks: set, sparse_weeks: dict) -> int:
    rows = []
    index = 0
    day = start
    while day <= end:
        monday = day - timedelta(days=day.weekday())
        if monday in skip_weeks:
            day += timedelta(days=1)
            continue
        if monday in sparse_weeks and day.weekday() not in sparse_weeks[monday]:
            day += timedelta(days=1)
            continue
        # weekends have no wholesale reporting; a few weekdays are missing at random
        if day.weekday() == 6 or random.random() < 0.12:
            day += timedelta(days=1)
            continue

        modal = modal_price(day, index, base, amplitude, drift)
        low = max(5, round5(modal - random.randint(90, 240)))
        high = round5(modal + random.randint(90, 240))
        rows.append([
            source, "OFFICIAL_DOWNLOADED", CROP, MARKET, DISTRICT, STATE,
            VARIETY, GRADE, day.strftime("%d/%m/%Y"), low, high, modal, UNIT,
        ])
        index += 1
        day += timedelta(days=1)

    with path.open("w", newline="", encoding="utf-8") as handle:
        writer = csv.writer(handle)
        writer.writerow(HEADER)
        writer.writerows(rows)
    return len(rows)


def main() -> None:
    random.seed(SEED)
    OUT.mkdir(parents=True, exist_ok=True)

    # Main series: about 43 weeks, one fully missing week and one deliberately sparse week.
    primary = OUT / "SYNTHETIC_agmarknet_tomato_azadpur.csv"
    count = write_rows(
        primary,
        source="Agmarknet (SYNTHETIC)",
        start=date(2026, 2, 2),
        end=date(2026, 11, 27),
        base=1900.0,
        amplitude=520.0,
        drift=0.6,
        skip_weeks={date(2026, 8, 3)},
        sparse_weeks={date(2026, 5, 11): {0, 3}},
    )

    # Second source: a short later slice, so gap reporting and the
    # "insufficient history" path can both be demonstrated.
    secondary = OUT / "SYNTHETIC_ceda_tomato_azadpur.csv"
    count2 = write_rows(
        secondary,
        source="CEDA (SYNTHETIC)",
        start=date(2026, 12, 2),
        end=date(2026, 12, 5),
        base=2450.0,
        amplitude=0.0,
        drift=0.0,
        skip_weeks=set(),
        sparse_weeks={},
    )

    # Rows that must be rejected, one failure per rule.
    invalid = OUT / "SYNTHETIC_invalid_rows.csv"
    bad = [
        ["Agmarknet (SYNTHETIC)", "OFFICIAL_DOWNLOADED", "", MARKET, DISTRICT, STATE, VARIETY, GRADE, "01/09/2026", 1000, 1200, 1100, UNIT],
        ["Agmarknet (SYNTHETIC)", "OFFICIAL_DOWNLOADED", CROP, MARKET, DISTRICT, STATE, VARIETY, GRADE, "31/02/2026", 1000, 1200, 1100, UNIT],
        ["Agmarknet (SYNTHETIC)", "OFFICIAL_DOWNLOADED", CROP, MARKET, DISTRICT, STATE, VARIETY, GRADE, "01/09/2099", 1000, 1200, 1100, UNIT],
        ["Agmarknet (SYNTHETIC)", "OFFICIAL_DOWNLOADED", CROP, MARKET, DISTRICT, STATE, VARIETY, GRADE, "01/09/2026", "abc", 1200, 1100, UNIT],
        ["Agmarknet (SYNTHETIC)", "OFFICIAL_DOWNLOADED", CROP, MARKET, DISTRICT, STATE, VARIETY, GRADE, "01/09/2026", -100, 1200, 1100, UNIT],
        ["Agmarknet (SYNTHETIC)", "OFFICIAL_DOWNLOADED", CROP, MARKET, DISTRICT, STATE, VARIETY, GRADE, "01/09/2026", 1300, 1200, 1250, UNIT],
        ["Agmarknet (SYNTHETIC)", "OFFICIAL_DOWNLOADED", CROP, MARKET, DISTRICT, STATE, VARIETY, GRADE, "01/09/2026", 1000, 1200, 1500, UNIT],
        ["Agmarknet (SYNTHETIC)", "OFFICIAL_DOWNLOADED", CROP, MARKET, DISTRICT, STATE, VARIETY, GRADE, "01/09/2026", 1000, 1200, 1100, "USD/bushel"],
    ]
    with invalid.open("w", newline="", encoding="utf-8") as handle:
        writer = csv.writer(handle)
        writer.writerow(HEADER)
        writer.writerows(bad)

    print(f"{primary.name}: {count} rows")
    print(f"{secondary.name}: {count2} rows")
    print(f"{invalid.name}: {len(bad)} rows (all expected to be rejected)")


if __name__ == "__main__":
    main()
