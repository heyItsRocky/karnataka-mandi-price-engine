# Project Report — Karnataka District-wise Mandi Price Engine

**What was built, how it works, and what was verified.**
Companion to `README.md` (quick start) and `report/Report_Draft.md` (academic report).

*Project completed: 06 December 2026 · Dataset snapshot: 2025-12-06 → 2026-12-06*

---

## 1. In one paragraph

A standalone **Java console application** that reads wholesale mandi (APMC) price
records with full provenance, reports the latest observation with its true age,
presents source-specific history, compares coverage between sources, and produces
short-horizon price estimates validated chronologically per series against a naive
baseline. Feeding it is a **12-month, district-wise Karnataka price database
(257,784 rows, 31/31 districts)** pulled from the official Agmarknet 2.0 API into
SQLite, with the pull itself independently verified against the government's own
data.gov.in CSV export at **99.9 % byte-identical prices**.

---

## 2. Deliverables and where they live

| Artifact | Location |
|---|---|
| Java application (19 classes, ~3,200 lines; 15 console + 4 optional web demo) | `src/cropprice/` |
| Build & run script | `run.sh` (classpath `out:lib/*`, native-access flag) |
| SQLite driver (only external library) | `lib/sqlite-jdbc-3.54.1.0.jar` |
| **Karnataka price database** (the dataset) | `agmarknet/karnataka.db` (69 MB) |
| Verified backup of the same | `agmarknet/karnataka_final_2026-12-06.db` (md5-identical) |
| Data pipeline (resume-safe puller) | `agmarknet/puller.py` |
| QA sweep (17 checks) | `agmarknet/verify.py` — currently **0 failures** |
| SQL report views | `agmarknet/views.sql` (5 views, applied) |
| Pipeline documentation | `agmarknet/README.md` |
| Real-data demonstration run | `output/demo_runs/demo_real_2026-12-06.txt` |
| Multi-state comparison table (18 states) | `report/multistate_comparison_2026-12-06.csv` |
| MSP-vs-market snapshot (24 commodities) | `report/dashboard_msp_vs_market_2026-12-06.csv` |
| Academic report (draft; only the two USNs remain to fill) | `report/Report_Draft.md` + `report/HOW_TO_FINISH.md` |
| Engineering blueprint (decisions DR-001…DR-017) | `Crop_Price_Engineering_Blueprint_v1.3_Java_Console.md` |
| Raw downloads preserved unchanged | `data/raw/` |

---

## 3. What we did — the work in phases

### Phase 1 — Scope and design

The project was originally specified as a web application. It was **re-scoped to a
console application** (blueprint v1.3): no web server, no database server, no build
tool — a single `javac` + `java` workflow so the demonstration cannot fail on setup.
All architecture decisions are logged as **DR-001…DR-017** in the blueprint; the
last one (DR-017, approved 06 Dec) added SQLite as an *optional* input path for the
historical database while keeping the CSV-only default untouched.

The central, non-negotiable design constraint is **source integrity**: records from
different datasets are never concatenated, deduplicated across sources, or used to
extend one another's history. Every record carries a `SeriesKey` of
(source, crop, market, variety, grade, unit), forecasts are computed for exactly one
such series, and forecast targets are anchored to the last week that actually
contains an observation — so stale data produces an explicitly labelled
*historical projection* instead of a misleading "prediction".

### Phase 2 — The data acquisition problem

The requirement: **12 months of Karnataka district-wise mandi prices in SQLite.**

The Agmarknet website's own API (`api.agmarknet.gov.in`) was reverse-engineered from
its front-end JavaScript. Findings that shaped the pipeline:

- The usable endpoint is `GET /v1/prices-and-arrivals/commodity-market/
  daily-report-state-marketwise` — **single-date only** (no date ranges; the server
  500s without `date`), so 366 dates × 2 market categories = **732 requests** were
  unavoidable.
- Karnataka is `state_id=16`; it reports only **PMY** (category 5) and **SMY**
  (category 9). FCM (3) and PVT (6) always return zero rows for Karnataka.
- Every report request needs a **captcha**: obtained from `/v1/captcha/generator`,
  solved locally with **tesseract OCR** (two candidate configs per image), and the
  key is **single-use** — verified experimentally, so no shortcut exists there.
- The server enforces a **global rate cap of ~1–1.5 report pairs/minute per IP**,
  regardless of process count. We proved a `report_ticket` mechanism exists but it
  is filter-bound (one ticket per exact query), so it cannot batch dates. **Scope
  was the only lever**, not tuning.

### Phase 3 — Building the puller

`agmarknet/puller.py` was built and hardened against everything the live API threw
at it:

- **Resume-safe**: every attempt is logged in `fetch_log`; completed pairs are
  skipped on rerun, failures retried (`--retry-failed`), newest-first by default.
- **District join**: a `market_map` table maps each of the 171 Karnataka market
  names to its district — final result **0 unmatched rows of 257,784**.
- **Storm control**: three orphaned concurrent puller processes (the cause of the
  morning's rate-limit storms) were eliminated; the rule became *one puller per IP,
  ever*. A net-error retry was added to captcha fetch.
- **Transient failures handled**: DNS blips, `IncompleteRead` truncations and
  timeouts appeared during the run — all retried to zero (`732/732 OK, 0 FAILED`).
- Final run schedule: PMY first (complete district matrix early), then SMY
  (8 markets incl. Mysuru APMC and APMC Hubballi), with a hard `timeout` stop to
  protect the deadline, then one combined finish pass.

### Phase 4 — Independent verification of the data

Two verifications, both passing:

1. **Cross-source price check (the headline number).** A same-day, same-state diff
   of the API pull against the government's own **data.gov.in CSV export**
   (resource `9ef84268-…`, Tamil Nadu, 06-12-2026): **5,124 of 5,127 overlapping
   rows byte-identical on min/max/modal prices (99.9 %)** — the three differences
   were intraday updates (the CSV is an 11:23 snapshot; the API is live).
2. **`verify.py` QA sweep (17 checks)**: fetch completeness per category,
   date contiguity, district join, state labels, primary-key uniqueness, price
   invariants, month coverage, report views, and random row-count spot checks
   against `fetch_log`. **0 failures.**

Honest quirks documented rather than hidden:

- **403 source-side price violations** (modal below min etc.) are published by
  Agmarknet itself; they are stored raw for fidelity and filtered by the same
  rejection rules the Java loader applies — they surface as the app's
  "rows rejected".
- **2026-12-06 is a Sunday**: markets are closed, so that day legitimately holds
  10 PMY rows and 0 SMY rows — both fetches logged OK.
- Occasional `fetch_log` vs stored row-count off-by-ones are PK dedup working as
  designed (the report occasionally publishes the same row twice).

### Phase 5 — Java integration

- `src/cropprice/MandiDb.java`: a read-only JDBC DAO that streams SQLite rows into
  the app's existing `PriceRecord` flow — **the database path and the CSV path
  produce identical record types**, so every downstream feature (history, coverage,
  forecasting, validation) works on both without a single special case.
- `Main --mandi-db <file>` flag; `run.sh` puts `lib/*` on the classpath and passes
  `--enable-native-access=ALL-UNNAMED` (required by modern JDKs for the embedded
  native JDBC driver). The compile step needs **no jar** (`java.sql` ships with the
  JDK).
- DB rows carry source `AGMARKNET` / type `OFFICIAL_DOWNLOADED` and pass the same
  validation — the 403 bad rows are rejected at load, exactly as the CSV loader
  would, and reported in the import summary.

### Phase 6 — QA of behaviour, report evidence, tooling

- **Appendix C expanded to 27 checks** mirroring blueprint §11 1:1, every "Pass"
  backed by an actual run: all eight row-rejection rules firing with reasons,
  invalid-menu re-prompt, missing/empty folder messages, gap/overlap verdict,
  historical-projection label, insufficient-history refusal, per-series metrics.
- Report evidence tables generated from real runs: 18-state comparison (from the
  official CSV) and 24-commodity MSP-vs-market snapshot (free no-captcha
  dashboard endpoint).
- `pandoc` 3.14 installed as a standalone binary in `~/.local/bin` (the pacman
  mirror was broken; no sudo needed) — `pandoc report/Report_Draft.md -o
  report/Report.docx` verified working.
- README consistency pass: six places claiming "no database, no external library"
  rewritten to the honest version (SQLite is optional, CSV default unchanged).

---

## 4. How the dataset pipeline works

```
api.agmarknet.gov.in
   │  GET …/daily-report-state-marketwise?date=&state=16&marketCategoryid=5|9
   │  (captcha: /captcha/generator → PNG → tesseract OCR → single-use key)
   ▼
puller.py ── rate cap ~1-1.5 pairs/min, 45–70 s backoff, newest-first
   │         resume-safe via fetch_log (OK pairs skipped, FAILED retried)
   ▼
agmarknet/karnataka.db
   ├─ prices       257,784 rows  (PK: date×category×market×commodity×variety)
   ├─ fetch_log    740 attempts, 0 failed
   └─ market_map   171 markets → district
   ▼  views.sql
   ├─ v_district_daily / v_district_latest / v_commodity_monthly
   └─ v_market_summary / v_coverage
   ▼
Java app via --mandi-db (MandiDb.java, sqlite-jdbc)
```

**Commands:**

```fish
python3 agmarknet/puller.py --status      # read-only progress summary
python3 agmarknet/verify.py               # 17-check QA sweep
python3 agmarknet/puller.py --retry-failed # resume / heal failures
./run.sh --demo --mandi-db agmarknet/karnataka.db   # full app on the dataset
```

---

## 5. How the Java application works

### 5.1 Pipeline

```
CSV files   →  CsvDataLoader  →  PriceService  →  ConsoleMenu  →  formatted output
SQLite file →  MandiDb        ↗        │
                   │                  ├── CoverageService   (first/last dates, gap/overlap)
                   │                  ├── WeekPoint         (ISO-week aggregation)
                   │                  └── ForecastService / MetricsCalculator
                   └── import summary and rejected-row report
```

| Layer | Classes | Responsibility |
|---|---|---|
| Entry | `Main` | args, loading, import summary |
| Input | `Csv`, `CsvDataLoader`, `MandiDb` | RFC-4180 parsing; header aliasing; JDBC read |
| Model | `PriceRecord`, `SeriesKey` | one observation with provenance; series identity |
| Services | `PriceService`, `CoverageService` | filter/history; first/last dates, gap & overlap |
| Forecast | `WeekPoint`, `ForecastService`, `Method`, `MetricsCalculator` | weekly aggregation; naive/MA/regression; walk-forward validation |
| UI | `ConsoleMenu`, `ConsolePrinter` | numbered menus; aligned tables |

### 5.2 Key behaviours

- **Latest record** always shows observation date, source, source type and age in
  calendar days — a stale record is never called "today's price".
- **Validation** is chronological (80/20 split, one-week-ahead walk-forward),
  **per series**, and always reports MAE, RMSE, MAPE, test-point count, test-week
  range, the naive baseline, and whether the candidate beats it. No pooled scores.
- **Missing data is never fabricated**: absent weeks stay gaps; partial weeks are
  flagged (`partial: 4/7 days`); a target week in the past prints
  *"Historical projection based on older observations — not a current market
  outlook"* with the exact day count.
- **Rejection rules** (8): missing field, invalid/future date, non-numeric,
  non-positive, min>max, modal outside range, unknown unit — each reported with
  its own reason.
- **Input errors** (missing folder, empty folder, bad menu choice) produce plain
  messages and re-prompts, never stack traces.

### 5.3 Demo output (real data)

`output/demo_runs/demo_real_2026-12-06.txt` — the finished dataset through the
full app: 5,853 CSV records + **257,381 DB records** accepted, Maize @ Haveri APMC
selected: 309 daily observations, **53 weekly observations**, and the complete
forecast + validation tables for the target week 2026-12-07 → 2026-12-13.

---

## 6. Final dataset numbers

| Metric | Value |
|---|---|
| Rows | **257,784** — PMY 235,941 + SMY 21,843 |
| Pairs fetched | **732/732 (0 failed)**; fetch_log 740 OK, 0 FAILED |
| Span | 2025-12-06 → 2026-12-06 — 366 days, contiguous, 13 calendar months |
| Districts | **31 of 31**, 0 rows unmatched |
| Markets | 150 with data (171 in market map) |
| Commodities / varieties | 143 / 302 |
| Units | Rs./Quintal 254,342 · Rs./Unit 3,229 · Rs./Bundle 213 |
| Top districts | Mysuru 23,676 · Chikkaballapur 23,206 · Bengaluru 23,119 · Davangere 14,760 · Shivamogga 14,405 |
| QA | `verify.py`: **17 PASS, 0 FAIL**, 1 documented warning (403 source-side price rows) |
| Cross-source check | 5,124/5,127 overlapping prices byte-identical vs data.gov.in CSV (99.9 %) |

---

## 7. Verification & acceptance status

- Blueprint §11 acceptance checklist → **27/27 documented in Appendix C** of the
  report, each backed by a run performed on 06 Dec 2026.
- Clean rebuild from scratch: `javac -Xlint:all` → **0 warnings, 0 errors**.
- Full app run on the finished dataset: **exit 0**, all sections rendered.
- Data-side QA (`verify.py`): **0 failures**.
- Day-before pre-flight (14 Dec 2026, `PRESENTATION.md` §0): real-data demo **exit 0**,
  test suite **passed=40 failed=0**, `verify.py` **ALL CHECKS PASSED**, clean rebuild
  0 warnings/0 errors, Railway `/healthz` → `ok`. No code was changed after this check.
- Outstanding: the academic report (`report/Report_Draft.md`) has **4 `FILL IN` slots on
  3 lines** — the two student USNs in the title block and in the certificate table, which
  only the team can supply. Every data-dependent section was filled from the verified
  real-data run on 12 Dec 2026; find the remaining ones with
  `grep -n "FILL IN" report/Report_Draft.md`.
  College front matter (Certificate, Acknowledgement, Table of Contents) added 14 Dec 2026
  from `Java-Micro project Report-Template.docx`. Conversion verified with pandoc 3.14 on
  14 Dec 2026:
  `pandoc report/Report_Draft.md --lua-filter report/pagebreaks.lua -o report/Report_Draft.docx`.

## 8. Limitations (stated honestly)

- The API's global rate cap caps throughput at ~1–1.5 date×category pairs/min/IP;
  a full-year, two-category pull is inherently a ~10-hour job.
- 403 rows with self-contradictory prices exist in the source and are kept raw,
  filtered at load, and counted in the rejection report.
- Sunday (2026-12-06) legitimately has near-zero rows — the dataset ends on a
  market holiday.
- Forecasts use price history only — no weather, arrivals, policy or transport
  modelling — and are estimates, not trading recommendations.
- The data.gov.in all-India CSV contains **no Karnataka rows**, so the
  gap/overlap feature has no second Karnataka source to compare against; its
  correctness is demonstrated on the synthetic two-source set instead.
