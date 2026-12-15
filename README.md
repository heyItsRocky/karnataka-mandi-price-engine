# Crop Price Console

A standalone Java console application that reads wholesale mandi price records from
source-specific CSV files (and, optionally, a read-only SQLite database), shows the
latest available record and its history, reports source coverage, and produces a
short-horizon price estimate with per-series validation metrics.

The console build has no build tool: plain `javac` and `java`. The default input is CSV;
the optional SQLite path uses the one bundled JDBC driver in `lib/`.

An optional read-only **web demo** (Overview, Explore series, Districts, About the data)
runs on the same engine and is deployed at
<https://web-production-cc7b9721.up.railway.app>. See [Web demo and deployment](#web-demo-and-deployment)
and `DEPLOYMENT.md`.

**Status: complete and verified on real data.** `data/prepared/` holds a real
data.gov.in (Agmarknet) daily export, and the 257,784-row Karnataka database is kept
locally because it is 69 MB. See [Data status](#data-status) for how to rebuild it.

---

## Requirements

- A JDK (not just a JRE). Java 17 or newer; built and tested on JDK 25.

Already installed on this machine: Temurin JDK 25 in `~/.local/opt/jdk-25`, exposed
through the `~/.local/bin/javac` wrapper. No sudo needed.

```bash
javac -version    # javac 25.0.5.1
java  -version    # openjdk 25
```

## Run

```bash
./run.sh                                  # interactive menu, data/prepared
./run.sh --demo                           # scripted demo, data/prepared
./run.sh --data data/testdata --demo      # run against the synthetic test data
./run.sh --demo --mandi-db agmarknet/karnataka.db   # CSVs + AGMARKNET price database
```

Options:

| Option | Meaning |
|---|---|
| `--data <folder>` | folder of prepared CSV files (default `data/prepared`) |
| `--mandi-db <file>` | AGMARKNET SQLite database to load in addition to the CSV folder |
| `--min-weeks <n>` | weekly observations required before forecasting (default `30`) |
| `--demo` | run a scripted demonstration and exit |
| `--demo-crop <name>` | crop to show in the scripted demonstration |
| `--demo-market <name>` | market to show in the scripted demonstration |
| `--help` | show usage |

The `--mandi-db` form reads `agmarknet/karnataka.db` through
`lib/sqlite-jdbc-3.54.1.0.jar` (added to the classpath by `run.sh`). Without the
flag no jar is loaded. The `agmarknet/` pipeline that builds that database is
documented in `agmarknet/README.md`.

Compile only:

```bash
mkdir -p out
javac -encoding UTF-8 -d out $(find src -name '*.java')
```

### Web demo (optional)

The console stays the primary interface. A read-only web view is included for a
browser demo; it reuses the same `PriceService`, `MarketInsightService`,
`ForecastService` and `MetricsCalculator` classes, so both views show the same
numbers.

```bash
./serve.sh
./serve.sh --mandi-db agmarknet/karnataka.db --port 8080
```

A live instance is deployed at
<https://web-production-cc7b9721.up.railway.app> (Railway free plan; it sleeps
after a few idle minutes, so the first request can take about a minute).

Open <http://localhost:8080>. The API is read-only:

| Endpoint | Returns |
|---|---|
| `/healthz` | `ok` when the server is ready |
| `/api/meta` | dataset snapshot, coverage and counts |
| `/api/series` | forecast-ready series for the picker |
| `/api/history?id=<n>` | daily and weekly history for one series |
| `/api/insight?id=<n>` | latest record, week movement, range, forecast and validation |

The server binds `0.0.0.0:$PORT` (default `8080`) and serves only the files under
`web/`. Chart.js 4.4.7 is vendored locally, so the page needs no CDN.

Container build:

```bash
docker build -t karnataka-mandi-price-engine .
docker run --rm -p 8080:8080 karnataka-mandi-price-engine
```

The image downloads the 69 MB SQLite database from the GitHub Release `data-v1`
and runs the JVM with `-Xmx300m` so it fits a 512 MB host.

## Where the data goes

```text
data/
├── raw/data_gov_in/    original download, never edited
├── prepared/           one prepared CSV per source — this is what the program reads
└── testdata/           synthetic files, clearly labelled, test-only

agmarknet/karnataka.db  257,784-row SQLite dataset (69 MB, gitignored)
```

Files in `data/prepared/` are loaded as source type `OFFICIAL_DOWNLOADED`. That is the
correct label for a file downloaded from an official source, even when that source
publishes a daily feed. `LIVE` would only apply if the program fetched the data itself at
run time, which it does not.

### Prepared CSV format

Required columns — `crop`, `market`, `date`, `min_price`, `max_price`, `modal_price`.
Optional — `source`, `source_type`, `district`, `state`, `variety`, `grade`, `unit`.

Column names are matched through an alias table, so an unedited Agmarknet export loads
without renaming anything:

| Field | Accepted headers |
|---|---|
| crop | `crop`, `Commodity` |
| market | `market`, `Market`, `Mandi` |
| date | `date`, `Arrival_Date`, `Observation Date` |
| min | `min_price`, `Min Price`, `Minimum Price` |
| max | `max_price`, `Max Price`, `Maximum Price` |
| modal | `modal_price`, `Modal Price` |
| unit | `unit`, `Price Unit` |

Header text after an opening bracket is ignored, so `Min Price (Rs./Quintal)` works.
Dates are accepted as `yyyy-MM-dd`, `d/M/yyyy`, `d-M-yyyy`, `yyyy/M/d`, and `d MMM yyyy`.
Parsing is strict: `31/02/2026` is rejected rather than silently rewritten to 28 February.

If a file has no `source` column, the file name becomes the source label. If it has no
`unit` column, `Rs/quintal` is assumed and a warning is printed.

### Rows the loader rejects

A rejected row is reported with its file and line number, never repaired:

- a required field is missing
- the date is invalid or in the future
- a price is non-numeric or not positive
- the minimum price is greater than the maximum
- the modal price falls outside the min/max range
- the unit is not recognised (`Rs/quintal` or `Rs/kg`)

## What the program does

1. Loads every CSV in the data folder and prints an import summary with rejected rows.
2. Lets the user pick a source, crop and market (and variety/grade when more than one
   series exists).
3. **Latest available record** — modal, min and max price, unit, observation date, source,
   source type, and the record's age in calendar days. It is never called "today's price".
4. **Historical prices** — chronological table for that one source series, 20 rows per page
   with `n` / `p` / `q` navigation in interactive mode. Missing dates stay missing.
5. **Source coverage** — first and last actual observation dates, then the gap, overlap or
   adjacent verdict against comparable series from other sources.
6. **Forecast and validation** — the next ISO week after the last observed week, with
   exact Monday–Sunday dates, three methods, and per-series MAE / RMSE / MAPE.
7. **Market insight summary** — one screen for the selected series: the latest observation
   with its age, the average modal price of the latest complete ISO week against the
   preceding complete week (absolute and percentage change, direction), the highest and
   lowest daily modal price of the recent period with their dates, and a summary of the
   forecast and validation results. Missing or non-consecutive weeks are reported as "not
   available" — never filled or treated as zero.
8. **Weekly summary — browse week by week** — a table of every observed ISO week (average
   modal price, days observed, min, max); type a week number to drill into its seven daily
   rows. Days with no observation are shown as `—`. Weeks with no observations are absent
   from the table, not zero-filled.

### Series identity

A series is `source + crop + market + variety + grade + unit`. Every lookup, history,
aggregation, forecast and metric filters to exactly one series. CEDA and data.gov.in (or
Agmarknet) rows are never concatenated, deduplicated across sources, or used to extend one
another's history.

### Forecasting

- Weekly values are the mean of the available daily modal prices in each ISO week
  (Monday–Sunday). Weeks with no observations are absent from the series, not filled.
- The target is the next ISO week after the last observed week, not the current date. If
  that week has fully passed, the output is labelled a historical projection.
- Methods: naive baseline (mandatory), moving average with `k` chosen on training data
  only, and least-squares linear regression against real calendar-week position.
- Fewer than `--min-weeks` weekly observations prints **Insufficient history for forecast**
  and no estimate. Sources are never combined to reach the threshold.

### Validation

Chronological 80/20 split, one week ahead, walk-forward. Only weeks with observations are
test points. Reported per series: MAE, RMSE, MAPE, test-point count, test week range, the
naive baseline MAE, and whether each method beats it. No pooled score across crops,
markets or sources.

## Data status

The repository ships **real, official data**, not synthetic prices:

- `data/raw/data_gov_in/9ef84268-…csv` — the unchanged data.gov.in (Agmarknet) export
  for 06-12-2026.
- `data/prepared/data_gov_in_prices.csv` — the same records prepared for the loader.
- `data/testdata/` — synthetic files used only by the test suite. The app prints a
  warning banner when a source name contains `SYNTHETIC`; these are never presented as
  real results.

The main Karnataka dataset is **not committed** because `agmarknet/karnataka.db` is
69 MB. It contains **257,784 rows** covering **2025-12-06 → 2026-12-06**, with all
**31/31 districts**, 150 markets and 143 commodities; 732/732 date×category fetches
succeeded. Rebuild it with the resume-safe pipeline in `agmarknet/`:

```bash
python3 agmarknet/puller.py     # resume-safe; ~1-1.5 requests/minute
python3 agmarknet/verify.py     # 17-check QA sweep
```

Then point the app at your local copy:

```bash
./run.sh --demo --mandi-db agmarknet/karnataka.db \
  --demo-crop "Alasande Gram" --demo-market "APMC Hubballi"
```

See `agmarknet/README.md` for the schema, views, rate-limit behaviour and the
99.9% cross-check against data.gov.in. The verified demo series is
AGMARKNET / Alasande Gram / APMC Hubballi: 157 daily observations, 50 weekly
observations, walk-forward MAE 848.42 for the moving average vs 1,141.32 for the
naive baseline on 10 test weeks (MAPE 11.62%).

## Capturing evidence

```bash
mkdir -p output/demo_runs
./run.sh --demo | tee output/demo_runs/demo_$(date +%F).txt
```

## Web demo and deployment

The console stays the primary interface. An optional read-only web demo uses the same
engine (`PriceService`, `MarketInsightService`, `ForecastService`, `MetricsCalculator`)
and the same JSON writer:

```bash
./serve.sh --mandi-db agmarknet/karnataka.db --port 8080
# Web demo ready: http://localhost:8080
```

Pages: `/` overview, `/explore.html` (search all 3,904 series), `/districts.html`
(31 districts), `/about.html` (provenance and method). API: `/healthz`, `/api/meta`,
`/api/series` (list or paged search), `/api/history`, `/api/insight`, `/api/districts`,
`/api/commodities`. The frontend is plain HTML/CSS/JS with a vendored Chart.js — no
build step and no CDN.

The image is built by a multi-stage `Dockerfile` (compile → verified 69 MB database
download → JRE runtime) and deployed on Railway with a `/healthz` probe. Deploys are
manual: `npx -y @railway/cli@latest redeploy --from-source --yes`. Full details,
verification steps and rollback: `DEPLOYMENT.md`.

## Layout

```text
src/cropprice/
├── Main.java               entry point and argument handling
├── ConsoleMenu.java        numbered menus and report sections
├── ConsolePrinter.java     headings, key/value lines, aligned tables
├── Csv.java                RFC 4180 reader
├── CsvDataLoader.java      header aliases, date/price/unit validation
├── PriceRecord.java        one observation with provenance
├── SeriesKey.java          series identity
├── PriceService.java       source/crop/market filtering
├── CoverageService.java    gap / overlap / adjacent comparison
├── WeekPoint.java          ISO-week aggregation
├── ForecastService.java    naive, moving average, regression
├── MetricsCalculator.java  chronological walk-forward validation
├── MandiDb.java            optional read-only SQLite loader
├── MarketInsightService.java  insight calculations (latest, weeks, range, summaries)
└── Method.java             forecast method labels

tests/
├── MarketInsightTest.java  framework-free tests for the insight calculations
└── run_tests.sh            compiles the app and tests, runs all scenarios

web/
├── index.html              overview: one series, chart, forecast, dataset card
├── explore.html            searchable list of all 3,904 series
├── districts.html          31 districts and the largest commodities
├── about.html              provenance and forecast method
├── site.js                 shared fetch/format/escape helpers
└── vendor/                 Chart.js (vendored, no CDN at runtime)

src/cropprice/WebMain.java  web entry point (reads PORT)
src/cropprice/WebServer.java HTTP routes and static file handler
src/cropprice/WebData.java  in-memory series index and aggregations
src/cropprice/Json.java     minimal JSON writer
```

Run the tests with:

```bash
./tests/run_tests.sh
```

## Documentation

- `PROJECT_REPORT.md` — verified engineering report and design decisions
- `DEPLOYMENT.md` — Docker image, Railway deploy, verification, rollback, API surface
- `VIVA_TECH.md` — frontend/backend/deployment Q&A for the viva
- `PPT_PROMPT.md` — prompt that generates the slide deck with the verified numbers
- `PRESENTATION.md` — demo runbook, pre-flight checks and failure plan
- `PRESENTATION_SCRIPTS.md` — technical and non-technical speaker scripts
- `agmarknet/README.md` — data pipeline, schema, report views and QA
- `Crop_Price_Engineering_Blueprint_v1.3_Java_Console.md` — original blueprint (DR-001…DR-017)

## Troubleshooting

**`sudo: sorry, you are not allowed to set the following environment variables: TERMINFO`**

The terminal exports `TERMINFO`, and the sudoers policy will not pass it through, so the
command is refused after authentication. Either strip it for that one command:

```fish
env -u TERMINFO sudo pacman -S jdk25-openjdk
```

or clear it for the session first:

```fish
set -e TERMINFO
```

This is not needed for the project: `javac` already resolves from `~/.local/bin`.

**`javac: command not found`**

The wrapper at `~/.local/bin/javac` is missing or not executable. Recreate it, or point
`run.sh` straight at a JDK:

```bash
JAVAC=~/.local/opt/jdk-25/bin/javac JAVA=java ./run.sh --demo
```

## Limitations

- Prices may be old or irregular; the latest record is not necessarily today's price.
- Sources differ in coverage and reporting practice.
- Forecasts use historical price observations only. Weather, policy, arrivals, transport
  and other market drivers are not modelled.
- A forecast is an estimate, not a guarantee or trading recommendation.
- Results apply only to the tested source, crop, market, variety/grade and period.
- Coverage is only compared between series with matching crop, market, variety, grade and
  unit. Anything else reports "not applicable" rather than guessing.
