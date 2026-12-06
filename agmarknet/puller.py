#!/usr/bin/env python3
"""
Agmarknet 2.0 historical price puller -> SQLite (district-wise).

Default: Karnataka (state_id=16), last 12 months, all 4 market categories.

Usage:
  python3 puller.py                              # full default run (resumes automatically)
  python3 puller.py --from 2026-12-03 --to 2026-12-04 --cats 5,9   # small test slice
  python3 puller.py --status                     # show DB summary
  python3 puller.py --retry-failed               # re-attempt FAILED pairs

Each (date, market-category) pair costs one report query behind a captcha:
tesseract OCR solves it; wrong guesses burn only that captcha, never the key's
sibling attempts. Polite pacing (~5-7 s/pair) + backoff on 429/500.
fetch_log makes reruns resume exactly where they stopped.
"""
import argparse, base64, io, json, os, random, re, sqlite3, subprocess, sys, time
import urllib.error, urllib.parse, urllib.request
from datetime import date, timedelta

try:
    from PIL import Image, ImageOps
except ImportError:
    sys.exit("Pillow required: python3 -c 'import PIL' works? else pacman -S python-pillow")

BASE = "https://api.agmarknet.gov.in/v1"
STATE_ID = 16
STATE_NAME = "Karnataka"
CATEGORIES = {"3": "FCM", "5": "PMY", "6": "PVT", "9": "SMY"}   # from /list-market-category
DEFAULT_FROM = date(2026, 12, 6) - timedelta(days=365)
DEFAULT_TO = date(2026, 12, 6)
HDRS = {
    "User-Agent": "Mozilla/5.0 (X11; Linux x86_64) Chrome/131.0",
    "Content-Type": "application/json",
    "Origin": "https://agmarknet.gov.in",
    "Referer": "https://agmarknet.gov.in/",
}
GAP, JITTER = 4.5, 2.5          # min seconds between any two API calls (+0..JITTER)
MAX_ATTEMPTS = 8                # fresh captchas per pair
OCR_WL = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
DB_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "karnataka.db")

_last_call = 0.0

def log(msg):
    print(f"[{time.strftime('%H:%M:%S')}] {msg}", flush=True)

def throttle():
    global _last_call
    wait = GAP + random.uniform(0, JITTER) - (time.time() - _last_call)
    if wait > 0:
        time.sleep(wait)
    _last_call = time.time()

class ApiError(Exception):
    def __init__(self, kind, detail="", status=0):
        super().__init__(f"{kind}: {detail}")
        self.kind, self.detail, self.status = kind, detail, status   # kind: rate|captcha|server|http|net

def api(path, data=None, timeout=45):
    """GET/POST JSON. Raises ApiError classified by status/body."""
    throttle()
    req = urllib.request.Request(
        BASE + path,
        data=json.dumps(data).encode() if data is not None else None,
        headers=HDRS, method="POST" if data is not None else "GET")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            body, ct = r.read(), r.headers.get("Content-Type", "")
            if "json" in ct:
                return json.loads(body)
            return body.decode(errors="replace")
    except urllib.error.HTTPError as e:
        raw = e.read().decode(errors="replace")
        try:
            j = json.loads(raw)
            detail, code = str(j.get("detail", "")), str(j.get("code", ""))
        except Exception:
            detail, code = raw[:200], ""
        if "Too many requests" in detail:
            raise ApiError("rate", detail, e.code)
        if "CAPTCHA" in code and "Too many" not in detail:
            raise ApiError("captcha", detail or code, e.code)
        if e.code == 500:
            raise ApiError("server", "HTTP 500", 500)
        raise ApiError("http", f"HTTP {e.code}: {detail}", e.code)
    except urllib.error.URLError as e:
        raise ApiError("net", str(e.reason))

def get_captcha():
    for i in range(6):
        try:
            d = api("/captcha/generator", {})
            return d["captcha_key"], base64.b64decode(d["captcha_image"])
        except ApiError as e:
            if e.kind == "rate" and i < 5:
                slp = random.uniform(60, 90)
                log(f"  rate-limited on captcha, sleeping {slp:.0f}s")
                time.sleep(slp)
                continue
            if e.kind == "net" and i < 5:
                log(f"  network error, retrying in ~10s ({e.detail})")
                time.sleep(random.uniform(8, 15))
                continue
            raise

def ocr_candidates(img):
    """Two independent tesseract configs; caller tries each against the same key."""
    im = Image.open(io.BytesIO(img)).convert("L")
    outs = []
    variants = [
        (ImageOps.autocontrast(im).resize((im.width * 2, im.height * 2), Image.LANCZOS), 140, "7"),
        (im, None, "8"),
    ]
    for proc, thresh, psm in variants:
        if thresh is not None:
            proc = proc.point(lambda p: 255 if p > thresh else 0)
        proc.save("/tmp/opencode/_ocr.png")
        r = subprocess.run(
            ["tesseract", "/tmp/opencode/_ocr.png", "stdout", "--psm", psm,
             "-c", f"tessedit_char_whitelist={OCR_WL}"],
            capture_output=True, text=True, timeout=30)
        txt = "".join(r.stdout.split())
        if txt and (not outs or txt != outs[0]):
            outs.append(txt)
    return outs or [""]

def fetch_report(d, cat, text, key):
    qs = urllib.parse.urlencode({
        "date": d, "state": STATE_ID, "marketCategoryid": cat,
        "includeExcel": "false", "captcha": text, "captcha_key": key})
    res = api(f"/prices-and-arrivals/commodity-market/daily-report-state-marketwise?{qs}")
    if isinstance(res, dict) and res.get("success"):
        return res
    raise ApiError("captcha", str(res)[:120])

def solve_report(d, cat):
    """Returns (report_dict, attempts, ocr_text) or raises ApiError after MAX_ATTEMPTS."""
    last = None
    for attempt in range(1, MAX_ATTEMPTS + 1):
        key, img = get_captcha()
        for cand in ocr_candidates(img):
            rate_hits = 0
            while True:                      # survive rate-limit windows on same key
                try:
                    return fetch_report(d, cat, cand, key), attempt, cand
                except ApiError as e:
                    last = e
                    if e.kind == "rate" and rate_hits < 3:
                        rate_hits += 1
                        slp = random.uniform(45, 70)
                        log(f"  rate-limited, sleeping {slp:.0f}s (pair {d} {cat})")
                        time.sleep(slp)
                        continue
                    if e.kind == "captcha":
                        break                # wrong OCR -> next candidate
                    if e.kind == "server":
                        time.sleep(random.uniform(15, 25))
                        break                # transient -> fresh captcha
                    break                    # http/net -> fresh captcha
        time.sleep(random.uniform(1, 3))
    raise last or ApiError("http", "unknown")

# ---------- parsing / storage ----------

def norm_name(s):
    return re.sub(r"[^a-z0-9]", "", (s or "").lower())

def load_market_map(cur):
    """Public market -> district map (whole country, filtered to our state)."""
    rows = api("/market-district-state")
    if not isinstance(rows, list) or len(rows) < 500:
        rows = api("/market-district-state?page_size=10000")
    ka = [r for r in rows if r.get("state_id") == STATE_ID]
    cur.execute("DELETE FROM market_map")
    cur.executemany(
        "INSERT OR REPLACE INTO market_map(market_id, market_name, district, district_id)"
        " VALUES (?,?,?,?)",
        [(r["market_id"], r["market_name"], r["district_name"], r["district_id"]) for r in ka])
    return {norm_name(r["market_name"]): r["district_name"] for r in ka}

def parse_rows(report, d, cat, mmap):
    cat_name = CATEGORIES.get(cat, cat)
    out = []
    for grp in report.get("commodityGroups") or []:
        gname = grp.get("CommodityGroup")
        for com in grp.get("commodities") or []:
            cname = com.get("commodityName")
            for mkt in com.get("markets") or []:
                center = mkt.get("marketCenter") or ""
                district = mmap.get(norm_name(center))
                for r in mkt.get("data") or []:
                    out.append((
                        d, STATE_NAME, district, center, cat_name, gname, cname,
                        r.get("variety"),
                        r.get("arrivals"), r.get("unitOfArrivals"),
                        r.get("minimumPrice"), r.get("maximumPrice"), r.get("modalPrice"),
                        r.get("unitOfPrice"),
                    ))
    return out

SCHEMA = """
CREATE TABLE IF NOT EXISTS prices(
  date TEXT NOT NULL, state TEXT, district TEXT, market TEXT,
  market_category TEXT, commodity_group TEXT, commodity TEXT, variety TEXT,
  arrivals REAL, arrival_unit TEXT,
  min_price REAL, max_price REAL, modal_price REAL, price_unit TEXT,
  PRIMARY KEY(date, market_category, market, commodity, variety)
);
CREATE INDEX IF NOT EXISTS ix_district ON prices(district);
CREATE INDEX IF NOT EXISTS ix_commodity ON prices(commodity);
CREATE TABLE IF NOT EXISTS fetch_log(
  date TEXT NOT NULL, category TEXT NOT NULL, status TEXT, rows INTEGER,
  attempts INTEGER, error TEXT, fetched_at TEXT,
  PRIMARY KEY(date, category)
);
CREATE TABLE IF NOT EXISTS market_map(
  market_id INTEGER PRIMARY KEY, market_name TEXT, district TEXT, district_id INTEGER
);
"""

def open_db():
    con = sqlite3.connect(DB_PATH, timeout=30)
    con.executescript(SCHEMA)
    con.execute("PRAGMA journal_mode=WAL")
    return con

def daterange(a, b):
    d = a
    while d <= b:
        yield d.isoformat()
        d += timedelta(days=1)

def run_slice(con, dates, cats, retry_failed=False):
    cur = con.cursor()
    mmap = load_market_map(cur)
    con.commit()
    log(f"market map: {len(mmap)} markets in {STATE_NAME}")
    done = {(r[0], r[1]) for r in cur.execute(
        "SELECT date, category FROM fetch_log WHERE status='OK'")}
    if retry_failed:
        done = {(r[0], r[1]) for r in cur.execute(
            "SELECT date, category FROM fetch_log WHERE status='OK'")}  # keep OK, redo rest
    pairs = [(d, c) for d in dates for c in cats if (d, c) not in done]
    log(f"{len(pairs)} pairs to fetch ({len(dates)} dates x {len(cats)} categories, "
        f"~{len(pairs)*13//60} min before backoffs)")
    ok = failed = rows_total = 0
    t0 = time.time()
    for i, (d, cat) in enumerate(pairs, 1):
        try:
            rep, att, ocr_txt = solve_report(d, cat)
            rows = parse_rows(rep, d, cat, mmap)
            with con:
                con.executemany(
                    "INSERT OR REPLACE INTO prices VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)", rows)
                con.execute(
                    "INSERT OR REPLACE INTO fetch_log VALUES (?,?,?,?,?,?,?)",
                    (d, cat, "OK", len(rows), att, None, time.strftime("%Y-%m-%dT%H:%M:%S")))
            ok += 1; rows_total += len(rows)
            log(f"[{i}/{len(pairs)}] {d} {CATEGORIES[cat]}: {len(rows)} rows, "
                f"{att} captcha(s), ocr={ocr_txt}")
        except Exception as e:
            with con:
                con.execute(
                    "INSERT OR REPLACE INTO fetch_log VALUES (?,?,?,?,?,?,?)",
                    (d, cat, "FAILED", 0, getattr(e, "attempts", 0), str(e)[:200],
                     time.strftime("%Y-%m-%dT%H:%M:%S")))
            failed += 1
            log(f"[{i}/{len(pairs)}] {d} {CATEGORIES[cat]}: FAILED -> {e}")
            time.sleep(random.uniform(5, 10))
    log(f"done: {ok} ok, {failed} failed, {rows_total} rows, {time.time()-t0:.0f}s")
    return failed

def status(con):
    cur = con.cursor()
    total = cur.execute("SELECT COUNT(*) FROM prices").fetchone()[0]
    span = cur.execute("SELECT MIN(date), MAX(date) FROM prices").fetchone()
    logstat = cur.execute(
        "SELECT status, COUNT(*) FROM fetch_log GROUP BY status").fetchall()
    null_d = cur.execute(
        "SELECT COUNT(*) FROM prices WHERE district IS NULL").fetchone()[0]
    uniq_m = cur.execute(
        "SELECT COUNT(DISTINCT market) FROM prices").fetchone()[0]
    uniq_c = cur.execute(
        "SELECT COUNT(DISTINCT commodity) FROM prices").fetchone()[0]
    log(f"rows={total} dates={span[0]}..{span[1]} markets={uniq_m} "
        f"commodities={uniq_c} fetch_log={dict(logstat)}")
    log(f"rows with no district match: {null_d}")
    log("top districts:")
    for name, n in cur.execute(
            "SELECT COALESCE(district,'?'), COUNT(*) FROM prices "
            "GROUP BY 1 ORDER BY 2 DESC LIMIT 12"):
        log(f"   {name}: {n}")

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--from", dest="frm", default=DEFAULT_FROM.isoformat())
    ap.add_argument("--to", dest="to", default=DEFAULT_TO.isoformat())
    ap.add_argument("--cats", default=",".join(CATEGORIES),
                    help="market category ids: 3=FCM,5=PMY,6=PVT,9=SMY")
    ap.add_argument("--status", action="store_true")
    ap.add_argument("--retry-failed", action="store_true")
    ap.add_argument("--asc", action="store_true",
                    help="oldest-first; default is newest-first so the most "
                         "valuable data lands in the DB earliest")
    a = ap.parse_args()

    con = open_db()
    if a.status:
        status(con); return
    cats = [c.strip() for c in a.cats.split(",") if c.strip()]
    bad = [c for c in cats if c not in CATEGORIES]
    if bad:
        sys.exit(f"unknown categories {bad}; valid: {sorted(CATEGORIES)}")
    dates = list(daterange(date.fromisoformat(a.frm), date.fromisoformat(a.to)))
    if not a.asc:
        dates.reverse()
    failed = run_slice(con, dates, cats, retry_failed=a.retry_failed)
    status(con)
    sys.exit(1 if failed else 0)

if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        log("interrupted - rerun the same command to resume (fetch_log skips done pairs)")
        sys.exit(130)
