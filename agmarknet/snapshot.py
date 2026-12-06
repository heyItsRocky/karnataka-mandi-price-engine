#!/usr/bin/env python3
"""
All-India single-day snapshot -> allindia.db (+ summary CSV).

Queries every state x market category (FCM/PMY/SMY) for ONE date through the
same Agmarknet 2.0 report endpoint the Karnataka puller uses, so the data is
directly comparable with karnataka.db. PVT (6) is skipped: it returned zero
rows for every state tested.

Usage:
  python3 snapshot.py                          # default: yesterday, all states
  python3 snapshot.py --date 2026-12-05        # explicit date
  python3 snapshot.py --states 16,31,34        # explicit state ids
  python3 snapshot.py --status                 # DB summary

Resume-safe: fetch_log keyed (date, state_id, category); OK pairs are skipped.
Run this AFTER puller.py - both share the same API rate budget.
"""
import argparse, csv, os, random, sqlite3, sys, time
from datetime import date, timedelta

import puller
from puller import (api, get_captcha, ocr_candidates,
                    log, norm_name, CATEGORIES, ApiError)

HERE = os.path.dirname(os.path.abspath(__file__))
DB_PATH = os.path.join(HERE, "allindia.db")
CATS = ["3", "5", "9"]            # FCM, PMY, SMY - PVT(6) always empty

SCHEMA = """
CREATE TABLE IF NOT EXISTS prices(
  date TEXT NOT NULL, state TEXT, state_id INTEGER, district TEXT, market TEXT,
  market_category TEXT, commodity_group TEXT, commodity TEXT, variety TEXT,
  arrivals REAL, arrival_unit TEXT,
  min_price REAL, max_price REAL, modal_price REAL, price_unit TEXT,
  PRIMARY KEY(date, state_id, market_category, market, commodity, variety)
);
CREATE INDEX IF NOT EXISTS ix_ai_district ON prices(district);
CREATE INDEX IF NOT EXISTS ix_ai_state ON prices(state);
CREATE TABLE IF NOT EXISTS fetch_log(
  date TEXT NOT NULL, state_id INTEGER NOT NULL, category TEXT NOT NULL,
  status TEXT, rows INTEGER, attempts INTEGER, error TEXT, fetched_at TEXT,
  PRIMARY KEY(date, state_id, category)
);
CREATE TABLE IF NOT EXISTS market_map(
  market_id INTEGER PRIMARY KEY, market_name TEXT, district TEXT,
  district_id INTEGER, state_id INTEGER
);
"""


def fetch_report(d, state_id, cat, text, key):
    import urllib.parse
    qs = urllib.parse.urlencode({
        "date": d, "state": state_id, "marketCategoryid": cat,
        "includeExcel": "false", "captcha": text, "captcha_key": key})
    res = api(f"/prices-and-arrivals/commodity-market/daily-report-state-marketwise?{qs}")
    if isinstance(res, dict) and res.get("success"):
        return res
    raise ApiError("captcha", str(res)[:120])


def solve(d, state_id, cat):
    """Like puller.solve_report but with an explicit state id."""
    last = None
    for attempt in range(1, puller.MAX_ATTEMPTS + 1):
        key, img = get_captcha()
        for cand in ocr_candidates(img):
            rate_hits = 0
            while True:
                try:
                    return fetch_report(d, state_id, cat, cand, key), attempt, cand
                except ApiError as e:
                    last = e
                    if e.kind == "rate" and rate_hits < 3:
                        rate_hits += 1
                        slp = random.uniform(45, 70)
                        log(f"  rate-limited, sleeping {slp:.0f}s ({d} s{state_id} {cat})")
                        time.sleep(slp)
                        continue
                    if e.kind == "captcha":
                        break
                    if e.kind == "server":
                        time.sleep(random.uniform(15, 25))
                        break
                    break
        time.sleep(random.uniform(1, 3))
    raise last or ApiError("http", "unknown")


def load_states():
    rows = api("/location/state?page_size=100")
    states = rows.get("states", rows) if isinstance(rows, dict) else rows
    return [(s["id"], s["state_name"]) for s in states]


def load_market_map(cur):
    """Whole-country market -> district map, keyed by state."""
    rows = api("/market-district-state?page_size=10000")
    if not isinstance(rows, list) or len(rows) < 500:
        rows = api("/market-district-state")
    cur.execute("DELETE FROM market_map")
    cur.executemany(
        "INSERT OR REPLACE INTO market_map VALUES (?,?,?,?,?)",
        [(r["market_id"], r["market_name"], r["district_name"],
          r["district_id"], r["state_id"]) for r in rows])
    # (state_id, norm market) -> district
    return {(r["state_id"], norm_name(r["market_name"])): r["district_name"]
            for r in rows}


def parse_rows(report, d, state_id, state_name, cat, mmap):
    cat_name = CATEGORIES.get(cat, cat)
    out = []
    for grp in report.get("commodityGroups") or []:
        gname = grp.get("CommodityGroup")
        for com in grp.get("commodities") or []:
            cname = com.get("commodityName")
            for mkt in com.get("markets") or []:
                center = mkt.get("marketCenter") or ""
                district = mmap.get((state_id, norm_name(center)))
                for r in mkt.get("data") or []:
                    out.append((
                        d, state_name, state_id, district, center, cat_name, gname,
                        cname, r.get("variety"),
                        r.get("arrivals"), r.get("unitOfArrivals"),
                        r.get("minimumPrice"), r.get("maximumPrice"),
                        r.get("modalPrice"), r.get("unitOfPrice"),
                    ))
    return out


def open_db():
    con = sqlite3.connect(DB_PATH, timeout=30)
    con.executescript(SCHEMA)
    con.execute("PRAGMA journal_mode=WAL")
    return con


def status(con):
    cur = con.cursor()
    total = cur.execute("SELECT COUNT(*) FROM prices").fetchone()[0]
    n_states = cur.execute("SELECT COUNT(DISTINCT state) FROM prices").fetchone()[0]
    n_dist = cur.execute("SELECT COUNT(DISTINCT district) FROM prices").fetchone()[0]
    n_mkt = cur.execute("SELECT COUNT(DISTINCT market) FROM prices").fetchone()[0]
    logstat = dict(cur.execute("SELECT status, COUNT(*) FROM fetch_log GROUP BY 1").fetchall())
    dates = cur.execute("SELECT DISTINCT date FROM prices ORDER BY 1").fetchall()
    log(f"allindia: rows={total} states={n_states} districts={n_dist} "
        f"markets={n_mkt} dates={[d[0] for d in dates]} fetch_log={logstat}")
    log("per-state rows:")
    for name, n in cur.execute(
            "SELECT state, COUNT(*) FROM prices GROUP BY 1 ORDER BY 2 DESC"):
        log(f"   {name}: {n}")


def export_summary(con, d):
    """CSV: state x commodity - mean modal price + arrivals, for the report table."""
    out = os.path.join(HERE, f"allindia_summary_{d}.csv")
    cur = con.cursor()
    cur.execute("""
        SELECT state, commodity_group, commodity,
               COUNT(DISTINCT district) AS districts,
               COUNT(DISTINCT market)   AS markets,
               ROUND(AVG(min_price),2), ROUND(AVG(max_price),2),
               ROUND(AVG(modal_price),2), price_unit,
               ROUND(SUM(arrivals),2), MIN(arrival_unit)
          FROM prices
         WHERE date = ? AND price_unit = 'Rs./Quintal'
         GROUP BY state, commodity_group, commodity, price_unit
         ORDER BY state, commodity_group, commodity""", (d,))
    rows = cur.fetchall()
    with open(out, "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["State", "Commodity Group", "Commodity", "Districts", "Markets",
                    "Avg Min Price", "Avg Max Price", "Avg Modal Price", "Price Unit",
                    "Total Arrivals", "Arrival Unit"])
        w.writerows(rows)
    log(f"summary CSV: {len(rows)} rows -> {out}")
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--date", default=(date.today() - timedelta(days=1)).isoformat())
    ap.add_argument("--states", default="", help="comma state ids; default = all")
    ap.add_argument("--cats", default=",".join(CATS))
    ap.add_argument("--status", action="store_true")
    a = ap.parse_args()

    con = open_db()
    if a.status:
        status(con); return

    cur = con.cursor()
    mmap = load_market_map(cur)
    con.commit()
    log(f"market map: {len(mmap)} markets nationwide")

    all_states = load_states()
    want = {int(x) for x in a.states.split(",") if x.strip()} if a.states else None
    states = [(i, n) for i, n in all_states if want is None or i in want]
    cats = [c.strip() for c in a.cats.split(",") if c.strip()]

    done = {(r[0], r[1], r[2]) for r in cur.execute(
        "SELECT date, state_id, category FROM fetch_log WHERE status='OK'")}
    pairs = [(d, sid, c) for d in [a.date] for sid, _ in states for c in cats
             if (d, sid, c) not in done]
    log(f"{len(pairs)} pairs to fetch ({len(states)} states x {len(cats)} cats, "
        f"~{len(pairs)*14//60} min before backoffs)")

    ok = failed = rows_total = 0
    t0 = time.time()
    for i, (d, sid, cat) in enumerate(pairs, 1):
        sname = dict(states)[sid]
        try:
            rep, att, ocr_txt = solve(d, sid, cat)
            rows = parse_rows(rep, d, sid, sname, cat, mmap)
            with con:
                con.executemany(
                    "INSERT OR REPLACE INTO prices VALUES "
                    "(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", rows)
                con.execute(
                    "INSERT OR REPLACE INTO fetch_log VALUES (?,?,?,?,?,?,?,?)",
                    (d, sid, cat, "OK", len(rows), att, None,
                     time.strftime("%Y-%m-%dT%H:%M:%S")))
            ok += 1; rows_total += len(rows)
            log(f"[{i}/{len(pairs)}] {sname} {CATEGORIES[cat]}: {len(rows)} rows, "
                f"{att} captcha(s), ocr={ocr_txt}")
        except Exception as e:
            with con:
                con.execute(
                    "INSERT OR REPLACE INTO fetch_log VALUES (?,?,?,?,?,?,?,?)",
                    (d, sid, cat, "FAILED", 0, 0, str(e)[:200],
                     time.strftime("%Y-%m-%dT%H:%M:%S")))
            failed += 1
            log(f"[{i}/{len(pairs)}] {sname} {CATEGORIES[cat]}: FAILED -> {e}")
            time.sleep(random.uniform(5, 10))
    log(f"done: {ok} ok, {failed} failed, {rows_total} rows, {time.time()-t0:.0f}s")
    export_summary(con, a.date)
    status(con)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        log("interrupted - rerun to resume (fetch_log skips OK pairs)")
        sys.exit(130)
