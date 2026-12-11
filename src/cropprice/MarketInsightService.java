package cropprice;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Calculations for the Market Insight Summary of a single series.
 *
 * <p>This class produces domain values only; all console formatting lives in
 * {@link ConsoleMenu}. Every figure is derived from the same {@link PriceService#history}
 * list of exactly one {@link SeriesKey}, so records from another source, crop, market,
 * variety, grade or unit can never be mixed in.
 *
 * <p>Weekly movement compares only <em>fully elapsed</em> ISO weeks (Sunday before the run
 * date) and only when the two latest complete weeks are calendar-adjacent. Missing weeks
 * stay missing: they are never filled, never treated as zero, and never compared across.
 */
public final class MarketInsightService {

    /** Direction of the week-over-week average modal price movement. */
    public enum Direction {
        INCREASED,
        DECREASED,
        UNCHANGED
    }

    /** Two consecutive complete ISO weeks and their movement. */
    public record WeekMovement(
            WeekPoint latest,
            WeekPoint previous,
            double absoluteChange,
            double percentageChange,
            Direction direction) {
    }

    /** One daily observation pinning an extreme of the recent range. */
    public record RangePoint(LocalDate date, double modalPrice) {
    }

    /** Highest and lowest daily modal price over a stated set of complete weeks. */
    public record RecentRange(
            LocalDate periodStart,
            LocalDate periodEnd,
            int weeksUsed,
            RangePoint highest,
            RangePoint lowest) {
    }

    /** Forecast availability and, when available, the unchanged existing forecasts. */
    public record ForecastSummary(
            boolean available,
            int weeksObserved,
            int minWeeks,
            List<ForecastService.Forecast> forecasts,
            boolean historicalProjection) {
    }

    /** Complete input for one Market Insight Summary rendering. */
    public record Insight(
            SeriesKey key,
            PriceRecord latest,
            long ageDays,
            List<WeekPoint> weeks,
            int completeWeeks,
            Optional<WeekMovement> movement,
            Optional<RecentRange> recentRange,
            ForecastSummary forecast,
            List<MetricsCalculator.Metrics> metrics) {
    }

    /** Recent-range window: the last four complete ISO weeks. */
    public static final int RANGE_WEEKS = 4;

    private final PriceService service;
    private final LocalDate runDate;
    private final int minWeeks;

    /**
     * @param service  loaded records; lookups always filter to one series
     * @param runDate  the program run date, injected so tests can pin "today"
     * @param minWeeks weekly observations required before forecasting
     */
    public MarketInsightService(PriceService service, LocalDate runDate, int minWeeks) {
        this.service = service;
        this.runDate = runDate;
        this.minWeeks = minWeeks;
    }

    /** Returns empty when the series has no records at all. */
    public Optional<Insight> insight(SeriesKey key) {
        List<PriceRecord> history = service.history(key);
        if (history.isEmpty()) {
            return Optional.empty();
        }

        PriceRecord latest = history.get(history.size() - 1);
        long ageDays = Math.max(0, ChronoUnit.DAYS.between(latest.date(), runDate));

        List<WeekPoint> weeks = WeekPoint.aggregate(history);
        List<WeekPoint> complete = new ArrayList<>();
        for (WeekPoint week : weeks) {
            if (week.sunday().isBefore(runDate)) {
                complete.add(week);
            }
        }

        Optional<WeekMovement> movement = movement(complete);
        Optional<RecentRange> recentRange = recentRange(history, complete);

        boolean enough = ForecastService.hasEnoughHistory(weeks, minWeeks);
        List<ForecastService.Forecast> forecasts = new ArrayList<>();
        if (enough) {
            for (Method method : Method.values()) {
                forecasts.add(ForecastService.forecast(weeks, method, runDate));
            }
        }
        ForecastSummary forecast = new ForecastSummary(
                enough,
                weeks.size(),
                minWeeks,
                List.copyOf(forecasts),
                !forecasts.isEmpty() && forecasts.get(0).targetInPast());

        List<MetricsCalculator.Metrics> metrics = new ArrayList<>();
        for (Method method : Method.values()) {
            MetricsCalculator.Metrics result = MetricsCalculator.evaluate(weeks, method);
            if (result != null) {
                metrics.add(result);
            }
        }

        return Optional.of(new Insight(key, latest, ageDays, List.copyOf(weeks), complete.size(),
                movement, recentRange, forecast, List.copyOf(metrics)));
    }

    private static Optional<WeekMovement> movement(List<WeekPoint> complete) {
        if (complete.size() < 2) {
            return Optional.empty();
        }
        WeekPoint latest = complete.get(complete.size() - 1);
        WeekPoint previous = complete.get(complete.size() - 2);
        if (!previous.monday().plusWeeks(1).equals(latest.monday())) {
            // A calendar week between the two has no observations. Comparing across the
            // gap would misstate a "weekly" movement, so no movement is reported.
            return Optional.empty();
        }
        double delta = latest.meanModal() - previous.meanModal();
        double percentage = previous.meanModal() == 0.0
                ? Double.NaN
                : (delta / previous.meanModal()) * 100.0;
        Direction direction;
        if (delta > 1e-9) {
            direction = Direction.INCREASED;
        } else if (delta < -1e-9) {
            direction = Direction.DECREASED;
        } else {
            direction = Direction.UNCHANGED;
        }
        return Optional.of(new WeekMovement(latest, previous, delta, percentage, direction));
    }

    private static Optional<RecentRange> recentRange(List<PriceRecord> history, List<WeekPoint> complete) {
        if (complete.isEmpty()) {
            return Optional.empty();
        }
        List<WeekPoint> window = complete.subList(Math.max(0, complete.size() - RANGE_WEEKS), complete.size());
        WeekPoint first = window.get(0);
        WeekPoint last = window.get(window.size() - 1);

        RangePoint highest = null;
        RangePoint lowest = null;
        for (PriceRecord record : history) {
            if (record.date().isBefore(first.monday()) || record.date().isAfter(last.sunday())) {
                continue;
            }
            if (highest == null || record.modalPrice() > highest.modalPrice()) {
                highest = new RangePoint(record.date(), record.modalPrice());
            }
            if (lowest == null || record.modalPrice() < lowest.modalPrice()) {
                lowest = new RangePoint(record.date(), record.modalPrice());
            }
        }
        if (highest == null) {
            return Optional.empty();
        }
        return Optional.of(new RecentRange(first.monday(), last.sunday(), window.size(), highest, lowest));
    }
}
