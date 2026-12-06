package cropprice;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Compares the actual observation-date coverage of two comparable source series.
 *
 * <p>A comparison is only attempted when crop, market, variety, grade and unit all match and the
 * sources differ. All arithmetic uses observation dates from the records — never file publication
 * or download dates.
 */
public final class CoverageService {

    public record Comparison(
            String sourceA,
            String sourceB,
            String verdict,
            long days,
            LocalDate aStart,
            LocalDate aEnd,
            LocalDate bStart,
            LocalDate bEnd,
            String detail) {
    }

    private CoverageService() {
    }

    /** Every other source series comparable with {@code key}, with the gap/overlap verdict. */
    public static List<Comparison> partners(PriceService service, SeriesKey key) {
        List<Comparison> comparisons = new ArrayList<>();
        for (SeriesKey other : service.allSeries()) {
            if (other.source().equalsIgnoreCase(key.source())) {
                continue;
            }
            if (!other.comparableGroup().equals(key.comparableGroup())) {
                continue;
            }
            service.coverage(other).ifPresent(otherRange -> service.coverage(key)
                    .ifPresent(keyRange -> comparisons.add(compare(key.source(), keyRange, other.source(), otherRange))));
        }
        return comparisons;
    }

    private static Comparison compare(String sourceA, LocalDate[] a, String sourceB, LocalDate[] b) {
        LocalDate aStart = a[0];
        LocalDate aEnd = a[1];
        LocalDate bStart = b[0];
        LocalDate bEnd = b[1];

        boolean overlaps = !aEnd.isBefore(bStart) && !bEnd.isBefore(aStart);
        if (overlaps) {
            LocalDate start = aStart.isAfter(bStart) ? aStart : bStart;
            LocalDate end = aEnd.isBefore(bEnd) ? aEnd : bEnd;
            long days = ChronoUnit.DAYS.between(start, end) + 1;
            return new Comparison(sourceA, sourceB, "OVERLAP", days, aStart, aEnd, bStart, bEnd,
                    "Ranges overlap from " + start + " to " + end + " (" + days + " calendar days).");
        }

        boolean aFirst = aEnd.isBefore(bStart);
        LocalDate earlierEnd = aFirst ? aEnd : bEnd;
        LocalDate laterStart = aFirst ? bStart : aStart;
        String earlierSource = aFirst ? sourceA : sourceB;
        String laterSource = aFirst ? sourceB : sourceA;
        long gap = ChronoUnit.DAYS.between(earlierEnd, laterStart) - 1;

        if (gap == 0) {
            return new Comparison(sourceA, sourceB, "ADJACENT", 0, aStart, aEnd, bStart, bEnd,
                    earlierSource + " ends " + earlierEnd + " and " + laterSource + " starts "
                            + laterStart + ": zero-day gap.");
        }
        return new Comparison(sourceA, sourceB, "GAP", gap, aStart, aEnd, bStart, bEnd,
                earlierSource + " ends " + earlierEnd + " and " + laterSource + " starts "
                        + laterStart + ": " + gap + " calendar day(s) with no observation in either source.");
    }
}
