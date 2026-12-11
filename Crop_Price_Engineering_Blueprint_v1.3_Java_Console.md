# Crop Price Detection & Prediction System — Refined Engineering Plan

**Version:** 1.3 — Java console application edition  
**Updated:** 6 December 2026  
**Submission deadline:** 7 December 2026 (Monday)  
**Team:** 2 members  
**Implementation owner:** Member A  
**Support owner:** Member B (pre-sprint support only; no remaining work is a technical dependency)

> **Authority:** This document replaces the web-application implementation plan in v1.2. It is the current working plan for the simplified Java console application. Retain the accepted data-integrity and forecasting requirements unless a later decision explicitly changes them.
>
> **Addendum — 11 December 2026:** At the user's request, an optional read-only web demo was added after the console MVP. It reuses the same Java analysis classes and does not replace the console as the primary deliverable. The console scope below is unchanged.

---

## 1. Executive summary

The project will be delivered as a **standalone Java console application**. A user interacts through numbered terminal menus, selects a crop, mandi market and data source, and receives formatted text output.

The application will:

1. Read price records from local CSV files.
2. Let the user select a source, crop and market.
3. Display the latest available price, its observation date, source and age.
4. Display historical prices in a readable table.
5. Show date coverage and the actual gap or overlap between sources when comparable source series are available.
6. Produce a short-horizon price estimate from one selected source series.
7. Report validation metrics separately for each crop-market-source series.

**There is no website in this MVP.** The project does not need HTML, CSS, JavaScript, a browser, a web server, REST APIs, Spring Boot, Javalin or Chart.js. A relational database is also not required for the first version; local CSV files are the recommended data store for this deadline.

The project is still a Java application with real input data, processing logic and demonstrable output. It must not claim to be a live market feed unless a verified live connection is actually implemented.

## 2. Scope and delivery decision

### 2.1 Accepted implementation direction

- **Application type:** standalone Java console program.
- **User interaction:** terminal menu and text output.
- **Data input:** local source-specific CSV files.
- **Persistence:** no database required for the MVP; load data into memory at program start.
- **Output:** formatted console tables, summaries, forecasts and validation results.
- **Build approach:** use the simplest Java setup already working on Member A's machine. Avoid adding frameworks or libraries unless a genuine input-file requirement makes one necessary.

The user's updated direction is that a Java program with output is sufficient and no website is required. Formal confirmation from the guide/college has not been independently documented in the project files. **If the guide has stated any explicit GUI, database or web requirement, that requirement takes precedence and must be recorded immediately.** Do not build a website speculatively.

### 2.2 Out of scope

- Website or browser interface
- REST APIs or web server
- Spring Boot or Javalin
- HTML, CSS, JavaScript or Chart.js
- Login, admin panel, hosting or cloud deployment
- MySQL/SQLite setup for the MVP
- Mobile application
- Deep learning, ARIMA or complex machine-learning models
- Unverified third-party live API dependencies

## 3. Project problem and terminology

The working interpretation of **“detection”** remains price discovery/lookup: the program helps a user find and understand recorded wholesale mandi prices. It does not detect crop disease from images or identify crop types.

Basic terms:

- **Crop:** the agricultural commodity, such as tomato, onion or potato.
- **Mandi/market:** the wholesale agricultural market where the price was recorded.
- **Modal price:** the most frequently reported/traded price for the observation period.
- **CSV:** a plain-text table file that can be opened in spreadsheet software.
- **Source:** the organisation or dataset from which a price record came, such as CEDA or data.gov.in.
- **Observation date:** the date the mandi price refers to. It is not the date the file was downloaded.
- **Forecast:** an estimate based on earlier observations, not a guaranteed future market price.

The scope is wholesale mandi prices, not retail shop prices or farm-gate prices.

## 4. Data-source strategy — accepted requirements retained

### 4.1 Sources

| Source | Planned use | Status |
|---|---|---|
| CEDA Agmarknet mirror | Candidate historical CSV source | Download, actual date coverage and licence/citation terms must be verified from the file and source documentation |
| data.gov.in mandi dataset | Separate candidate source for newer records | Access route, current coverage and terms must be verified; do not assume it is live |
| Agmarknet manual export | Only if an official export is available and permitted | Optional; outside the essential MVP if time is short |
| e-NAM / community APIs / Kaggle mirrors | No dependency in the MVP | Out of scope or rejected unless separately verified and approved |

A file downloaded from an official source is labelled `OFFICIAL_DOWNLOADED`, even if that source's webpage describes a current dataset. Use `LIVE` only when the application actually retrieves current data from a working, authenticated source at run time.

### 4.2 Dataset separation — ACCEPTED, MUST NOT BE DROPPED

1. CEDA and data.gov.in are separate datasets and separate source series.
2. Never silently concatenate their rows into one continuous time series.
3. Never fill the end of one source with the beginning of another to make a longer history.
4. Do not deduplicate across sources. Matching crop, market, date and price records from different sources retain separate provenance.
5. Keep separate input files and, preferably, separate folders for each source.
6. Every price record used by the program must retain its source identity.
7. Forecasting and validation must use one selected source series only.

Recommended input organisation:

```text
project/
├── src/
├── data/
│   ├── raw/
│   │   ├── ceda/
│   │   └── data_gov_in/
│   └── prepared/
│       ├── ceda_prices.csv
│       └── data_gov_in_prices.csv
├── output/
│   ├── validation/
│   └── demo_runs/
└── README.md
```

Raw downloads must be preserved unchanged. If a source file is cleaned or converted to a common column format, save the result as a **source-specific prepared file**. Never create a combined CEDA + data.gov.in CSV for forecasting.

### 4.3 Provenance and source coverage

For each source file, record at least:

- source name and source type;
- original file name and source URL/reference;
- download/retrieval date;
- first and last actual observation dates in the file;
- row count and selected crop-market coverage;
- licence/citation note, where available.

The program should report the first and last actual observation dates for each available source series. When two sources contain comparable crop + market + variety + grade + unit series:

- If one source ends before the other starts, report both endpoint dates and the number of calendar dates strictly between them.
- If their date ranges overlap, report the overlap interval instead of reporting a gap.
- If the ranges are adjacent, report a zero-day gap.
- If the series are not comparable, state that a gap/overlap comparison is not applicable.

Do not calculate a gap from file publication dates or download dates. Use actual observation dates in the selected records.

## 5. Java console application design

### 5.1 User flow

A simple console flow is sufficient:

1. Start the Java program.
2. Choose a data source from the available source list.
3. Choose a crop present in that source.
4. Choose a market available for that crop and source.
5. Select an operation:
   - View latest available price
   - View historical prices
   - View source coverage / date gap or overlap
   - View forecast and validation metrics
   - Choose another crop/market/source
   - Exit
6. Print results in clearly labelled sections.

If only one source is available for the selected crop-market combination, the program may select it automatically but must still print its source name and type. If multiple sources are available, the user must choose one before history or forecasting is shown.

### 5.2 Suggested Java responsibilities

Keep the design small. Class names are suggestions, not mandatory constraints.

| Class/module | Responsibility |
|---|---|
| `Main` | Start the program and manage the main menu |
| `PriceRecord` | Store one observation: crop, market, variety, grade, date, min/max/modal price, unit and source |
| `DataSource` | Store source name, type, reference and retrieval information |
| `CsvDataLoader` | Read one source-specific CSV and validate row formats |
| `PriceService` | Filter records by source, crop and market; obtain latest record and history |
| `CoverageService` | Calculate source date ranges and gap/overlap for comparable series |
| `ForecastService` | Prepare weekly values and calculate forecasts |
| `MetricsCalculator` | Calculate MAE, RMSE and MAPE for one series and one test period |
| `ConsoleMenu` / `ConsolePrinter` | Read user choices and print formatted results |

A single Java source file may be acceptable if that is the quickest reliable way to finish, but keep the logic separated into methods and clearly named data structures. Do not spend time creating elaborate architecture.

### 5.3 CSV input handling

The prepared CSV should contain consistent field names for the fields the application actually needs:

- source identifier or source label;
- crop/commodity;
- market;
- district and state, if available and needed to distinguish markets;
- variety and grade, if available;
- observation date;
- minimum, maximum and modal price;
- price unit.

Map each source's original column names to this prepared format separately. Do not assume the raw CEDA and data.gov.in files have identical headers.

Reject or log records with missing required fields, invalid dates, non-numeric or non-positive prices, minimum greater than maximum, modal price outside the min/max range, future observation dates, or an unknown unit. Avoid complex file-parser development under the deadline; use a reliable CSV parsing approach compatible with the actual file format. A simple split by comma is unsafe when CSV fields can contain quoted commas.

If only one verified source file is usable before submission, build and demonstrate the application with that source. Clearly state that the other source was investigated but was unavailable or not verified. Do not fabricate rows or merge unrelated records just to show two sources.

## 6. Console output requirements

Every output must be readable without a graphical interface. Use headings, aligned columns and explicit labels.

### 6.1 Latest available price

Print:

- crop and market;
- variety/grade if applicable;
- modal, minimum and maximum price;
- unit (for example, Rs/quintal);
- exact observation date;
- source name and source type;
- record age in calendar days, calculated from the program's run date.

Use the label **“Latest available record”**, not “today's price”. Keep observation date separate from file download date.

### 6.2 Historical prices

Print a chronological table for the selected source series only. Show the date and modal price at minimum; include min/max if space permits. Missing dates should remain missing. Do not create artificial rows or values for days/weeks without observations.

A chart is not required for the console MVP. A clear table is enough. A small text trend summary is optional only after all essential functions work.

### 6.3 Forecast output

Print:

- selected source + crop + market + variety/grade + unit;
- last observed week and its Monday-Sunday date range;
- forecast method;
- exact target week start and end dates;
- estimated price and unit;
- warning if the target period has already passed;
- validation metrics for this exact series.

If the target period is already in the past relative to the program run date, display a warning such as:

> Historical projection based on older observations — not a current market outlook.

Do not label a past target period as a future/current prediction.

## 7. Prediction methodology — accepted constraints retained

### 7.1 Series identity

A series is uniquely identified by:

`source + crop + market + variety + grade + unit`

All latest-price lookup, history, aggregation, forecast and validation operations must filter to exactly one series. No operation may borrow records from another source, crop, market, variety, grade or unit.

### 7.2 Weekly observations

- Use modal price as the primary price field.
- Aggregate available daily modal prices into ISO calendar weeks (Monday to Sunday) by taking the mean of the available daily observations in each week.
- Identify each week by its Monday start date and Sunday end date.
- Do not fill missing days or weeks with copied or interpolated values.
- Keep actual calendar-week positions for trend calculations; do not compress missing weeks into adjacent time steps.
- If a week has only some daily records, it may be used as a partial week, but the output/report must not imply that all seven days were observed.

### 7.3 Minimum history

The original provisional threshold is 30 usable weekly observations per source series. Confirm this against the available data. If there is not enough history to validate a forecast responsibly, show the latest price and history but state **“Insufficient history for forecast”**. Never combine sources to reach the threshold.

### 7.4 Forecast methods

Priority order for this deadline:

1. **Naive baseline:** next forecast value equals the last observed weekly value. This is mandatory for comparison.
2. **Moving average:** average of the last `k` observed weekly values. Choose `k` using training data only.
3. **Linear regression:** price against actual calendar-week index, with missing weeks preserved as time gaps.

Implement the naive baseline first, then moving average. Add linear regression only after source filtering, target-date logic and validation are working. Do not attempt ARIMA or deep learning.

### 7.5 Validation and metrics

Use chronological validation, not a random split. The planned approach is an initial 80% training portion and latest 20% test portion, evaluated one week ahead in walk-forward order. Missing calendar weeks are not test points. At each test point, use only information that would have been available before that point.

For **each crop-market-source series independently**, report:

- MAE (mean absolute error), in the price unit;
- RMSE (root mean squared error), in the price unit;
- MAPE (mean absolute percentage error), as a percentage, with a note that it can be unstable for values near zero;
- test-point count;
- test start and end dates / ISO-week range;
- naive baseline MAE and whether the candidate method beats it.

Do not present one pooled or averaged accuracy/MAE/RMSE/MAPE score across different crops, markets or sources. If a series has too few evaluable test points, print **“Not enough validation data”** instead of borrowing another series' result.

### 7.6 Forecast target period

The last observed period is the latest ISO calendar week in the selected source series containing at least one valid observation. The default forecast target is the **next ISO week immediately after that last observed week**. Print its exact Monday and Sunday dates. If forecasting multiple weeks, print every target week separately.

The target is based on the last observation period, not the current date. If it has already passed at run time, clearly label the result as a historical projection.

## 8. MVP priorities

### MUST HAVE

- Program compiles and runs from the command line.
- User can select a source, crop and market.
- Latest available record prints with observation date, source and age.
- Historical observations print as a table for one source series.
- CEDA and data.gov.in records are not blended.
- Source date coverage and gap/overlap are reported when comparable sources are both available.
- Forecast uses one selected source series only.
- Forecast prints exact target dates based on the last observed week.
- Naive baseline is implemented; moving average is the next priority.
- Per-series validation prints test count, test date range and metrics for every method that was actually evaluated.
- Insufficient data, invalid choice and missing-file cases produce understandable messages.
- The program never labels stale downloaded records as today's price.

### SHOULD HAVE — only after MUST works

- Linear regression method.
- Import rejection summary.
- Simple text-based trend description.
- Save validation output to a text file.

### OUT OF SCOPE

- Web interface, server, REST API, database, charts, login, deployment and advanced ML.

**Feature-cut rule:** remove optional methods or extra crop-market combinations before weakening source separation, freshness disclosure, explicit forecast target dates or per-series metrics.

## 9. Team responsibilities

### Member A — primary implementer

Member A handles all technical work:

- data-source verification and selection;
- raw CSV acquisition, preparation and validation;
- Java application structure and implementation;
- console menu and output formatting;
- source-specific filtering and coverage comparison;
- forecasting and validation;
- testing, debugging, report technical content and final packaging.

### Member B — pre-sprint support only

The agreed support tasks were due by **Friday, 4 December 2026, 6:00 PM IST**:

- read the beginner/pre-sprint guide;
- assist with a file download only when given an exact link and destination;
- note source/file names and download dates;
- give simple crop/market preferences from Member A's shortlist;
- prepare basic presentation notes if requested.

No remaining task assigned to Member B is a dependency for implementation. Do not wait for further teammate work before building. Member A owns any remaining screenshots, final output capture, testing, report updates and packaging.

## 10. Current execution schedule

**Current date:** Sunday, 6 December 2026.  
**Submission:** Monday, 7 December 2026.

| Date | Priority | Deliverable |
|---|---|---|
| **Sun 6 Dec — now** | Freeze scope; make Java program compile and run; load at least one verified source-specific CSV; implement source/crop/market selection; latest record and history table | A runnable console MVP with genuine data and correct provenance |
| **Sun 6 Dec — next** | Add source coverage and date gap/overlap if two comparable sources are available; implement weekly series and naive baseline; implement moving average if time permits | Source-aware output and at least a baseline forecast |
| **Sun 6 Dec — final build window** | Add per-series validation metrics and test range; add exact target dates; test stale-data and insufficient-history messages; save sample terminal outputs | Demonstrable results and test evidence |
| **Mon 7 Dec** | Clean run from the submission folder; verify files and data paths; update README/report/slides; rehearse the demonstration; submit | Final submission package |

### Critical path

Working Java program → reliable CSV load → source/crop/market selection → latest/history output → forecast target-date logic → naive baseline and per-series validation → tests → report/demo packaging.

If time is short, keep one or a very small number of verified crop-market series. Do not add another source or crop merely to make the menu look larger.

## 11. Testing and acceptance checklist

### Data and source integrity

- [ ] CEDA rows and data.gov.in rows retain separate source identity.
- [ ] Matching dates/prices from different sources remain distinct.
- [ ] Selecting one source returns only that source's records.
- [ ] Actual first/last observation dates are calculated from records.
- [ ] Gap, overlap and adjacent date-range cases are handled correctly where comparable.
- [ ] Missing dates/weeks are not fabricated.
- [ ] Invalid dates/prices and missing required fields are rejected or clearly reported.

### Console behaviour

- [ ] Program starts without a web server or database.
- [ ] Menu choices work; invalid choices return a helpful message.
- [ ] Crop and market options reflect the selected source.
- [ ] Latest record displays date, source, unit and age.
- [ ] Historical table is chronological and source-specific.
- [ ] Missing file or empty data produces a clear message, not a stack trace.

### Forecast and validation

- [ ] Forecast loads exactly one source series.
- [ ] Weekly aggregation uses available observations only.
- [ ] Missing weeks remain gaps in calendar time.
- [ ] Target week is the next ISO week after the final observed week and exact dates are printed.
- [ ] A past target week is labelled as a historical projection.
- [ ] Metrics are calculated separately per series.
- [ ] Test count and test date range are printed alongside MAE/RMSE/MAPE.
- [ ] No cross-crop, cross-market or cross-source aggregate metric is displayed.
- [ ] Insufficient history produces an explanation rather than an invented forecast.

### Submission evidence

- [ ] Source files and citations/terms are documented.
- [ ] At least one successful real-data console run is saved as text or screenshot.
- [ ] Forecast/validation output is saved only if generated by the actual program.
- [ ] README explains how to compile/run the program and where CSV files belong.
- [ ] Report states what works, what data was used, what was not implemented and any limitations honestly.

## 12. Demonstration sequence

A short demo can follow this order:

1. Start the Java program from the terminal.
2. Show the available source datasets and choose one.
3. Select a crop and mandi market.
4. Display the latest available record, its observation date, age and source.
5. Display the historical price table.
6. If multiple comparable sources exist, show their separate date ranges and actual gap/overlap.
7. Run the forecast for the selected source series.
8. Explain the last observed week, exact target dates, baseline and per-series metrics.
9. Show an insufficient-history or stale-data warning if applicable.

Do not present illustrative or synthetic sample values as real mandi prices. Test-only synthetic data must be clearly labelled.

## 13. Decision log

| ID | Decision | Status | Notes |
|---|---|---|---|
| DR-001 | “Detection” means price lookup/discovery | **PENDING** | Confirm with guide if possible; current working interpretation only |
| DR-002 | CEDA and data.gov.in remain separate source series; no silent concatenation or cross-source deduplication | **ACCEPTED** | Applies to loading, filtering, history, forecast and validation |
| DR-004 | Crop/market scope selected from actual source-specific coverage | **PENDING** | Keep the smallest verified set |
| DR-008 | Latest observation date and visible age must be shown | **ACCEPTED** | Never label an old downloaded record as today's price |
| DR-009 | Forecast target dates are anchored to the next ISO week after the last observed week | **ACCEPTED** | Exact start/end dates required |
| DR-010 | Metrics are reported per crop-market-source series with test count/date range; no pooled score | **ACCEPTED** | MAE, RMSE and MAPE where evaluable |
| DR-011 | Actual gap/overlap is reported for comparable source date ranges | **ACCEPTED** | Calculated from observation dates only |
| DR-012 | Source access, coverage and data-use terms are verified | **PENDING** | Use only files whose origin/terms can be described |
| DR-013 | Member A is the sole technical implementer; Member B performs guided, non-programming pre-sprint support only | **ACCEPTED** | Friday cutoff remains in force |
| DR-014 | Deliver a standalone Java console application instead of a website | **ACCEPTED as the current build direction** | Formal guide/college acceptance has not been independently verified; confirm any explicit submission-format requirement |
| DR-015 | Use local source-specific CSV files and in-memory processing; no database for MVP | **RECOMMENDED** | Simplest path under the deadline; add persistence only if expressly required |
| DR-016 | Use formatted console tables instead of graphical charts | **ACCEPTED for MVP** | Charting is not required for the console edition |
| DR-017 | SQLite added as an **optional** input path (`--mandi-db`, sqlite-jdbc jar) for the 12-month AGMARKNET historical database; the CSV-only default path is unchanged and needs no library | **ACCEPTED (user-approved 06 Dec 2026)** | Supersedes the "no database" element of DR-015 for this delivery; no database server, no build tool, and the program runs exactly as before without the flag |

### Superseded decisions

The earlier web-stack decisions for Spring Boot/Javalin, REST API design, HTML/CSS/JavaScript, Chart.js and browser-based UI are **superseded and not part of v1.3**. SQLite/MySQL is also removed from the MVP unless a college requirement is identified — see DR-017 for the optional SQLite input later approved for the historical database.

## 14. Report limitations to state honestly

- Price observations may be old or irregular; the latest record is not necessarily today's market price.
- Source datasets can have different coverage and reporting practices.
- Forecasts use historical price observations only and do not model weather, policy, arrivals, transport or other market drivers.
- The forecast is an estimate, not a guarantee or trading recommendation.
- Results apply only to the tested source, crop, market, variety/grade and validation period.
- If only one source or a small number of crop-market series could be verified, state that clearly rather than implying wider coverage.

## 15. Immediate next actions

1. Freeze the console-only scope; do not start website or database work.
2. Check whether the chosen CSV file can be read reliably by the Java program.
3. Select one verified source and one or a few well-covered crop-market series.
4. Get latest-record and history output working before adding optional features.
5. Implement forecast target-date logic and the naive baseline; then moving average if time permits.
6. Calculate and print per-series validation metrics only where enough test observations exist.
7. Save genuine terminal output and update the report/README before submission.

---

**Final control:** v1.3 is the current refined plan for the Java console application. The submission deadline remains **7 December 2026**. The key source-separation, freshness, forecast-target and per-series-metric requirements remain in force even though the website has been removed.
