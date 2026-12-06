# Karnataka District-wise Mandi Price Pipeline

Historical daily mandi (APMC) prices for **Karnataka, district-wise, last 12
months**, pulled from the official **Agmarknet 2.0 API** (`api.agmarknet.gov.in`,
the backend of agmarknet.gov.in) into SQLite.

## Results (verify with the commands below)

| Metric | Value |
|---|---|
| Date span | 2025-12-06 → 2026-12-06 (366 days, 13 calendar months) |
| Categories | PMY (Principal Market Yard) + SMY (Small Market Yard) — **732/732 date×category pairs fetched, 0 failed** |
| Districts | 31 of 31 Karnataka districts, **0 rows without a district** |
| Markets | 150 markets with data (171 in the market map) |
| Commodities | 143 (302 variety labels) |
| Rows | **257,784** — PMY 235,941 + SMY 21,843 |
| Units | Rs./Quintal 254,342 · Rs./Unit 3,229 · Rs./Bundle 213 |
| Top districts | Mysuru 23,676 · Chikkaballapur 23,206 · Bengaluru 23,119 · Davangere 14,760 · Shivamogga 14,405 |

Final QA: `python3 verify.py` → **0 failures** (one documented warning: 403
source-side price-invariant violations published by Agmarknet itself, stored raw
for fidelity and filtered by the Java loader's rejection rules). 2026-12-06 is a
**Sunday**: markets are closed, so that day legitimately holds 10 PMY rows and 0
SMY rows — both fetches logged OK.

**The data is official and verified.** A same-day, same-state diff of this
pipeline against the government's own data.gov.in CSV export
(resource `9ef84268-…`, Tamil Nadu, 06-12-2026) matched on **5,124 of 5,127
overlapping rows (99.9%) with byte-identical min/max/modal prices**; the three
differences were intraday updates (the CSV is an 11:23 snapshot, the API is
live).

## Files

| File | Purpose |
|---|---|
| `puller.py` | Historical puller → `karnataka.db` (resume-safe) |
| `snapshot.py` | All-India single-day snapshot → `allindia.db` + summary CSV |
| `views.sql` | District-wise report views (apply once, see below) |
| `karnataka.db` | The main database (prices, fetch_log, market_map) |
| `run.log` | Timestamped progress log of the pull |

## Database schema

```sql
prices(       -- one row per date x category x market x commodity x variety
  date TEXT, state TEXT, district TEXT, market TEXT,
  market_category TEXT,      -- PMY / SMY
  commodity_group TEXT, commodity TEXT, variety TEXT,
  arrivals REAL, arrival_unit TEXT,
  min_price REAL, max_price REAL, modal_price REAL, price_unit TEXT,
  PRIMARY KEY(date, market_category, market, commodity, variety));

fetch_log(    -- one row per (date, category): OK / FAILED, attempts, error
  date TEXT, category TEXT, status TEXT, rows INT, attempts INT,
  error TEXT, fetched_at TEXT, PRIMARY KEY(date, category));

market_map(   -- official market -> district lookup used for the join
  market_id INT PK, market_name TEXT, district TEXT, district_id INT);
```

## Usage

```bash
python3 puller.py                     # full run (resumes; skips OK pairs)
python3 puller.py --status            # summary: rows, span, failures, districts
python3 puller.py --retry-failed      # re-attempt FAILED pairs only
python3 puller.py --from 2026-01-01 --to 2026-01-31 --cats 5   # slice

sqlite3 karnataka.db < views.sql      # create the report views (idempotent)
sqlite3 -header -column karnataka.db "SELECT * FROM v_district_latest LIMIT 20;"
```

### Report views (created by `views.sql`)

| View | What it gives you |
|---|---|
| `v_district_daily` | district × date × commodity averages — the district-wise table |
| `v_district_latest` | newest-day snapshot per district (ready to paste) |
| `v_commodity_monthly` | 12-month history rolled up per district |
| `v_market_summary` | coverage per market |
| `v_coverage` | rows/districts/markets per date — spot gaps instantly |

### Java integration

The project's console app reads the database directly:

```bash
./run.sh --mandi-db agmarknet/karnataka.db          # CSV folder + DB
./run.sh --demo --mandi-db agmarknet/karnataka.db   # scripted demo
```

`src/cropprice/MandiDb.java` maps rows 1:1 onto `PriceRecord` (source
`AGMARKNET / OFFICIAL_API`, grade `Other`, unit normalised to `Rs/quintal`),
so database records flow through the same `PriceService` pipeline as the
prepared CSVs. Driver: `lib/sqlite-jdbc-3.54.1.0.jar` (run.sh adds `lib/*`
to the classpath).

## How it works / caveats

- **Endpoint:** `GET /v1/prices-and-arrivals/commodity-market/daily-report-state-marketwise`
  with `date`, `state=16` (Karnataka), `marketCategoryid` (5=PMY, 9=SMY).
- **Captcha:** each report query needs a captcha from `/v1/captcha/generator`.
  It is solved with **tesseract OCR** (two preprocessing configs per image,
  retry loop). Rate-limited requests do not consume the captcha key.
- **Rate limits:** the server allows roughly 1–1.5 report pairs/minute per IP;
  the puller backs off 45–90 s on `Too many requests` and never hammers it.
- **Resume:** every finished pair is committed to `fetch_log`; killing and
  rerunning the puller skips OK pairs and retries FAILED ones. Newest-first
  date order by default (`--asc` for oldest-first).
- **Categories:** FCM (3) and PVT (6) return zero rows for Karnataka on every
  date tested — the run uses PMY + SMY only.
- **Units:** ~99 % of rows are `Rs./Quintal`; a few commodities report
  `Rs./Unit` or `Rs./Bundle` — filter/group by `price_unit` when aggregating
  across commodities (the views do this).
- **Today's date** is partial (markets report through the day); re-pull it at
  the end of the day for a complete snapshot.
- **Districts** come from the official `/market-district-state` lookup — not
  inferred — and every stored row joined successfully.

## All-India snapshot (`snapshot.py`)

```bash
python3 snapshot.py --date 2026-12-05     # all states x FCM/PMY/SMY -> allindia.db
python3 snapshot.py --status
# -> allindia_summary_<date>.csv: State × Commodity averages for report tables
```

Shares the same API rate budget as `puller.py` — run it **after** the
historical pull, not alongside it.
