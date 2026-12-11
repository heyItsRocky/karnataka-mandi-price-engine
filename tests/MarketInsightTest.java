import cropprice.MarketInsightService;
import cropprice.MarketInsightService.Direction;
import cropprice.MarketInsightService.Insight;
import cropprice.MarketInsightService.RecentRange;
import cropprice.MarketInsightService.WeekMovement;
import cropprice.PriceRecord;
import cropprice.PriceService;
import cropprice.SeriesKey;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Lightweight, framework-free tests for the Market Insight Summary.
 *
 * <p>The project has no test framework, so this is a plain Java program: every check
 * prints PASS or FAIL and the exit code is non-zero if anything failed. The run date is
 * pinned to a Monday so "fully elapsed weeks" are deterministic.
 *
 * <p>Run with {@code tests/run_tests.sh}. Records are constructed in memory, so the tests
 * never touch the CSV or SQLite input paths.
 */
public final class MarketInsightTest {

    private static final LocalDate RUN = LocalDate.of(2026, 12, 7); // Monday
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        normalSeries();
        increasingSeries();
        decreasingSeries();
        unchangedSeries();
        missingWeekBetweenLatestWeeks();
        staleLatestObservation();
        historicalProjectionLabel();
        insufficientHistory();
        emptyDataset();
        zeroPreviousWeekAverage();
        percentageWithoutIntegerDivision();

        System.out.println();
        System.out.println("passed=" + passed + " failed=" + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ---------------------------------------------------------------- scenarios

    /** 1. Normal series with three complete weeks; latest vs previous movement. */
    private static void normalSeries() {
        List<PriceRecord> records = new ArrayList<>();
        week(records, "2026-11-16", 100);
        week(records, "2026-11-23", 110);
        week(records, "2026-11-30", 120);
        MarketInsightService service = service(records);
        SeriesKey key = records.get(0).key();

        Insight insight = service.insight(key).orElseThrow();
        check(insight.completeWeeks() == 3, "normal: three complete ISO weeks detected");
        check(insight.latest().modalPrice() == 120.0
                && insight.latest().date().equals(LocalDate.parse("2026-12-06")),
                "normal: latest observation is the last day of the last complete week");
        check(insight.ageDays() == 1, "normal: data age is 1 calendar day (12-06 to 12-07)");

        WeekMovement movement = insight.movement().orElseThrow();
        check(movement.direction() == Direction.INCREASED, "normal: direction INCREASED");
        check(close(movement.absoluteChange(), 10.0), "normal: absolute change = +10.00");
        check(close(movement.percentageChange(), 10.0 / 110.0 * 100.0),
                "normal: percentage change = (10/110)*100");
        check(movement.latest().monday().equals(LocalDate.parse("2026-11-30"))
                && movement.previous().monday().equals(LocalDate.parse("2026-11-23")),
                "normal: compares the two latest consecutive complete weeks");

        RecentRange range = insight.recentRange().orElseThrow();
        check(close(range.highest().modalPrice(), 120.0)
                && range.highest().date().equals(LocalDate.parse("2026-11-30")),
                "normal: highest daily modal 120.00 on 2026-11-30");
        check(close(range.lowest().modalPrice(), 100.0)
                && range.lowest().date().equals(LocalDate.parse("2026-11-16")),
                "normal: lowest daily modal 100.00 on 2026-11-16");
        check(range.weeksUsed() == 3
                && range.periodStart().equals(LocalDate.parse("2026-11-16"))
                && range.periodEnd().equals(LocalDate.parse("2026-12-06")),
                "normal: recent-range period stated as 2026-11-16..2026-12-06");
    }

    /** 2. Increasing prices: 100 -> 150. */
    private static void increasingSeries() {
        List<PriceRecord> records = new ArrayList<>();
        week(records, "2026-11-23", 100);
        week(records, "2026-11-30", 150);
        WeekMovement m = service(records).insight(records.get(0).key()).orElseThrow()
                .movement().orElseThrow();
        check(m.direction() == Direction.INCREASED, "increasing: direction INCREASED");
        check(close(m.absoluteChange(), 50.0), "increasing: absolute change = +50.00");
        check(close(m.percentageChange(), 50.0), "increasing: percentage change = +50.00%");
    }

    /** 3. Decreasing prices: 200 -> 150. */
    private static void decreasingSeries() {
        List<PriceRecord> records = new ArrayList<>();
        week(records, "2026-11-23", 200);
        week(records, "2026-11-30", 150);
        WeekMovement m = service(records).insight(records.get(0).key()).orElseThrow()
                .movement().orElseThrow();
        check(m.direction() == Direction.DECREASED, "decreasing: direction DECREASED");
        check(close(m.absoluteChange(), -50.0), "decreasing: absolute change = -50.00");
        check(close(m.percentageChange(), -25.0), "decreasing: percentage change = -25.00%");
    }

    /** 4. Unchanged prices: 100.25 -> 100.25. */
    private static void unchangedSeries() {
        List<PriceRecord> records = new ArrayList<>();
        week(records, "2026-11-23", 100.25);
        week(records, "2026-11-30", 100.25);
        WeekMovement m = service(records).insight(records.get(0).key()).orElseThrow()
                .movement().orElseThrow();
        check(m.direction() == Direction.UNCHANGED, "unchanged: direction UNCHANGED");
        check(close(m.absoluteChange(), 0.0), "unchanged: absolute change = 0.00");
        check(close(m.percentageChange(), 0.0), "unchanged: percentage change = 0.00%");
    }

    /** 5. A missing week between the two latest complete weeks: no comparison is invented. */
    private static void missingWeekBetweenLatestWeeks() {
        List<PriceRecord> records = new ArrayList<>();
        week(records, "2026-11-16", 100);
        // 2026-11-23 has no observations at all
        week(records, "2026-11-30", 120);
        Insight insight = service(records).insight(records.get(0).key()).orElseThrow();
        check(insight.completeWeeks() == 2, "missing week: two complete weeks are present");
        check(insight.movement().isEmpty(),
                "missing week: no movement across a calendar gap (never treated as zero)");
        check(insight.recentRange().isPresent(),
                "missing week: recent range still computed from observed weeks");
    }

    /** 6. Stale latest observation: age is reported, not hidden. */
    private static void staleLatestObservation() {
        List<PriceRecord> records = new ArrayList<>();
        week(records, "2026-01-05", 500);
        Insight insight = service(records).insight(records.get(0).key()).orElseThrow();
        check(insight.latest().date().equals(LocalDate.parse("2026-01-11")),
                "stale: latest observation date is 2026-01-11");
        check(insight.ageDays() == 330, "stale: data age reported as 330 calendar days");
        check(insight.ageDays() > 30, "stale: age exceeds the 30-day current-price threshold");
        check(!insight.forecast().available(),
                "stale: one week is not enough for a forecast");
    }

    /**
     * 7. The target week label follows the injected run date, not the machine clock.
     * The last observed week ends 2026-12-06, so the target is 2026-12-07..13.
     */
    private static void historicalProjectionLabel() {
        List<PriceRecord> records = new ArrayList<>();
        LocalDate monday = LocalDate.parse("2026-05-04");
        for (int i = 0; i < 31; i++) {
            week(records, monday.plusWeeks(i).toString(), 100.0 + i);
        }

        Insight current = service(records, LocalDate.parse("2026-12-07"))
                .insight(records.get(0).key()).orElseThrow();
        check(current.forecast().available(), "label: forecast is available with 31 weeks");
        check(!current.forecast().forecasts().get(0).targetInPast()
                        && !current.forecast().historicalProjection(),
                "label: target week containing the run date is current, not historical");

        Insight sunday = service(records, LocalDate.parse("2026-12-13"))
                .insight(records.get(0).key()).orElseThrow();
        check(!sunday.forecast().historicalProjection(),
                "label: target week is still current on its Sunday");

        Insight after = service(records, LocalDate.parse("2026-12-15"))
                .insight(records.get(0).key()).orElseThrow();
        check(after.forecast().forecasts().get(0).targetInPast()
                        && after.forecast().historicalProjection(),
                "label: 15 December marks 2026-12-07..13 as a historical projection");
    }

    /** 8. Insufficient history for a forecast, while validation still uses real weeks. */
    private static void insufficientHistory() {
        List<PriceRecord> records = new ArrayList<>();
        week(records, "2026-11-16", 100);
        week(records, "2026-11-23", 105);
        week(records, "2026-11-30", 110);
        Insight insight = service(records).insight(records.get(0).key()).orElseThrow();
        check(!insight.forecast().available(), "insufficient: forecast is refused");
        check(insight.forecast().weeksObserved() == 3
                && insight.forecast().minWeeks() == 30,
                "insufficient: 3 of 30 required weekly observations reported");
        check(insight.forecast().forecasts().isEmpty(), "insufficient: no forecast values are invented");
        check(!insight.metrics().isEmpty(),
                "insufficient: validation metrics still come from the real weeks");
        check(insight.metrics().stream().allMatch(m -> m.testCount() == 1),
                "insufficient: each method reports its single true test point");
    }

    /** 9. Empty dataset: the insight is empty rather than fabricated. */
    private static void emptyDataset() {
        SeriesKey key = rec("2026-11-16", 100).key();
        Optional<Insight> insight = new MarketInsightService(
                new PriceService(List.of()), RUN, 30).insight(key);
        check(insight.isEmpty(), "empty: no insight is produced for an empty dataset");
    }

    /** 10. Zero previous-week average: the percentage is undefined, not infinite. */
    private static void zeroPreviousWeekAverage() {
        List<PriceRecord> records = new ArrayList<>();
        week(records, "2026-11-23", 0.0);
        week(records, "2026-11-30", 100.0);
        WeekMovement m = service(records).insight(records.get(0).key()).orElseThrow()
                .movement().orElseThrow();
        check(close(m.absoluteChange(), 100.0), "zero previous: absolute change = +100.00");
        check(Double.isNaN(m.percentageChange()),
                "zero previous: percentage change is NaN (undefined), never infinite");
        check(m.direction() == Direction.INCREASED, "zero previous: direction INCREASED");
    }

    /** Extra: percentage is computed in floating point, not integer arithmetic. */
    private static void percentageWithoutIntegerDivision() {
        List<PriceRecord> records = new ArrayList<>();
        week(records, "2026-11-23", 12.5);
        week(records, "2026-11-30", 15.0);
        WeekMovement m = service(records).insight(records.get(0).key()).orElseThrow()
                .movement().orElseThrow();
        check(close(m.percentageChange(), 20.0),
                "floating point: 12.50 -> 15.00 is exactly +20.00% (no integer division)");
    }

    // ---------------------------------------------------------------- helpers

    private static MarketInsightService service(List<PriceRecord> records) {
        return service(records, RUN);
    }

    private static MarketInsightService service(List<PriceRecord> records, LocalDate runDate) {
        return new MarketInsightService(new PriceService(records), runDate, 30);
    }

    /** Seven daily observations (Monday..Sunday) all at {@code modal}. */
    private static void week(List<PriceRecord> into, String monday, double modal) {
        LocalDate start = LocalDate.parse(monday);
        for (int i = 0; i < 7; i++) {
            into.add(rec(start.plusDays(i).toString(), modal));
        }
    }

    private static PriceRecord rec(String date, double modal) {
        return new PriceRecord(
                "TESTSRC", "OFFICIAL_DOWNLOADED",
                "TestCrop", "TestMarket", "", "",
                "Local", "Other",
                LocalDate.parse(date),
                Math.max(0.0, modal - 5.0), modal + 5.0, modal,
                "Rs/quintal");
    }

    private static boolean close(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    private static void check(boolean ok, String label) {
        if (ok) {
            passed++;
            System.out.println("PASS  " + label);
        } else {
            failed++;
            System.out.println("FAIL  " + label);
        }
    }
}
