# Presentation Scripts — 15 December 2026

Numbers below are verified for 15 December. If the date moves again, only the record
age and the forecast projection label change; the prices and metrics stay the same.

Two speakers, 8 minutes total. Adjust the time boundaries if your slot is 10 minutes;
the order and lines stay the same.

| Time | Who | Content |
|---|---|---|
| 0:00 – 2:00 | Teammate (non-technical) | Problem, users, what the system does, data credibility |
| 2:00 – 6:15 | You (technical) | Live demo: latest, history, coverage, forecast, insight, weekly |
| 6:15 – 7:45 | Teammate | Results in plain language, limitations, conclusion |
| 7:45 – 8:00 | Both | Thank you and questions |

---

## Before you walk in

1. Open **Terminal 1** and start the app early, so it is already at the source menu:

   ```fish
   cd "$HOME/Projects/Java Project"
   ./run.sh --mandi-db agmarknet/karnataka.db
   ```

   Leave it on `Choose a source:`. Do not close it.

2. Open **Terminal 2** in the same folder with the backup command typed but **not
   executed**:

   ```fish
   ./run.sh --demo --mandi-db agmarknet/karnataka.db --demo-crop "Alasande Gram" --demo-market "APMC Hubballi"
   ```

3. Zoom the terminal until the tables do not wrap. Check this on the projector, not
   only on the laptop.

4. Keep a phone timer visible. The teammate is the timekeeper.

---

# SCRIPT A — Teammate (non-technical)

## Opening — 0:00 to 2:00

*(Stand away from the laptop. Do not touch the keyboard yet.)*

> "Good morning everyone. We are **[Your Name]** and **[Teammate Name]**, and our
> project is the **Crop Price Console** — a tool that turns official mandi price data
> into something a farmer or trader can actually use."

> "Here is the problem. A farmer in Karnataka wants to know what his crop is worth
> before deciding whether to sell this week. The government does publish mandi prices,
> but the data is scattered, it is irregular, and the date on the file is not the date
> the price was observed. A number without its age is misleading."

> "Existing options — the government portal, a spreadsheet, a news report — usually
> answer only one question: what was the price? They do not tell you how old that price
> is, whether data is missing, or whether a forecast has ever been accurate."

> "Our project answers all three:
> first, what is the latest recorded price and exactly how old is it;
> second, what does the history look like and what is missing;
> third, what is a defensible short-term estimate, and how accurate has that method
> actually been on this series?"

> "The main demo is a Java console application. It runs with one command on a normal
> laptop — no server, no database server, and no internet needed during the
> demonstration. A read-only web view is also deployed from the same Java engine, but
> the console is the reliable path."

> "The data is real. It comes from the official Agmarknet 2.0 service: twelve months,
> **257,784 records**, all **31 Karnataka districts**, and **143 commodities**. We
> independently checked it against the government's data.gov.in export, and
> **99.9 percent of overlapping prices were byte-identical**."

> "To show you the working system, here is **[Your Name]**."

*(Sit down. Stay quiet. Take over again at 6:15.)*

---

# SCRIPT B — You (technical)

## Handoff and selection — 2:00 to 2:20

*(At the laptop. The app is already showing `Choose a source:`.)*

> "Thank you, **[Teammate Name]**. What you see behind me is the import summary: the
> app has loaded 5,853 CSV records and 257,381 records from the Karnataka database,
> with every rejected row accounted for."

Type, one at a time:

```text
1        ← AGMARKNET
1        ← Alasande Gram
1        ← APMC Hubballi
```

> "We are now filtered to exactly one series: **AGMARKNET / Alasande Gram / APMC
> Hubballi / variety Other / Rs per quintal**. Every number from here belongs only to
> this series. We never mix sources or markets."

## Latest record — press `1`

> "This is the latest available record. Modal price **7,693 rupees per quintal**,
> minimum 4,659, maximum 10,019. It was observed on **5 December**, which is **ten
> calendar days** before today. The app reports the age explicitly. This is why we
> never call it 'today's price' — that would be false."

## History — press `2`

> "The history has **157 daily observations**, oldest first, twenty rows per page.
> Dates with no report are simply absent — not filled, not averaged, not
> interpolated."

*(Press `n` once so page 2 appears.)*

> "You can page forward and back. Missing dates stay missing."

*(Press `q`.)*

## Coverage — press `3`

> "Coverage is calculated from actual observations, not from the file name. First
> observation **6 December 2025**, last **5 December 2026**, a **365-day span** for
> this series. Only one verified Karnataka source exists, so a cross-source
> gap/overlap comparison is correctly reported as **not applicable** instead of being
> guessed."

## Forecast and validation — press `4`

> "The forecast target is the next ISO week after the last observation:
> **7 to 13 December**. That week has now ended, so the app explicitly labels this a
> **historical projection — not a current market outlook**. The values are still the
> output of the same three methods: the naive baseline assumes the last week repeats —
> **6,430**; the moving average of the last three weeks gives **7,222**; linear
> regression gives **6,402**."

> "The important part is not the forecast, it is the validation. We split the series
> chronologically, train on the first 80 percent, test one week ahead, and walk
> forward. On **10 test weeks**, the moving average has an average error of **848
> rupees**, against **1,141** for the naive baseline — it beats the baseline by
> **293**. Regression has an error of **1,631**, so it does **not** beat the
> baseline. We show all three, and we show the baseline, instead of presenting one
> cherry-picked number."

## Market insight — press `5`

> "This screen summarises the recent behaviour. The latest complete week averaged
> **6,430.20**, against **6,233.50** the week before — an increase of **196.70
> rupees**, or **3.16 percent**. The recent high was **9,522** on 20 November; the low
> was **4,292** on 3 December. Only fully elapsed weeks are compared; the current
> week is excluded."

## Weekly summary — press `6`, then type `50`

> "The weekly table lists all **50 observed weeks**. I can drill into any week."

*(Type `50` and press Enter.)*

> "Week 50 runs from 30 November to 6 December. Five of the seven days have
> observations; the missing two are shown as dashes, not zeros."

*(Press `q`, then `8` to exit.)*

## Technical close — after exit

> "Under the hood this is **19 Java classes**, about **3,200 lines** — 15 for the
> console and 4 for the optional read-only web demo — using only `javac` and `java`,
> with an optional SQLite input. The dataset has **257,784 rows** across **31 of 31
> districts**; 403 rows with self-contradictory prices published by the source are
> rejected at load and reported, never silently repaired. That is the technical story.
> **[Teammate Name]** will close with what this means in practice."

---

# If they ask to see the source code

Open it in **VS Code** (already installed and configured):

```fish
code "$HOME/Projects/Java Project"
```

The Explorer shows `src/cropprice` with 19 Java files (15 console + 4 web). Do **not**
scroll through everything. Show these six groups in this order, about 15–20 seconds each.

### 1. `Main.java` — the entry point

> "This is the entry point. It parses `--data`, `--mandi-db`, `--min-weeks` and
> `--demo`, loads records from the CSV folder and optionally the SQLite database,
> prints the import summary, and hands control to the console menu."

Point at the `main` method and the `MandiDb` call, not every line.

### 2. `SeriesKey.java` and `PriceRecord.java` — identity and provenance

> "These are the two core model classes. `SeriesKey` is source + crop + market +
> variety + grade + unit. Every query and forecast filters to exactly that key.
> `PriceRecord` is one observation with its source, source type and date, so no
> number loses its provenance."

### 3. `CsvDataLoader.java` — validation and rejection

> "This is where input is checked. Header aliases let an unedited Agmarknet CSV load,
> and every rejected row is reported with its file, line and reason — missing field,
> invalid date, non-positive price, min greater than max, modal outside the range, or
> unknown unit. Nothing is silently repaired."

### 4. `ForecastService.java` and `MetricsCalculator.java` — the core logic

> "`ForecastService` builds weekly values from ISO weeks and computes the naive,
> moving-average and regression forecasts. `MetricsCalculator` does the chronological
> 80/20 split and one-week-ahead walk-forward validation, producing MAE, RMSE, MAPE
> and the baseline comparison per series."

### 5. `MandiDb.java` — optional database input

> "This is a read-only JDBC loader. It maps SQLite rows onto the same `PriceRecord`
> type as the CSV path, so history, coverage, forecasting and validation work
> unchanged on both inputs."

### 6. `ConsoleMenu.java` and `run.sh` — user interface and build

> "`ConsoleMenu` contains the numbered menus and the six report sections. `run.sh`
> compiles with `javac -Xlint:all` and runs with the SQLite jar only when `--mandi-db`
> is supplied. There is no build tool, and the console needs no application server.
> The optional web view adds a small built-in HTTP server but reuses the same engine."

### If they ask "show me a class you wrote"

Open `MarketInsightService.java` — it is self-contained and readable:

> "This service calculates the latest record, the latest complete week versus the
> previous complete week, the recent high and low, and the forecast and validation
> summaries. It is deliberately separate from the menu, so it can be unit-tested."

Then run the tests:

```fish
./tests/run_tests.sh
```

> "Those are framework-free tests — 40 checks covering normal, increasing,
> decreasing, unchanged, missing-week, stale, historical-label and
> insufficient-history cases."

---

# SCRIPT A — Teammate (continued)

## Results and close — 6:15 to 7:45

*(Stand centre again. Speak to the audience, not the screen.)*

> "So what did we actually deliver? We took a raw government price feed and turned it
> into a decision aid that is honest about what it knows."

> "For the series you just saw, the latest price is **7,693 rupees per quintal**,
> observed on 5 December and **ten days old** at the time of this presentation.
> That age is shown on screen — it is not hidden."

> "The app projects **7,222 rupees** for 7 to 13 December with the moving-average
> method, against **6,430** if we simply repeated last week. Because that target week
> has already ended, it labels the result a historical projection rather than
> pretending it is current. On the ten test weeks, the moving average's typical error
> was about **12 percent**. That is useful for direction, but it is not precise enough
> to guarantee a price."

> "The most important result is not a number. It is the behaviour: the system never
> calls stale data today's price, never fills missing days, never mixes two sources,
> and refuses to forecast when there are fewer than 30 weeks of history. When it does
> not know, it says so."

> "We are honest about the limitations. The forecast uses price history only — no
> weather, no arrivals, no policy or transport data. The validation window is ten
> weeks, not a full season. For Karnataka we had one verified source, so we do not
> claim a second-source comparison. And a forecast is an estimate, never a trading
> recommendation."

> "The natural next steps are more verified sources, regional-language output, and a
> full web or mobile front end. A read-only web view already exists; the next step is
> interaction, not a rewrite. The data and the logic are already separated, so the
> console can stay as the reliable core."

> "Thank you. We are happy to take questions."

---

# Q&A split

## The live-API question — rehearse this one

If someone says, "You could have connected an API instead of using a database,"
do **not** get defensive. The key distinction is:

- We **did** use the official Agmarknet API — to acquire the data.
- The app deliberately does **not** call it at run time.

**Teammate's short answer:**

> "We did use the official API to get the data. We chose not to make the
> demonstration depend on a live internet call, because the source is
> captcha-protected and rate-limited, and the app needs twelve months of history,
> not just one live price."

**Your technical answer:**

> "We did connect to the official Agmarknet 2.0 API — that is where the 12 months of
> data came from. The puller is resume-safe and completed 732 of 732 date-and-category
> requests with zero failures. But the app reads a verified offline copy at run time,
> on purpose. The endpoint is single-date only and captcha-protected, and the server
> allows roughly one request per minute; a full year is 732 requests, about ten hours.
> A live call would make the demo fragile and the results unreproducible, and it
> would still give us one date, not the history a forecast needs. Adding live mode is
> one loader class: it would tag records as `LIVE` instead of `OFFICIAL_DOWNLOADED`,
> and every downstream feature would work unchanged. For this project we prioritised
> reproducibility and provenance over a fragile live demo."

**If they push further:**

| Challenge | Answer |
|---|---|
| "Isn't the data stale?" | "It is a twelve-month snapshot ending 6 December 2026. The app prints the exact age of every record instead of pretending it is live. Staleness is visible, not hidden." |
| "Couldn't you just cache the API?" | "That is exactly what the SQLite database is — a verified local cache of the official API, so the demo and the validation are repeatable." |
| "Why not use the data.gov.in API directly?" | "That resource required a registered key; without one it returned HTTP 403. We used the official CSV export instead and cross-checked the Agmarknet pull against it at 99.9 percent." |
| "Can it be made live later?" | "Yes. The input layer is isolated. A live loader would produce the same `PriceRecord` objects with source type `LIVE`; history, coverage, forecasting and validation need no changes." |

## Teammate answers

**"Why does this matter to a farmer?"**
> "Because the decision is about when and where to sell. A price without its date and
> without a sense of accuracy can lead to a worse decision than no price at all. Our
> tool makes the age and the uncertainty visible."

**"Why a console app instead of a website?"**
> "The console is the reliable path for the demonstration and for low-resource
> machines: no server to configure, no database server, and no internet dependency at
> run time. We also deployed a read-only web view as a thin layer over the same Java
> engine, but the console stays primary because it cannot be affected by hosting or
> network problems."

**"What are the limitations?"**
> "Price history only, a ten-week validation window, and one verified Karnataka
> source. It is an estimate, not a recommendation, and it does not model weather,
> arrivals or policy."

**"What would you do next?"**
> "Add more verified sources, support regional languages, and build a simple front end
> for farmers or extension workers."

## You answer

**"How do you stop sources being mixed?"**
> "Every record has a series key of source, crop, market, variety, grade and unit.
> Every lookup, history, aggregation, forecast and metric filters to exactly one key.
> There is no cross-source concatenation or deduplication."

**"Why these three forecast methods?"**
> "They are interpretable and appropriate for short weekly series: a naive baseline is
> mandatory, a moving average captures recent level, and linear regression captures
> trend. A complex model would overfit ten test weeks and would be harder to defend."

**"What is MAPE?"**
> "Mean absolute percentage error — the average percentage gap between forecast and
> actual. On this series the moving average is 11.62 percent over the test weeks."

**"Why does regression lose to the naive baseline?"**
> "This series is volatile and the test window is short; a straight-line trend does
> not capture the spikes. We report that honestly rather than hiding the method that
> lost."

**"Why were 403 rows rejected?"**
> "The source itself publishes rows where the modal price is outside the min/max
> range. We store the raw rows for fidelity, then apply the same validation rules as
> the CSV loader and count them in the import summary."

**"Why only one source for Karnataka?"**
> "The data.gov.in all-India CSV contains no Karnataka rows, and the CEDA mirror could
> not be verified. The app reports the comparison as not applicable instead of
> inventing a second source."

**"How was the data verified?"**
> "The 12-month pull was checked against the government's own data.gov.in CSV:
> 5,124 of 5,127 overlapping prices were byte-identical, 99.9 percent. The three
> differences were intraday updates."

---

# If the live demo fails

**You:** stay calm, press `Ctrl+C`, switch to Terminal 2, and run the backup. It needs
no typing and prints the same sections.

**Teammate:** cover for 30 seconds with this line:

> "While the demo restarts, let me repeat what it will show: the latest price with its
> true age, the daily history with gaps preserved, a forecast from three methods, and
> the validation that tells us whether those methods actually beat a naive baseline."

If the database itself is missing, run CSV-only (`./run.sh --demo`) but **do not
quote its numbers** — it carries a SYNTHETIC banner. Use the saved output in
`output/demo_runs/` instead.

# Cue card

| Action | Key |
|---|---|
| Choose source | `1` |
| Choose crop | `1` |
| Choose market | `1` |
| Latest | `1` |
| History → next page → back | `2`, `n`, `q` |
| Coverage | `3` |
| Forecast / validation | `4` |
| Insight | `5` |
| Weekly → week 50 → back | `6`, `50`, `q` |
| Exit | `8` |
| Go back one level | `7` |

**Numbers:** 257,784 rows · 31/31 districts · 157 daily / 50 weekly observations ·
latest 7,693 on 5 Dec (10 days old) · forecast 7,222 vs naive 6,430 · MAE 848 vs
1,141 · MAPE 11.62% · week change +196.70 (+3.16%).
