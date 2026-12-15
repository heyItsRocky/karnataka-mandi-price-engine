# Presentation Runbook — 15 December 2026

Everything below is already verified on this machine. Run the three checks in §0
the day before; if they pass, the demo cannot fail on presentation day.

---

## 0. The day before — 5-minute pre-flight

```fish
cd "$HOME/Projects/Java Project"

./run.sh --demo --mandi-db agmarknet/karnataka.db \
  --demo-crop "Alasande Gram" --demo-market "APMC Hubballi" \
  > /tmp/rehearsal.txt 2>&1
echo "DEMO EXIT=$status"             # must print 0

./tests/run_tests.sh > /tmp/tests.txt 2>&1
echo "TEST EXIT=$status"             # must print 0
tail -1 /tmp/tests.txt               # must print passed=40 failed=0

python3 agmarknet/verify.py > /tmp/verify.txt 2>&1
echo "VERIFY EXIT=$status"           # must print 0
tail -2 /tmp/verify.txt              # must contain ALL CHECKS PASSED

# optional web check
curl -fsS https://web-production-cc7b9721.up.railway.app/healthz
# must print: ok
```

If all checks pass, stop preparing. Do not change code after this check.

**Last pre-flight: 14 December 2026, 21:34 IST — all green.** Demo exit 0, tests
`passed=40 failed=0`, `verify.py` ALL CHECKS PASSED, `/healthz` → `ok`. The report was
converted to DOCX and PDF after this run; no application code changed. Repeat §0 on the
presentation laptop in the morning.

**Morning check, 15 December 2026, 07:55 IST:** console demo exit 0 (309 lines, no
`SYNTHETIC` banner, historical-projection label present), tests `passed=40 failed=0`,
live `/healthz` → `ok`. The pre-UI build is preserved on GitHub as branch
`backup/pre-ui` and tag `backup-pre-ui` (commit `6c411c9`).

### If you present on a different laptop

Copy these, not just the git clone:

- the whole project folder
- `agmarknet/karnataka.db` (69 MB — it is gitignored, so a clone will **not** have it)
- `lib/sqlite-jdbc-3.54.1.0.jar`
- a JDK 17 or newer

Test the three commands above on that laptop **before** the presentation.

---

## 1. The live demo — recommended (about 6 minutes)

Start it:

```bash
cd "$HOME/Projects/Java Project"
./run.sh --mandi-db agmarknet/karnataka.db
```

Type these three choices to reach the series:

```text
1     # source: AGMARKNET
1     # crop:   Alasande Gram
1     # market: APMC Hubballi
```

The app now shows the operations menu. Do these in order:

| Type | Screen | Say this |
|---|---|---|
| `1` | Latest available record | "The newest observation is 5 December, modal price 7,693 rupees per quintal. The app reports its true age — ten days — instead of calling it today's price." |
| `2` | Historical prices | "157 daily observations, newest last, 20 rows per page. Missing dates stay missing; nothing is interpolated." Press `n` once to show page 2, then `q`. |
| `3` | Source coverage | "It calculates coverage from actual observation dates. For Karnataka there is only one verified source, so the cross-source verdict is correctly 'not applicable' rather than guessed." |
| `4` | Forecast and validation | "Target is the next ISO week, 7–13 December. Naive says 6,430; moving average says 7,222; regression says 6,402. Validation is chronological, one week ahead, per series: the moving average beats the naive baseline by 293 MAE; regression does not." |
| `5` | Market insight summary | "Latest complete week averaged 6,430.20 against 6,233.50 the week before — up 196.70, or 3.16 percent. Recent high was 9,522 on 20 November; low 4,292 on 3 December." |
| `6` | Weekly summary | "Every observed ISO week is listed. Type a week number to drill into its seven days." Type `50`, press Enter, show the daily rows, then `q`. |
| `8` | Exit | "That is the complete pipeline: source-specific load, latest record with age, history, coverage, forecast, validation and insight." |

### Exact rehearsal input

To practise the whole path non-stop:

```bash
printf '1\n1\n1\n1\n2\nq\n3\n4\n5\n6\n50\nq\n8\n' \
  | ./run.sh --mandi-db agmarknet/karnataka.db | less
```

---

## 2. Backup demo — 30 seconds, zero typing

If the live menu goes wrong, press `Ctrl+C` and run:

```bash
./run.sh --demo --mandi-db agmarknet/karnataka.db \
  --demo-crop "Alasande Gram" --demo-market "APMC Hubballi"
```

It prints the same sections with the same fixed series and exits by itself.
Capture it if asked for evidence:

```bash
./run.sh --demo --mandi-db agmarknet/karnataka.db \
  --demo-crop "Alasande Gram" --demo-market "APMC Hubballi" \
  | tee output/demo_runs/demo_presentation_$(date +%F).txt
```

---

## 2.5 Live web view — optional, same engine

**URL:** <https://web-production-cc7b9721.up.railway.app>

This is a read-only browser view built from the same `PriceService`,
`MarketInsightService`, `ForecastService` and `MetricsCalculator` classes as the
console. It is useful if the projector shows a browser more clearly than a
terminal, but it is **not** the primary demo.

- Railway's free plan sleeps after 5–10 minutes idle. Open the URL once before
  you start speaking; the first request after sleep takes about a minute.
- The page defaults to Alasande Gram / APMC Hubballi. It shows the latest
  observation, daily and weekly chart, forecast, validation metrics and weekly
  table.
- Second build of the site (15 December 2026) adds three pages on the same API:
  **Explore series** (`/explore.html`) searches all 3,904 series with district,
  commodity and forecast-ready filters plus paging; **Districts**
  (`/districts.html`) shows all 31 districts with row/market/series counts and a
  top-12 chart; **About the data** (`/about.html`) explains provenance and the
  forecast method. The overview page is unchanged apart from the nav bar.
- Rollback if the new pages misbehave: the old single-page build is GitHub branch
  `backup/pre-ui` / tag `backup-pre-ui` (commit `6c411c9`). In Railway:
  Deployments → the deployment built from `6c411c9` → Redeploy. Locally:
  `git switch backup/pre-ui && ./serve.sh --port 8080`. The console demo in §2 is
  unaffected either way.
- Verified 11 December 2026 against the console: ₹7,693 latest, +196.70
  (+3.16 %) week over week, moving average ₹7,221.79, MAE ₹848.42, 257,381
  records. On 15 December it will show age 10 days and the historical-projection
  banner, matching the console.
- If the URL does not load, do not troubleshoot it on stage. Switch to the
  console demo or the scripted backup in §2.
- Local fallback on the presentation laptop:

  ```bash
  ./serve.sh --mandi-db agmarknet/karnataka.db --port 8080
  ```

  Then open <http://localhost:8080>. This needs no network.

---

## 3. Numbers to have on the tip of your tongue

| Question | Answer |
|---|---|
| Rows in the database | 257,784 (PMY 235,941 + SMY 21,843) |
| Records the app accepts | 257,381; 403 rejected by price-invariant rules |
| Coverage | 2025-12-06 → 2026-12-06, 366 days, 13 calendar months |
| Districts / markets | 31 of 31 districts; 150 markets with data |
| Commodities / varieties | 143 / 302 |
| Fetch result | 732 of 732 date × category pairs, 0 failed |
| QA | 17 checks PASS, 0 FAIL; one documented warning (403 source-side rows) |
| Independent check | 5,124 of 5,127 overlapping prices byte-identical vs data.gov.in (99.9 %) |
| Selected series | Alasande Gram @ APMC Hubballi, 157 daily / 50 weekly observations |
| Forecast target | 2026-12-07 → 2026-12-13 (labelled a historical projection on 15 Dec) |
| Best method on this series | Moving average (k=3): MAE 848.42, MAPE 11.62 %, beats naive by 292.90 |
| Code size | 19 classes (15 core + 4 web), about 3,200 lines, plain `javac`/`java` |

---

## 4. If something breaks

**`javac: command not found`**

```bash
JAVAC=~/.local/opt/jdk-25/bin/javac \
JAVA=~/.local/opt/jdk-25/bin/java \
./run.sh --demo --mandi-db agmarknet/karnataka.db
```

**Database missing**

Copy `agmarknet/karnataka_final_2026-12-06.db` to `agmarknet/karnataka.db`.
If neither exists, run CSV-only (`./run.sh --demo`) — it works, but the banner says
SYNTHETIC, so do **not** quote its numbers.

**Text wraps on the projector**

Maximise the terminal, reduce font size until the widest table fits, or run the
backup demo and scroll one section at a time.

**A demo choice goes to the wrong screen**

Press `7` to go back one level, or `8` to exit and start again. Nothing is modified
on disk by normal use.

**The live web URL is slow or shows a Railway error**

The free service sleeps when idle. Wait up to a minute and refresh once. If it still
fails, stop using it and switch to the console; do not debug the deployment on stage.
The local `./serve.sh` command in §2.5 is the offline fallback.

---

## 5. Questions they will ask

**"Why is the console the main demo if there is a website?"**
The console is the reliable path: it needs only a JDK and the local data files, so it
works with no network and no cold start. The web page is a read-only view built on the
same Java engine for convenience; it does not duplicate or re-implement any analysis.

**"Is the data real?"**
Yes. It was pulled from the official Agmarknet 2.0 API on 6 December 2026 and
independently diffed against the government's data.gov.in CSV: 99.9 % byte-identical
prices. The synthetic files are never used for report numbers.

**"Why only one source for Karnataka?"**
The data.gov.in all-India CSV contains no Karnataka rows, and the CEDA mirror could
not be verified. The app reports "not applicable" rather than pretending to compare.

**"Why were 403 rows rejected?"**
Agmarknet itself publishes rows where modal is outside min/max. They are stored raw
for fidelity, then filtered by the same validation rules as the CSV loader and counted
in the import summary.

**"How accurate is the forecast?"**
On this series the moving average has MAE 848.42 and MAPE 11.62 % over 10 test weeks,
against 1,141.32 for the naive baseline. It is an estimate on a short window, not a
trading recommendation.

**"Why does the app say 'latest available record' and not 'today's price'?"**
Because the newest observation is 5 December and the presentation is on 15 December.
That is ten days, and because the forecast target week has also passed, the app labels
the result a historical projection. The age and the label are printed explicitly so
stale data cannot be mistaken for a live price.

---

## 6. Do not do these

- Do not run `python3 agmarknet/puller.py` — a full pull is a ~10-hour rate-limited job.
  Use `--status` only.
- Do not quote any number from a run that shows the `SYNTHETIC` banner.
- Do not say the forecast is a guarantee or a recommendation.
- Do not claim a Karnataka cross-source comparison; that comparison is not applicable.
- Do not edit code or the report after the pre-flight passes.
