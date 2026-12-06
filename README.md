# Crop Price Console

A standalone Java console application that reads wholesale mandi price records from
source-specific CSV files, shows the latest available record and its history, reports
source coverage, and produces a short-horizon price estimate with per-series validation
metrics.

This is the v1.3 build direction: no website, no web server, no database, no external
libraries. Plain `javac` and `java`.

**Status: the program is complete and working, but every price currently in the repository
is synthetic test data.** See [Data status](#data-status) before demonstrating or
submitting.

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

## Where the data goes

```text
data/
├── raw/agmarknet/      original downloads, never edited
├── prepared/           one prepared CSV per source — this is what the program reads
└── testdata/           synthetic files, clearly labelled, never submitted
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

**All CSVs in this repository are synthetic.** They were generated by
`tools/make_testdata.py` to exercise the code, and the program prints a large warning
banner whenever it loads them. They are not mandi prices.

To make this submission real:

1. Go to <https://agmarknet.gov.in> → Prices & Arrivals → daily price report.
2. Pick **one** commodity and **one** market with good coverage.
3. Request a date range of up to one year (the site's own limit), solve the captcha, and
   download the CSV.
4. Save it unchanged in `data/raw/agmarknet/`.
5. Copy it to `data/prepared/` (renaming columns is optional — the alias table handles the
   Agmarknet headers) and add a `source` column or rely on the file name.
6. Run `./run.sh --demo` and confirm the banner is gone.

One well-covered crop-market series satisfies the whole MVP. A second source is only worth
adding if you actually have a verified file for it.

## Capturing evidence

```bash
mkdir -p output/demo_runs
./run.sh --demo | tee output/demo_runs/demo_$(date +%F).txt
```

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
├── MarketInsightService.java  insight calculations (latest, weeks, range, summaries)
└── Method.java             forecast method labels

tests/
├── MarketInsightTest.java  framework-free tests for the insight calculations
└── run_tests.sh            compiles the app and tests, runs all scenarios
```

Run the tests with:

```bash
./tests/run_tests.sh
```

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
