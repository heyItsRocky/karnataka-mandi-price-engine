# PPT prompt — AI based Crop Recommendation System

Paste the block below into your AI slide tool (ChatGPT / Claude / Gamma). It is
self-contained: it carries the official topic name, the real project numbers and
an explicit honesty rule, so the deck cannot drift into claiming a recommender
that was not built.

Keep the official topic name on the title slide. Slide 4 states plainly what is
implemented (price intelligence) and what is proposed (the recommendation
layer), which is the honest framing and also the strongest viva position.

---

You are preparing an 11-slide, 16:9 college micro-project presentation. Write
slide titles, max 6 bullets per slide (max 10 words each), and 3–5 sentences of
speaker notes per slide. Academic tone, clean layout, dark-green accent, no
emojis, no stock photos of crops.

CONTEXT (use only these facts; never invent numbers)

- Official topic: "AI based Crop Recommendation System".
- Course: Object Oriented Programming with Java Lab (1BICL307B), 3rd semester,
  B.E. CSE (IoT & Cybersecurity including Blockchain Technology), Bangalore
  Institute of Technology (Autonomous, affiliated to VTU), academic year 2026–27.
- Team: Rakshith [USN 1], Vaishnavi S [USN 2]. Guide: Prof. C T Praveen Chandra,
  Assistant Professor, Dept. of CSE (ICB). Submission: 15 December 2026.
- What was actually built: a standalone Java 25 console application plus a
  read-only web demo. It loads official Karnataka mandi price records and, for
  one chosen series (source + crop + market + variety + grade + unit), shows the
  latest observation, weekly history, and a short-horizon price forecast. The
  recommendation layer (which crop to sow) is future work on top of this price
  intelligence — say so explicitly; do not claim it is implemented.
- Data: Agmarknet 2.0 API (official), 2025-12-06 to 2026-12-06, 257,784 stored
  rows; 257,381 accepted at load, 403 rejected by price-invariant rules;
  31 districts, 150 markets, 143 commodities, 3,904 series, 1,273 forecast-ready.
- Demo series: Alasande Gram at APMC Hubballi (Dharwad); 157 daily observations,
  50 ISO weeks; latest ₹7,693/quintal on 2026-12-05; weekly mean ₹6,430.2.
- Methods: naive baseline, moving average (k=3), linear regression; weekly
  aggregation from actual observation dates only (missing weeks stay missing);
  last 20% of weeks held out as backtest; the method with the lowest backtest
  MAE forecasts the next ISO week.
- Results: MAE ₹848.42 vs naive ₹1,141.32; RMSE ₹978.36; MAPE 11.62%.
- Honesty rules: the target week 7–13 Dec 2026 is already past, so the app
  labels the output a "historical projection"; forecasts are estimates, not
  trading advice; synthetic/test data is never used for reported numbers.
- Tech: Java 25, no external runtime dependency for the console; web demo uses
  the JDK's built-in HTTP server, vanilla JS and Chart.js; SQLite dataset;
  deployed on Railway; repository github.com/heyItsRocky/karnataka-mandi-price-engine.

SLIDES

1. Title — official topic name; course code; team names with [USN 1] and
   [USN 2]; guide; department and institute; 15 December 2026.
2. Agenda — problem, data, method, architecture, results, demo, limits, future work.
3. Problem — mandi price data is scattered, irregular and stale; a record
   downloaded today may describe a price weeks old; readers misread it.
4. Objective and scope — aim: an AI-based crop advisory; implemented: the
   price-intelligence module (lookup + short-horizon forecast); proposed: the
   recommendation layer. One slide, two columns: "Implemented" / "Proposed".
5. Data and integrity — official source; coverage and counts; 403 rejects;
   sources and series never mixed; no fabricated dates or weeks.
6. Architecture — console as primary interface, web demo as read-only view,
   one shared engine (PriceService, ForecastService, MetricsCalculator);
   one-series-at-a-time rule drawn as a simple diagram.
7. Method — ISO weekly aggregation from observation dates; three forecast
   methods; last-20% backtest; lowest MAE wins; target = next ISO week.
8. Results — the numbers above in one table; MAE vs naive comparison; plain
   sentence: the moving average beats the naive baseline by ~26% on this series.
9. Demo — four screenshot placeholders: console forecast, overview page,
   series explorer, district coverage; live URL and repo URL.
10. Limitations and future work — single series at a time; 12-month history;
    point forecasts without intervals; recommendation layer needs agronomic,
    soil and weather features; more sources and longer history.
11. Conclusion and Q&A — what was delivered, what was measured, what comes next;
    references: Agmarknet 2.0 API, data.gov.in mandi dataset.

Make the deck skimmable: one idea per slide, numbers in a table on slide 8, and
speaker notes that explain every number in plain language.
