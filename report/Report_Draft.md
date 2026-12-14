# Crop Price Detection and Prediction System

### A Standalone Java Console Application for Wholesale Mandi Price Lookup and Short-Horizon Forecasting

---

| | |
|---|---|
| **Course** | Object Oriented Programming with Java Lab (1BICL307B) |
| **Institution** | Bangalore Institute of Technology, Bengaluru |
| **Department** | Computer Science & Engineering (IoT and Cybersecurity including Blockchain Technology) |
| **Team** | Rakshith **[FILL IN: USN]**, Vaishnavi S **[FILL IN: USN]** |
| **Guide** | Prof. C T Praveen Chandra, Assistant Professor, Dept. of CSE (ICB) |
| **Academic year** | 2026–27 |
| **Submission date** | 15 December 2026 |

---

## Certificate

This is to certify that the Micro Project entitled **"Crop Price Detection and Prediction
System"**, submitted in partial fulfillment of the requirements of the **Object Oriented
Programming with Java Lab (1BICL307B)**, is a bona fide work carried out by the following
Third Semester students of the Department of Computer Science and Engineering (IoT and
Cybersecurity including Blockchain Technology), Bangalore Institute of Technology,
Bengaluru, during the academic year 2026–27.

| **Name of Student** | **USN** |
|---|---|
| Rakshith | **[FILL IN: USN]** |
| Vaishnavi S | **[FILL IN: USN]** |

The work presented in this report is submitted in partial fulfillment of the requirements
of the prescribed curriculum.

| | |
|---|---|
| **Guide** | **HOD** |
| Prof. C T Praveen Chandra | Dr. Shivakumar B R |
| Assistant Professor | HOD & Professor |
| Dept. of CSE (ICB) | Dept. of CSE (ICB) |
| BIT, Bengaluru-04 | BIT, Bengaluru-04 |

---

## Acknowledgement

We express our sincere gratitude to our faculty member, **C T Praveen Chandra**,
Assistant Professor, Department of CSE (ICB), for her valuable guidance, continuous
support and insightful suggestions throughout the development and completion of this
micro project. Her encouragement and expert guidance helped us understand the concepts
of object-oriented programming using Java and successfully implement them in our project.

We would also like to thank **Dr. Shivakumar B R**, Professor and Head, Department of
CSE (ICB), for constant encouragement and support. We are grateful to our institution
for providing the necessary resources, infrastructure and academic environment that
enabled us to successfully complete this project.

Finally, we extend our heartfelt appreciation to all team members for their cooperation,
dedication and active participation. The collective effort, effective coordination and
shared commitment of each member played a crucial role in the successful completion of
this micro project.

---

## Table of Contents

- Abstract
- 1. Introduction
  - 1.1 Background
  - 1.2 Problem statement
  - 1.3 Objectives
  - 1.4 Scope
- 2. Data Sources and Integrity
  - 2.1 Source selection
  - 2.2 Provenance
  - 2.3 Source separation
  - 2.4 Prepared CSV format
- 3. Methodology
  - 3.1 Series identity
  - 3.2 Weekly aggregation
  - 3.3 Forecast methods
  - 3.4 Forecast target
  - 3.5 Validation design
  - 3.6 Metrics
- 4. System Design
  - 4.1 Architecture
  - 4.2 Class responsibilities
  - 4.3 Input validation
  - 4.4 Optional web demo
- 5. Implementation
  - 5.1 Technology
  - 5.2 Output formatting
  - 5.3 Error handling
- 6. Results
  - 6.1 Dataset
  - 6.2 Latest available record
  - 6.3 Historical series
  - 6.4 Source coverage
  - 6.5 Forecast and validation
  - 6.6 Verification of program behaviour
- 7. Discussion
- 8. Limitations
- 9. Conclusion and Future Work
- 10. References
- Appendix A — Building and running
- Appendix B — Prepared CSV columns
- Appendix C — Acceptance checklist

---

## Abstract

Wholesale agricultural prices in India are published through mandi market reporting
systems, but the published data is scattered across sources, irregular in coverage, and
easy to misread. A record downloaded today may describe a price observed weeks ago. This
project implements a standalone Java console application that reads wholesale mandi price
records from source-specific CSV files and, optionally, from the project's SQLite price
database, lets a user select a data source, crop and market,
and reports the latest available observation together with its exact observation date,
source identity and age in calendar days. The application additionally presents the
historical series, compares the date coverage of comparable sources, and produces a
short-horizon price estimate using a naive baseline, a moving average and a linear
regression, each validated chronologically per series.

The core system deliberately avoids a web interface, a database server and any build tool.
It runs from the command line on a standard JDK; its only external library is the embedded
SQLite JDBC driver used to read the project's historical price database, and that driver
is needed only when the optional database input is requested. An optional read-only web
view, added after the console MVP, serves the same analysis over HTTP for demonstration;
it does not replace the console or perform independent calculations. Its central design constraint is source
integrity: records from different datasets are never concatenated, deduplicated across
sources, or used to extend one another's history, and every forecast and accuracy metric
is computed for exactly one series identified by source, crop, market, variety, grade and
unit. Forecast targets are anchored to the last week that actually contains an
observation rather than to the current date, so an old dataset produces an explicitly
historical projection instead of a misleading "prediction".

**Keywords:** mandi prices, Agmarknet, price forecasting, time-series validation, Java,
console application, data provenance.

---

## 1. Introduction

### 1.1 Background

Agricultural produce in India is traded largely through regulated wholesale markets known
as mandis. Each mandi reports, for each commodity arriving on a given day, a minimum, a
maximum and a modal price. The modal price — the rate at which the largest volume is
traded — is the figure most commonly quoted as "the price" for that market and day.

These records are collected and published by the Directorate of Marketing and Inspection
through the Agmarknet portal, and are also mirrored by open-data platforms. The
information is genuinely useful to farmers deciding when to transport a crop, to traders
comparing markets, and to students studying price behaviour. In practice, however, using
it is harder than it should be: the data arrives as bulk CSV or HTML exports, coverage
varies by market and commodity, reporting is not daily for every mandi, and the date on
which a file was downloaded is easily confused with the date on which the price was
observed.

### 1.2 Problem statement

A user who wants to know the price of a crop in a particular mandi needs to answer three
questions that a raw spreadsheet does not answer directly:

1. What is the **most recent** recorded price, and **how old** is it?
2. What does the **history** look like, and are there missing periods?
3. What is a **defensible short-term estimate**, and how accurate has that method actually
   been on this specific series?

Existing spreadsheet workflows answer the first question only by accident, and answer the
third not at all. A purpose-built tool can answer all three while being explicit about
what it does not know.

### 1.3 Objectives

The project set out to:

1. Read price observations from locally stored, source-specific CSV files, and optionally
   from the project's SQLite price database.
2. Let a user select a source, crop and market through a numbered terminal menu.
3. Report the latest available record with its observation date, source, source type and
   age, without ever describing a stale record as "today's price".
4. Present the historical series as a chronological table for one source series only.
5. Report the actual first and last observation dates of each source series, and the gap,
   overlap or adjacency between comparable series.
6. Produce a short-horizon forecast from a single selected source series, anchored to the
   next ISO week after the last observed week.
7. Report validation metrics separately for each crop–market–source series, never pooled.

### 1.4 Scope

**In scope:** a standalone Java console application; local CSV input, plus optional input
from the project's own SQLite price database; in-memory processing;
formatted text output; three forecast methods; per-series chronological validation.

**Out of scope for the core deliverable:** a full website or browser application; REST
APIs as a product feature; Spring Boot or Javalin; login, admin panels, multi-user hosting
or cloud database services; a relational database server for the first version; a mobile
application; deep learning or ARIMA; and any unverified third-party live API dependency.

The project was originally specified as a web application. It was re-scoped to a console
application, and the console is the primary implementation described in this report. A
thin read-only web demo was later added as an optional presentation aid (§4.4), reusing the
same analysis classes without changing the console workflow.

---

## 2. Data Sources and Integrity

### 2.1 Source selection

Two candidate sources were identified:

| Source | Intended role | Verification status |
|---|---|---|
| Agmarknet (Directorate of Marketing and Inspection) | Primary historical and current mandi price records | **Verified and used.** 12 months of daily market-wise price reports (06 Dec 2025 – 06 Dec 2026) for Karnataka, pulled on 06 Dec 2026 from the portal's official Agmarknet 2.0 API (`api.agmarknet.gov.in`, the backend of agmarknet.gov.in) by the project's puller script into `agmarknet/karnataka.db`. The endpoint is captcha-protected; the captcha is solved by OCR. Every stored row joined to the official market→district lookup, with zero unmatched rows. |
| data.gov.in mandi dataset | Independent second source for newer records | **Resource verified.** data.gov.in resource `9ef84268-d588-465a-a308-a864a43d0070` (mandi price data), downloaded 06 Dec 2026: one all-India snapshot for 06/12/2026 — 5,853 rows, 18 states, 157 districts, 348 markets, 131 commodities. Preserved unchanged in `data/raw/data_gov_in/`. Coverage is a single day and the file contains no Karnataka rows, so it serves as an independent same-day cross-source check, not as history. |

A file downloaded from an official source is labelled `OFFICIAL_DOWNLOADED`, even when
that source publishes a daily feed. The label `LIVE` is reserved for data the application
retrieves itself at run time, which this version does not do.

> **Actually used:** both sources above — the Agmarknet API history as the primary
> series source, and the data.gov.in single-day CSV as an independent second source
> (cross-checked in §6.4). **Investigated but unavailable:** the CEDA Agmarknet mirror
> — no file could be obtained, so it was not verified and is not used; and the
> data.gov.in programmatic API route, which returned HTTP 403 ("Key not authorised")
> for this resource without a registered data.gov.in key, so the CSV was obtained
> through the data.gov.in web download instead. The application itself never fetches
> data at run time: both sources are files on disk (the Agmarknet history fetched
> offline by the project's puller script), so neither is labelled `LIVE`.

### 2.2 Provenance

For each source file the project records the source name and type, the original file name
and reference, the retrieval date, the first and last actual observation dates, the row
count, and any licence or citation note. The observation date is taken from the record
itself and is never inferred from the file name or the download date.

### 2.3 Source separation

This is the central integrity constraint of the system, and it is enforced in code rather
than by convention:

1. Each source is a separate dataset and a separate series.
2. Rows from two sources are never silently concatenated into one continuous series.
3. The end of one source is never filled with the beginning of another to lengthen
   history.
4. Records are not deduplicated across sources. A matching crop, market, date and price
   from two sources remain two records with separate provenance.
5. Every record retains its source identity through loading, filtering, aggregation,
   forecasting and validation.
6. Forecasting and validation use exactly one selected source series.

The practical consequence is that the system may report "insufficient history" for a
series that would look long enough if sources were merged. That outcome is correct and is
reported rather than worked around.

### 2.4 Prepared CSV format

Each source is stored as one prepared CSV. Required columns are `crop`, `market`, `date`,
`min_price`, `max_price` and `modal_price`; optional columns are `source`, `source_type`,
`district`, `state`, `variety`, `grade` and `unit`.

Column names are resolved through an alias table, so an unedited Agmarknet export loads
without renaming. Header text following an opening bracket is ignored, which allows forms
such as `Min Price (Rs./Quintal)`. Dates are accepted in several layouts and are parsed
strictly.

The project's historical Agmarknet pull is stored in a SQLite file
(`agmarknet/karnataka.db`) rather than a CSV; its rows carry the same provenance fields,
are labelled source `AGMARKNET` / type `OFFICIAL_DOWNLOADED`, and pass the same row
validation rules when loaded through the optional `--mandi-db` flag.

---

## 3. Methodology

### 3.1 Series identity

A series is uniquely identified by the tuple

```
source + crop + market + variety + grade + unit
```

Every lookup, history listing, aggregation, forecast and metric filters to exactly one
tuple. Comparison is case-insensitive and whitespace-insensitive. No operation borrows
records from another source, crop, market, variety, grade or unit.

### 3.2 Weekly aggregation

Daily modal prices are aggregated into ISO calendar weeks, Monday to Sunday, by taking the
arithmetic mean of the available daily observations in each week:

```
weekly value = (1 / d) * Σ modal_price_i    for the d days observed in that week
```

Weeks with no observations are **absent** from the series. They are not interpolated,
forward-filled, or compressed into adjacent time steps, and the calendar position of each
week is preserved so that trend calculations reflect real elapsed time. A week with fewer
than seven observed days is retained but flagged as partial in the output.

### 3.3 Forecast methods

Three methods are implemented, in increasing order of complexity.

**Naive baseline.** The next value equals the last observed weekly value:

```
ŷ(t+1) = y(t)
```

This is mandatory as a comparison point. Any method that cannot beat it on a given series
is not adding value on that series.

**Moving average.** The next value is the mean of the last *k* observed weekly values:

```
ŷ(t+1) = (1/k) * Σ y(t-i)    for i = 0 .. k-1
```

The window *k* is selected from the training portion only, by walk-forward mean absolute
error over *k* = 2..8, with ties resolved toward the smaller window.

**Linear regression.** A least-squares line is fitted to price against real calendar-week
index, where the index is the number of weeks elapsed since the first observation:

```
y = a + b·x        x = weeks since first observed week
ŷ(t+1) = a + b·(x_last + 1)
```

Using true elapsed weeks rather than a compressed counter is what preserves missing weeks
as genuine time gaps.

### 3.4 Forecast target

The last observed period is the latest ISO week in the series containing at least one
valid observation. The default target is the **next ISO week immediately after** that
week, and the exact Monday and Sunday dates are printed.

The target is therefore anchored to the data, not to the run date. If the target week has
already passed when the program runs, the result is labelled a historical projection
rather than a current outlook. A target week that contains the run date is described as a
current-week projection. This distinction prevents an old downloaded dataset from being
presented as a live forecast.

### 3.5 Validation design

Validation is chronological, never a random split. The earliest 80% of observed weeks form
the training portion and the latest 20% form the test portion. Test points are evaluated
one week ahead in walk-forward order, and at each test point the prediction uses only
information available before that point.

Only weeks that actually contain an observation become test points. Missing calendar weeks
are not invented as test cases. If a series yields too few evaluable test points, the
output states that there is not enough validation data instead of borrowing a result from
another series.

### 3.6 Metrics

For each series and each method:

```
MAE  = (1/n) * Σ |y_i - ŷ_i|
RMSE = sqrt( (1/n) * Σ (y_i - ŷ_i)^2 )
MAPE = (100/n) * Σ |(y_i - ŷ_i) / y_i|
```

MAE and RMSE are expressed in the price unit. MAPE is a percentage and is unstable when
actual values are close to zero, which is noted in the output. Alongside these, the system
reports the test-point count, the test week range, the naive baseline MAE, and whether the
candidate method beats that baseline.

No pooled or averaged score is reported across different crops, markets or sources.

---

## 4. System Design

### 4.1 Architecture

The application is a single-process pipeline with no persistence layer of its own — it
reads inputs and writes nothing:

```
CSV files   →  CsvDataLoader  →  PriceService  →  ConsoleMenu  →  formatted output
SQLite file →  MandiDb        ↗        │
                   │                  ├── CoverageService
                   │                  ├── WeekPoint (weekly aggregation)
                   │                  └── ForecastService / MetricsCalculator
                   └── import summary and rejected-row report
```

Both inputs produce the same `PriceRecord` stream; rows read through `MandiDb` are
checked against exactly the same price invariants as rows read through `CsvDataLoader`,
and each record keeps the source identity of the input it came from.

### 4.2 Class responsibilities

| Class | Responsibility |
|---|---|
| `Main` | Argument handling, loading, import summary, start-up |
| `PriceRecord` | One observation with full provenance |
| `SeriesKey` | Series identity and comparison |
| `Csv` | RFC 4180 CSV parsing |
| `CsvDataLoader` | Header aliasing, validation, rejection reporting |
| `MandiDb` | Read-only SQLite input for the AGMARKNET price database (`--mandi-db`) |
| `PriceService` | Filtering by source, crop, market; latest and history |
| `CoverageService` | First/last observation dates; gap, overlap, adjacency |
| `WeekPoint` | ISO-week aggregation |
| `ForecastService` | Naive, moving average and regression prediction |
| `MetricsCalculator` | Chronological walk-forward validation |
| `Method` | Forecast method labels |
| `ConsolePrinter` | Headings, key/value blocks, aligned tables |
| `ConsoleMenu` | Numbered menus and report sections |
| `Json`, `WebData`, `WebServer`, `WebMain` | Optional read-only web demo: JSON output, series grouping, HTTP endpoints and static page |

### 4.3 Input validation

A row is rejected, not repaired, when any of the following holds. Rejections are reported
with the file name and line number.

| Rule | Example rejected value |
|---|---|
| Required field missing | empty commodity |
| Invalid calendar date | `31/02/2026` |
| Observation date in the future | `01/09/2099` |
| Non-numeric price | `abc` |
| Non-positive price | `-100` |
| Minimum greater than maximum | `1300 > 1200` |
| Modal price outside the min/max range | modal `1500` with max `1200` |
| Unrecognised unit | `USD/bushel` |

Date parsing is deliberately strict. Java's default `SMART` resolver silently rewrites
`31/02/2026` to `28/02/2026`; that would convert an invalid row into a fabricated
observation, so the loader uses `ResolverStyle.STRICT` throughout.

CSV parsing is a small RFC 4180 implementation rather than a `split(",")`, because market
names such as `"Azadpur, Delhi"` would otherwise corrupt the row.

### 4.4 Optional web demo

A thin read-only web layer (`Json`, `WebData`, `WebServer`, `WebMain`) exposes the same
`PriceService`, `MarketInsightService`, `ForecastService` and `MetricsCalculator` classes
over HTTP and serves a single page from `web/`. It groups records by `SeriesKey` once at
startup and offers `/healthz`, `/api/meta`, `/api/series`, `/api/history` and
`/api/insight`; the server binds `0.0.0.0:$PORT` (default 8080). It performs no independent
analysis and is not required for the console application. The console remains the primary
interface; the web page is a presentation aid built from the same engine, and its Docker
image is documented in `README.md`.

---

## 5. Implementation

### 5.1 Technology

| Item | Choice |
|---|---|
| Language | Java |
| JDK | OpenJDK / Temurin 25 |
| External libraries | `sqlite-jdbc` 3.54.1.0, only for the optional `--mandi-db` input (none for the CSV path) |
| Build | `javac` and a shell script |
| Data store | CSV files read into memory; optional SQLite file `agmarknet/karnataka.db` |
| Interface | Numbered terminal menus and formatted text |

The absence of a build tool is a deliberate schedule
decision: the entire project compiles with a single `javac` invocation and runs with a
single `java` invocation, which removes an entire class of setup failure from the
demonstration. The one third-party jar (`lib/sqlite-jdbc-3.54.1.0.jar`, an embedded
driver with no service to install) is placed on the classpath by `run.sh` and is touched
only when `--mandi-db` is passed; the JDBC API itself ships with the JDK, so the compile
step needs no jar at all.

### 5.2 Output formatting

All output is readable without a graphical interface. Sections are separated by headings,
key/value pairs are aligned, and tabular data uses computed column widths with numeric
columns right-aligned. When the program loads synthetic test data it prints a prominent
warning banner on every run, so test values cannot be mistaken for market prices.

### 5.3 Error handling

Invalid menu input re-prompts with the accepted range. A missing data folder, an empty
folder, a missing required column and a fully rejected file each produce a plain-language
message and a non-zero exit code. No stack trace is shown to the user.

---

## 6. Results

All values below come from a real run on the frozen dataset
(`./run.sh --demo --mandi-db agmarknet/karnataka.db --demo-crop "Alasande Gram"
--demo-market "APMC Hubballi"`), not from synthetic test data.

### 6.1 Dataset

| Property | Value |
|---|---|
| Source | AGMARKNET (Agmarknet 2.0 API, Karnataka), pulled by `agmarknet/puller.py` |
| Source type | `OFFICIAL_DOWNLOADED` |
| File name | `agmarknet/karnataka.db` (69 MB SQLite) |
| Retrieved on | 6 December 2026 |
| Records accepted | 257,381 (from 257,784 raw rows; 403 source-side invalid rows are stored raw and filtered at load) |
| Rows rejected | 403 |
| First observation | 2025-12-06 |
| Last observation | 2026-12-05 |
| Crop / market / variety / grade / unit | Alasande Gram / APMC Hubballi, Dharwad / Alasande Gram / Other / Rs/quintal |
| Weekly observations | 50 |

### 6.2 Latest available record

```text
  Crop:                    Alasande Gram
  Market:                  APMC Hubballi, Dharwad, Karnataka
  Variety / grade:         Alasande Gram / Other
  Modal price:             7,693.00 Rs/quintal
  Minimum price:           4,659.00 Rs/quintal
  Maximum price:           10,019.00 Rs/quintal
  Observation date:        2026-12-05
  Source:                  AGMARKNET
  Source type:             OFFICIAL_DOWNLOADED
  Record age:              7 calendar day(s) before 2026-12-12
```

The record is seven days old on the run date. The program reports that age explicitly
rather than presenting the price as today's quote.

### 6.3 Historical series

The selected series contains **157 daily observations** between 2025-12-06 and
2026-12-05, forming **50 weekly observations** across the 53 ISO weeks touched by that
span; three weeks contain no observations. Reporting is irregular: 42 of the 50 observed
weeks have two to five observed days, six weeks have a single day, and two have six; no
week is complete. Longer gaps also occur (for example 27 June to 15 July). Missing dates
are never filled or interpolated; the table simply skips them. The last observed week
(2026-11-30 to 2026-12-06) is partial, with 5 of 7 days present.

Excerpt from the end of the history table:

```text
2026-11-24  TUE  4,859.00   8,859.00  6,935.00
2026-11-28  SAT  5,532.00   5,532.00  5,532.00
2026-11-30  MON  8,839.00   9,710.00  9,275.00
2026-12-01  TUE  6,431.00   6,431.00  6,431.00
2026-12-02  WED  2,690.00   9,769.00  4,460.00
2026-12-03  THU  3,179.00   5,639.00  4,292.00
2026-12-05  SAT  4,659.00  10,019.00  7,693.00
```

The excerpt shows a three-day gap between 24 and 28 November and single missing days
elsewhere (29 November, 4 and 6 December); all remain gaps.

### 6.4 Source coverage

**Not applicable for Karnataka.** Only one source was verified for this state: the
AGMARKNET price database. The data.gov.in all-India CSV (5,853 rows, 18 states) contains
**no Karnataka rows at all**, so no second source covers the same crop–market–variety
series and there is nothing to compare dates against. The gap/overlap logic itself is
verified on the synthetic two-source set (§6.6), where it correctly reports a 4-day gap
between the two sources, calculated from actual observation dates rather than file dates.

### 6.5 Forecast and validation

```text
Method                Target week (Mon-Sun)     Estimated modal price  Unit
---------------------------------------------------------------------------------
Naive baseline        2026-12-07 to 2026-12-13               6,430.20  Rs/quintal
Moving average (k=3)  2026-12-07 to 2026-12-13               7,221.79  Rs/quintal
Linear regression     2026-12-07 to 2026-12-13               6,402.40  Rs/quintal
  Target week starts:      2026-12-07
  Target week ends:        2026-12-13
  The target week contains the program run date; this is a current-week projection.
```

```text
Method                Test pts  Test week range                MAE      RMSE    MAPE  vs naive
-----------------------------------------------------------------------------------------------------------
Naive baseline              10  2026-09-28 to 2026-11-30  1,141.32  1,428.98  15.48%  baseline
Moving average (k=3)        10  2026-09-28 to 2026-11-30    848.42    978.36  11.62%  beats naive by 292.90
Linear regression           10  2026-09-28 to 2026-11-30  1,631.15  1,977.20  21.13%  does not beat naive
  MAE and RMSE are in Rs/quintal. MAPE can be unstable for prices near zero.
  Metrics cover this series only. No score is pooled across crops, markets or sources.
```

The moving average produced the lowest MAE (**848.42**), ahead of the naive baseline
(1,141.32) and linear regression (1,631.15). It beats the naive baseline by **292.90
Rs/quintal, or 25.7 % lower MAE**, and also improves RMSE from 1,428.98 to 978.36.
Linear regression does not beat the baseline: its MAE is 42.9 % higher, so on this series
it adds nothing over repeating the last observed value.

The moving average's MAPE of **11.62 %** means a typical weekly estimate is off by about
one-ninth of the observed price. That is useful for a directional, short-horizon signal,
but not accurate enough to treat as a quote or a trading recommendation. The comparison
rests on **10 test points**, one per week from 2026-09-28 to 2026-11-30, so the result
describes that recent window with modest confidence rather than long-run behaviour.

### 6.6 Verification of program behaviour

The following behaviours were verified directly and are independent of the price values:

| Behaviour | Evidence |
|---|---|
| All eight rejection rules fire | Each invalid row reported with its own reason |
| Missing weeks are preserved as gaps | History jumps across the absent week; no interpolated rows |
| Weekly aggregation uses only observed days | A two-day week is retained and flagged partial |
| Insufficient history is refused | A short series prints "Insufficient history for forecast" |
| Sources are not combined to reach the threshold | The short series does not borrow the long series' weeks |
| Gap between sources is computed from observation dates | Reported as a day count between last and first observations |
| Metrics are per series | No pooled score is produced |
| Invalid menu input is handled | Re-prompts with the accepted range |
| Missing and empty data folders are handled | Plain message and non-zero exit, no stack trace |

---

## 7. Discussion

The most important result of this project is not the accuracy of any single forecast. It
is that the system refuses to overstate what it knows. Three design choices drive that.

First, **source separation is structural**. Because the series key includes the source, it
is not possible to accidentally produce a longer history by merging datasets. A merged
series would almost certainly appear more accurate in validation while being meaningless,
since the two sources do not necessarily observe the same market in the same way.

Second, **the forecast target is anchored to the data, not the clock**. A downloaded file
may be months old. Anchoring the target to the current date would produce a "prediction"
for a period that has already elapsed, which is both untestable and misleading. Anchoring
it to the last observed week makes the output honest, and the historical-projection label
makes the situation explicit.

Third, **validation is chronological and per series**. A random split would leak future
information into training. A pooled score across crops or markets would hide the fact that
a method that works for tomato in one mandi may fail for onion in another. The system
reports a result only where it can be computed for that exact series.

The naive baseline deserves emphasis. It is common to present a forecasting model without
a comparison point, which makes it impossible to judge whether the model adds anything. By
requiring the baseline and reporting whether each method beats it, the output answers the
only question that matters to a user: is this estimate better than simply repeating the
last observed value?

---

## 8. Limitations

- Price observations may be old or irregular; the latest record is not necessarily today's
  market price.
- Source datasets differ in coverage and reporting practice.
- Forecasts use historical price observations only and do not model weather, policy,
  arrivals, transport or other market drivers.
- A forecast is an estimate, not a guarantee or a trading recommendation.
- Results apply only to the tested source, crop, market, variety/grade and validation
  period.
- Only one source contained a Karnataka series (AGMARKNET), and the forecast,
  validation and insight pipeline was verified end to end on one crop–market series:
  Alasande Gram at APMC Hubballi. The data.gov.in snapshot has no Karnataka rows, so
  second-source coverage could not be tested for this state; the gap/overlap logic is
  verified separately on synthetic two-source data (§6.6).
- The validation period is short relative to a full agricultural season, so the metrics
  describe the recent test window and not long-run behaviour.

---

## 9. Conclusion and Future Work

The project delivers a working console application that reads real-format mandi price
CSVs, reports the latest available observation with its true age and provenance, presents
source-specific history, compares coverage between comparable sources, and produces a
short-horizon estimate with per-series chronological validation against a naive baseline.
The console does so without a web server, network access or a database server at run
time — inputs are local files, read either as CSV or through one embedded driver jar —
and it enforces source integrity in code rather than by convention. An optional read-only
web view serves the same analysis for demonstration without reimplementing it.

Future work, in rough order of value:

1. Additional verified sources, which would make the coverage comparison genuinely useful.
2. A second forecast horizon, so that two-week-ahead accuracy can be compared with
   one-week-ahead accuracy.
3. Seasonal decomposition, once at least two full years of observations are available for
   a series.
4. An optional export of validation results to a text or CSV file for the report.
5. A thin graphical front end, only if a later requirement calls for one.

---

## 10. References

1. Directorate of Marketing and Inspection, Ministry of Agriculture and Farmers Welfare.
   *Agmarknet — Agricultural Marketing Information Network.* <https://agmarknet.gov.in>
2. Open Government Data Platform India. *Current Daily Price of Various Commodities from
   Various Markets (Mandi).* <https://data.gov.in>
3. International Organization for Standardization. *ISO 8601 — Date and time
   representation.* (ISO week numbering as implemented by `java.time.temporal.WeekFields`.)
4. Hyndman, R. J. and Athanasopoulos, G. *Forecasting: Principles and Practice.*
   OTexts. (Naive and moving-average benchmarks; forecast evaluation.)
5. Makridakis, S., Spiliotis, E. and Assimakopoulos, V. *The M4 Competition: Results,
   findings, conclusion.* International Journal of Forecasting. (Evidence on the strength
   of simple benchmarks.)
6. Oracle. *Java Platform, Standard Edition 25 API Specification* — `java.time`,
   `java.nio.file`, `java.util.stream`.

---

## Appendix A — Building and running

```bash
# compile (no jar needed: java.sql ships with the JDK)
mkdir -p out
javac -encoding UTF-8 -d out $(find src -name '*.java')

# run
./run.sh                                  # interactive menu, data/prepared
./run.sh --demo                           # scripted demonstration
./run.sh --data data/prepared --min-weeks 30
./run.sh --demo --mandi-db agmarknet/karnataka.db   # CSV folder + historical database
```

The `--mandi-db` form reads `agmarknet/karnataka.db` (the project's 12-month AGMARKNET
price database) through `lib/sqlite-jdbc-3.54.1.0.jar`; `run.sh` puts `lib/*` on the
classpath automatically. Without `--mandi-db` no jar is loaded and the program behaves
exactly as the CSV-only version described in this report.

## Appendix B — Prepared CSV columns

| Column | Required | Notes |
|---|---|---|
| `crop` | yes | aliases: `Commodity` |
| `market` | yes | aliases: `Market`, `Mandi` |
| `date` | yes | `yyyy-MM-dd`, `d/M/yyyy`, `d-M-yyyy` |
| `min_price` | yes | numeric, positive |
| `max_price` | yes | numeric, positive, ≥ min |
| `modal_price` | yes | numeric, positive, within min–max |
| `source` | no | defaults to the file name |
| `source_type` | no | defaults to `OFFICIAL_DOWNLOADED` |
| `district`, `state` | no | used to distinguish markets |
| `variety`, `grade` | no | default to `Other` |
| `unit` | no | `Rs/quintal` or `Rs/kg`; defaults to `Rs/quintal` |

## Appendix C — Acceptance checklist

Mirrors the testing and acceptance checklist in §11 of the engineering plan. Every
"Pass" is backed by output in `output/demo_runs/`, the verbatim blocks in §6.6, or a
direct run on this machine.

### Data and source integrity

| Check | Result |
|---|---|
| Separate sources retain separate source identity (data.gov.in CSV vs AGMARKNET database) | Pass — `SeriesKey` includes the source; rules in §2.3 |
| Matching dates/prices from different sources remain distinct | Pass — no cross-source deduplication; both records are kept |
| Selecting one source returns only that source's records | Pass — history table shows one source only |
| Actual first/last observation dates calculated from records | Pass — SOURCE COVERAGE block |
| Gap, overlap and adjacent cases reported where comparable | Pass — testdata run: "GAP … 4 calendar day(s) … calculated from actual observation dates, not from file or download dates" |
| Missing dates/weeks are not fabricated | Pass — history prints absent dates as gaps, never interpolated |
| Invalid dates/prices and missing fields rejected with a reason | Pass — all eight rules fire with per-row reasons (§6.6) |

### Console behaviour

| Check | Result |
|---|---|
| Starts without a web server or database server | Pass — single `java` process over local files |
| Menu choices work; invalid input re-prompts with the accepted range | Pass — "Please enter a number between 1 and N" |
| Crop and market options reflect the selected source | Pass |
| Latest record displays date, source, unit and age | Pass |
| Historical table is chronological and source-specific | Pass |
| Missing or empty data folder gives a clear message, no stack trace | Pass — verified for both cases |

### Forecast and validation

| Check | Result |
|---|---|
| Forecast loads exactly one source series | Pass |
| Weekly aggregation uses available observations only; partial weeks flagged | Pass — "(partial: 4/7 days)" |
| Missing weeks remain gaps in calendar time | Pass |
| Target week is the next ISO week after the last observed week; exact dates printed | Pass |
| A past target week is labelled a historical projection | Pass — "Historical projection based on older observations … ended 154 day(s) before the program run date" |
| Metrics calculated separately per series | Pass — "No score is pooled across crops, markets or sources" |
| Test count and test week range printed alongside MAE/RMSE/MAPE | Pass |
| No cross-crop, cross-market or cross-source aggregate metric | Pass |
| Insufficient history produces an explanation, not an invented forecast | Pass — real-data run: "Insufficient history for forecast … Sources are never combined to reach the threshold" |

### Submission evidence

| Check | Result |
|---|---|
| Source files and citations/terms documented | Pass — §2.1, §10; raw download preserved unchanged in `data/raw/` |
| At least one successful real-data console run saved | Pass — `output/demo_runs/demo_real_2026-12-06.txt` |
| Forecast/validation output saved only if generated by the actual program | Pass — same file (real-data forecast tables included in the final run); synthetic runs carry the SYNTHETIC banner |
| README explains compile/run and where CSV files belong | Pass — `README.md` |
| Report states what works, what was used, what was not implemented, and limitations | Pass — §2.1, §8 |
