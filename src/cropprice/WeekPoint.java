package cropprice;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * One ISO calendar week (Monday to Sunday) of observations for a single series.
 *
 * <p>Weeks without observations are simply absent from the list. Nothing is interpolated or
 * copied forward, and the calendar position of each week is preserved.
 */
public record WeekPoint(
        LocalDate monday,
        LocalDate sunday,
        double meanModal,
        int daysObserved,
        double minModal,
        double maxModal) {

    /** True when fewer than seven distinct days were observed in this week. */
    public boolean isPartial() {
        return daysObserved < 7;
    }

    /** Groups a chronological series into ISO weeks, using the mean of the available daily modals. */
    public static List<WeekPoint> aggregate(List<PriceRecord> history) {
        Map<LocalDate, List<PriceRecord>> byWeek = new TreeMap<>();
        for (PriceRecord record : history) {
            LocalDate monday = record.date().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            byWeek.computeIfAbsent(monday, key -> new ArrayList<>()).add(record);
        }

        List<WeekPoint> weeks = new ArrayList<>(byWeek.size());
        for (Map.Entry<LocalDate, List<PriceRecord>> entry : byWeek.entrySet()) {
            List<PriceRecord> rows = entry.getValue();
            double sum = 0.0;
            double low = Double.MAX_VALUE;
            double high = -Double.MAX_VALUE;
            for (PriceRecord row : rows) {
                sum += row.modalPrice();
                low = Math.min(low, row.modalPrice());
                high = Math.max(high, row.modalPrice());
            }
            int distinctDays = (int) rows.stream().map(PriceRecord::date).distinct().count();
            weeks.add(new WeekPoint(entry.getKey(), entry.getKey().plusDays(6),
                    sum / rows.size(), distinctDays, low, high));
        }
        return weeks;
    }
}
