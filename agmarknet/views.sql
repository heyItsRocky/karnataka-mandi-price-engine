-- District-wise report views for the AGMARKNET mandi price database.
-- Apply once:  sqlite3 karnataka.db < views.sql
-- Drop all:    DROP VIEW IF EXISTS v_district_daily, v_district_latest,
--                     v_commodity_monthly, v_market_summary, v_coverage;

-- 1. District-wise daily prices: one row per district / date / commodity.
--    Modal is the mean of the market-level modal prices; min/max span all markets.
--    Prices are averaged inside a unit, so each unit forms its own series.
CREATE VIEW IF NOT EXISTS v_district_daily AS
SELECT date,
       state,
       district,
       commodity,
       price_unit,
       COUNT(*)                          AS market_observations,
       COUNT(DISTINCT market)            AS markets,
       ROUND(AVG(min_price), 2)          AS avg_min_price,
       ROUND(AVG(max_price), 2)          AS avg_max_price,
       ROUND(AVG(modal_price), 2)        AS avg_modal_price,
       ROUND(MIN(min_price), 2)          AS lowest_price,
       ROUND(MAX(max_price), 2)          AS highest_price,
       ROUND(SUM(arrivals), 2)           AS total_arrivals,
       MIN(arrival_unit)                 AS arrival_unit
  FROM prices
 WHERE price_unit = 'Rs./Quintal'
 GROUP BY date, state, district, commodity, price_unit;

-- 2. Latest-day snapshot per district: the freshest district-wise table,
--    ready to paste into a report.
CREATE VIEW IF NOT EXISTS v_district_latest AS
SELECT *
  FROM v_district_daily
 WHERE date = (SELECT MAX(date) FROM prices);

-- 3. Monthly district averages: the 12-month history rolled up per district.
CREATE VIEW IF NOT EXISTS v_commodity_monthly AS
SELECT SUBSTR(date, 1, 7)                AS month,
       state,
       district,
       commodity,
       price_unit,
       COUNT(DISTINCT date)              AS trading_days,
       COUNT(DISTINCT market)            AS markets,
       ROUND(AVG(min_price), 2)          AS avg_min_price,
       ROUND(AVG(max_price), 2)          AS avg_max_price,
       ROUND(AVG(modal_price), 2)        AS avg_modal_price
  FROM prices
 WHERE price_unit = 'Rs./Quintal'
 GROUP BY month, state, district, commodity, price_unit;

-- 4. Market summary: how much each market contributes (for coverage checks).
CREATE VIEW IF NOT EXISTS v_market_summary AS
SELECT district,
       market,
       market_category,
       COUNT(*)                          AS observations,
       COUNT(DISTINCT date)              AS trading_days,
       COUNT(DISTINCT commodity)         AS commodities,
       MIN(date)                         AS first_date,
       MAX(date)                         AS last_date,
       ROUND(AVG(modal_price), 2)        AS avg_modal_price
  FROM prices
 GROUP BY district, market, market_category;

-- 5. Coverage: rows per date - spot gaps in the 12-month pull at a glance.
CREATE VIEW IF NOT EXISTS v_coverage AS
SELECT date,
       COUNT(*)                          AS rows,
       COUNT(DISTINCT district)          AS districts,
       COUNT(DISTINCT market)            AS markets,
       COUNT(DISTINCT commodity)         AS commodities
  FROM prices
 GROUP BY date
 ORDER BY date;
