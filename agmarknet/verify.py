#!/usr/bin/env python3
"""End-of-run verification sweep for karnataka.db. Read-only, no API calls.

Checks: pair completeness, date contiguity, district join, price invariants,
per-month coverage, view availability, and prints the final summary numbers
used in the report. Exit code 0 = all hard checks pass.
"""
import sqlite3, sys, os, random
from collections import Counter

DB = os.path.join(os.path.dirname(os.path.abspath(__file__)), "karnataka.db")
DATE_FROM, DATE_TO, PAIRS = "2025-12-06", "2026-12-06", 366
PAIR_IDS = ("5", "9")
CAT_NAMES = {"5": "PMY", "9": "SMY"}

fails, warns = [], []
def check(ok, label, detail=""):
    (fails if not ok else warns if ok == "?" else []).append(f"{label}: {detail}")
    print(f"{'PASS' if ok is True else 'FAIL' if ok is False else 'WARN'}  {label}"
          + (f" — {detail}" if detail else ""))

con = sqlite3.connect(DB)
cur = con.cursor()
print("=== fetch_log completeness ===")
for cat in PAIR_IDS:
    ok = cur.execute(
        "SELECT COUNT(*) FROM fetch_log WHERE status='OK' AND category=?",
        (cat,)).fetchone()[0]
    check(ok == PAIRS, f"category {cat} ({CAT_NAMES[cat]}) pairs OK", f"{ok}/{PAIRS}")
failed = cur.execute(
    "SELECT date, category, substr(error,1,60) FROM fetch_log WHERE status='FAILED'"
).fetchall()
check(not failed, "no FAILED pairs", str(failed) if failed else "")

print("\n=== date contiguity ===")
from datetime import date, timedelta
for cat in PAIR_IDS:
    # a date is covered if it has rows OR an OK fetch that legitimately returned
    # zero rows (e.g. a Sunday when markets are closed)
    covered = {r[0] for r in cur.execute(
        "SELECT date FROM fetch_log WHERE category=? AND status='OK'", (cat,))}
    covered |= {r[0] for r in cur.execute(
        "SELECT DISTINCT date FROM prices WHERE market_category=?",
        (CAT_NAMES[cat],))}
    want, d = [], date.fromisoformat(DATE_FROM)
    while d <= date.fromisoformat(DATE_TO):
        want.append(d.isoformat()); d += timedelta(days=1)
    missing = sorted(set(want) - covered)
    check(not missing, f"category {cat} contiguous {DATE_FROM}..{DATE_TO}",
          f"{len(want) - len(missing)}/{len(want)} dates, missing {missing[:8]}{'...' if len(missing) > 8 else ''}"
          if missing else f"{len(want)} dates")

print("\n=== integrity ===")
n = cur.execute("SELECT COUNT(*) FROM prices").fetchone()[0]
null_d = cur.execute(
    "SELECT COUNT(*) FROM prices WHERE district IS NULL OR district=''").fetchone()[0]
check(null_d == 0, "district join", f"{null_d} unmatched of {n} rows")
bad_state = cur.execute(
    "SELECT COUNT(*) FROM prices WHERE state <> 'Karnataka'").fetchone()[0]
check(bad_state == 0, "state label", f"{bad_state} wrong-state rows")
inv = cur.execute("""
    SELECT COUNT(*) FROM prices
     WHERE min_price <= 0 OR max_price <= 0 OR modal_price <= 0
        OR min_price > max_price OR modal_price < min_price OR modal_price > max_price
""").fetchone()[0]
# Agmarknet itself publishes some rows with modal below min (or min above max);
# they are stored raw for fidelity and filtered by the same rejection rules the
# CSV loader applies (MandiDb), so they surface as the report's "rows rejected".
check("?" if inv else True, "price invariants (0<min<=modal<=max)",
      f"{inv} source-side violations — stored raw, filtered at load")
dup = cur.execute("""
    SELECT COUNT(*) FROM (SELECT date, market_category, market, commodity, variety,
                                 COUNT(*) c FROM prices GROUP BY 1,2,3,4,5 HAVING c > 1)
""").fetchone()[0]
check(dup == 0, "primary key uniqueness", f"{dup} duplicate keys")

print("\n=== coverage ===")
span = cur.execute("SELECT MIN(date), MAX(date) FROM prices").fetchone()
check(span == (DATE_FROM, DATE_TO), "date span", f"{span[0]}..{span[1]}")
months = Counter(r[0][:7] for r in cur.execute("SELECT date FROM prices"))
# a 12-month span (2025-12-06..2026-12-06) crosses 13 calendar month boundaries;
# the requirement is >=12 calendar months covered over >=365 days
span_days = (date.fromisoformat(DATE_TO) - date.fromisoformat(DATE_FROM)).days
check(len(months) >= 12 and span_days >= 365, "12-month span present",
      f"{len(months)} calendar months {sorted(months)[0]}..{sorted(months)[-1]}, {span_days} days")
low = [m for m, c in months.items() if c < 500]
check(not low, "no thin month (<500 rows)", str(low) if low else "")

print("\n=== views ===")
views = {r[0] for r in cur.execute(
    "SELECT name FROM sqlite_master WHERE type='view'")}
need = {"v_district_daily", "v_district_latest", "v_commodity_monthly",
        "v_market_summary", "v_coverage"}
check(need <= views, "report views applied", f"missing {sorted(need - views)}")

print("\n=== final numbers (for the report) ===")
for label, q in [
    ("rows", "SELECT COUNT(*) FROM prices"),
    ("dates", "SELECT COUNT(DISTINCT date) FROM prices"),
    ("districts", "SELECT COUNT(DISTINCT district) FROM prices"),
    ("markets", "SELECT COUNT(DISTINCT market) FROM prices"),
    ("commodities", "SELECT COUNT(DISTINCT commodity) FROM prices"),
    ("varieties", "SELECT COUNT(DISTINCT variety) FROM prices"),
    ("PMY rows", "SELECT COUNT(*) FROM prices WHERE market_category='PMY'"),
    ("SMY rows", "SELECT COUNT(*) FROM prices WHERE market_category='SMY'"),
]:
    print(f"  {label}: {cur.execute(q).fetchone()[0]}")
print("  price units:", cur.execute(
    "SELECT price_unit, COUNT(*) FROM prices GROUP BY 1 ORDER BY 2 DESC").fetchall())
print("  top districts:", cur.execute("""
    SELECT district, COUNT(*) FROM prices GROUP BY 1 ORDER BY 2 DESC LIMIT 5""").fetchall())

# spot-check: a date's stored rows vs fetch_log. The report occasionally contains
# two rows with the same primary key (the table's PK omits commodity_group);
# INSERT OR REPLACE keeps one, so stored can be lower by a dedup count. Stored higher
# than logged would be a real bug. Dates are chosen deterministically so every run
# gives the same result instead of depending on a random sample.
print("\n=== spot check ===")
dates = [r[0] for r in cur.execute("SELECT DISTINCT date FROM prices ORDER BY date")]
indexes = sorted({0, len(dates) // 4, len(dates) // 2,
                  3 * len(dates) // 4, len(dates) - 1})
for d in [dates[i] for i in indexes]:
    actual = cur.execute("SELECT COUNT(*) FROM prices WHERE date=?", (d,)).fetchone()[0]
    logged = cur.execute(
        "SELECT SUM(rows) FROM fetch_log WHERE date=? AND status='OK'", (d,)).fetchone()[0] or 0
    ok = actual <= logged
    check(ok, f"rows consistent with fetch_log for {d}",
          f"prices={actual} fetch_log={logged} (pk-dedup={logged - actual})")

print(f"\n{'ALL CHECKS PASSED' if not fails else 'FAILURES: ' + str(fails)}")
if warns:
    print("warnings:", warns)
sys.exit(1 if fails else 0)
