# Viva — how the system is built (frontend, backend, deployment)

Short answers, in the order an invigilator usually asks. Numbers here are the verified
ones; nothing is rounded up.

## 60-second answer (say this first)

"The project is a Java engine that turns official Karnataka mandi price records into a
latest-price view, a weekly history and a short-horizon forecast for one market series
at a time. The console application is the primary interface. The same engine also backs
a read-only website: a Java HTTP server exposes JSON endpoints, and four static pages
consume them. Nothing is computed twice — the web layer calls the same `PriceService`,
`ForecastService` and `MetricsCalculator` classes as the console. It ships as a
multi-stage Docker image and runs on Railway, with a `/healthz` probe."

## Backend

| Question | Answer |
|---|---|
| Language / runtime | Java 25, plain `javac`, no build tool, no framework |
| HTTP server | the JDK's built-in `com.sun.net.httpserver.HttpServer` — no Spring, no Tomcat |
| Threading | fixed pool of 4 handler threads; the dataset is read-only, so no locking |
| Routing | one `HttpServer` context per path: `/healthz`, `/api/meta`, `/api/series`, `/api/history`, `/api/insight`, `/api/districts`, `/api/commodities`, and `/` for static files |
| JSON | a small hand-written writer (`Json.java`) for maps, lists, strings, numbers, dates; NaN/Infinity become `null` because JSON cannot represent them |
| Database | SQLite via the bundled `sqlite-jdbc` driver; `PreparedStatement` with parameters, never string concatenation |
| Startup | all 257,381 accepted rows are loaded once and grouped by `SeriesKey`; the API then answers from memory |
| Why in memory | 257k rows is small; grouping once turns every request into a lookup plus a sort, so no query runs per page view |
| One-series rule | a `SeriesKey` is source + crop + market + variety + grade + unit; the API can only address one key at a time, so two markets can never be averaged together |
| Validation | `PriceRecord` rejects impossible prices (min ≤ modal ≤ max, positive values) at load; 403 source-side violations are stored raw and filtered, and the count is reported |

Request flow for one page view:

```
browser → GET /api/series?q=tomato&limit=50
        → WebServer.handleSeries → WebData.search (in-memory filter + page)
        → Json.write → application/json
```

## Forecast engine

1. Observations are grouped into ISO weeks **by observation date**, not by download
   date; a week with no observation stays missing.
2. Three methods: naive (last observed week), moving average (k = 3), linear regression
   on week index.
3. The last 20 % of observed weeks are held out; each method is scored on them.
4. The method with the lowest backtest MAE is used for the target week — the next ISO
   week after the final observed week.
5. If that week is already in the past, the output is labelled a **historical
   projection**, which is the case today (target 7–13 Dec 2026).

Key result on Alasande Gram @ APMC Hubballi: MAE ₹848.42 for the moving average vs
₹1,141.32 for the naive baseline, RMSE ₹978.36, MAPE 11.62 %, 10 walk-forward test weeks.

## Frontend

| Question | Answer |
|---|---|
| Stack | static HTML + CSS + vanilla JavaScript; no React, no bundler, no npm at runtime |
| Why no framework | four pages and eight endpoints do not justify a build step; the browser loads plain files the Java server already serves |
| Pages | Overview `/`, Explore series `/explore.html`, Districts `/districts.html`, About `/about.html` |
| Shared code | `web/site.js` — fetch wrapper, number/date formatting, HTML escaping, nav highlighting, debounce |
| Data loading | `fetch()` against the same origin; each page requests only what it shows |
| Search | typing is debounced 250 ms, then `GET /api/series?q=…`; filtering and paging happen on the server, 50 rows per page, `limit` capped at 200 |
| Charts | Chart.js is vendored in `web/vendor/` and drawn on a `<canvas>` with a text alternative (`role="img"` + label) |
| Deep links | the explorer writes filters into the query string; the overview reads `?id=` to open a specific series |
| Safety | every value inserted into HTML passes through an escape function; no `innerHTML` with raw API text |
| Accessibility | labelled inputs, `aria-current` on the active nav item, `role="status"` live region for result counts, tables with `<th scope="col">` |
| Performance | one API call per interaction, sub-second on the free tier; no client-side copy of the dataset |

The frontend never computes a forecast. It only renders JSON that the Java engine
produced, which is why the website and the console always agree.

## Deployment

- **Image**: multi-stage `Dockerfile` — JDK stage compiles (`javac -Xlint:all`), a curl
  stage downloads the 69 MB database from the GitHub Release and verifies its SHA-256,
  the JRE stage copies classes, driver, `web/` and the database.
- **Runtime**: `WebMain` reads `PORT` (Railway sets it), falls back to 8080; the
  container runs with `-Xmx300m`.
- **Health**: `/healthz` returns `ok`; `railway.json` points the platform probe at it,
  with 3 restarts on failure.
- **Deploy**: `railway redeploy --from-source` pulls the latest `main` commit; plain
  `redeploy` would rebuild the previous image, so `--from-source` matters.
- **Rollback**: branch `backup/pre-ui` / tag `backup-pre-ui` (commit `6c411c9`) is the
  pre-UI build; Railway can also redeploy the older deployment in one click.
- **Secrets**: none in the image; the database is public data, the repository is public,
  and the Railway token lives only in the local CLI config.

## Likely questions, short answers

**"Why not Spring Boot?"** The whole backend is eight handlers and one in-memory index.
Spring would add a dependency tree and startup cost for no feature we need; the JDK
server is enough and keeps the build to `javac`.

**"Why not React?"** No build step, no node_modules, four pages. Vanilla JS with a shared
helper file is smaller and easier to defend; the trade-off is manual DOM updates, which
is fine at this size.

**"How does search scale to 3,904 series?"** The filter is a linear scan of an in-memory
list — about 3,900 comparisons, microseconds. If it grew to millions, the next step is an
index by district/crop, not a different database.

**"How do you stop two markets being mixed?"** `SeriesKey` includes market, variety,
grade and unit; every API takes an id that resolves to exactly one key. There is no
endpoint that averages across keys.

**"Why MAE and not accuracy?"** Price is continuous; accuracy is a classification
metric. MAE is in rupees, so it is directly interpretable, and MAPE gives a relative
error for comparison across price levels.

**"What about missing weeks?"** They stay missing. The weekly table shows only observed
weeks, the chart does not interpolate, and the forecast target is the next calendar week
after the last observed one.

**"Where is the AI?"** The current build is the price-intelligence layer: three
statistical forecasters selected by a held-out backtest. The recommendation layer —
which crop to sow — is future work that would consume these price signals plus
agronomic, soil and weather features. We do not claim it is implemented.

**"What was hardest?"** Data integrity: the same crop appears under several varieties,
grades and units, and source rows can violate min ≤ modal ≤ max. Separating series and
rejecting impossible rows without silently dropping data was most of the work.

**"What would you change with more time?"** Prediction intervals instead of point
forecasts, more than 12 months of history, a second independent source for cross-checks,
and the recommendation model on top.

## 30-second demo path

1. Overview: "latest record for Alasande Gram at Hubballi — ₹7,693 on 5 Dec, 10 days old;
   the banner says historical projection because the target week has passed."
2. Explore: type `tomato`, pick Kolar — "all 46 tomato series, filterable by district and
   forecast-ready, 50 per page from the server."
3. Districts: "31 districts, 150 markets; Mysuru has the most rows."
4. Console: `./run.sh --demo …` — "same numbers, same engine, no browser."
