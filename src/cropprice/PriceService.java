package cropprice;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Filtering and lookup over the loaded records.
 *
 * <p>Every method that returns price data filters to exactly one series. Records from another
 * source, crop, market, variety, grade or unit are never mixed in.
 */
public final class PriceService {

    private final List<PriceRecord> all;

    public PriceService(List<PriceRecord> all) {
        this.all = List.copyOf(all);
    }

    public List<PriceRecord> all() {
        return all;
    }

    public List<String> sources() {
        return all.stream()
                .map(PriceRecord::source)
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    public String sourceType(String source) {
        return all.stream()
                .filter(record -> same(record.source(), source))
                .map(PriceRecord::sourceType)
                .findFirst()
                .orElse("Unknown");
    }

    public List<String> crops(String source) {
        return all.stream()
                .filter(record -> same(record.source(), source))
                .map(PriceRecord::crop)
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    public List<String> markets(String source, String crop) {
        return all.stream()
                .filter(record -> same(record.source(), source) && same(record.crop(), crop))
                .map(PriceRecord::market)
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    public List<SeriesKey> seriesFor(String source, String crop, String market) {
        return all.stream()
                .filter(record -> same(record.source(), source)
                        && same(record.crop(), crop)
                        && same(record.market(), market))
                .map(PriceRecord::key)
                .distinct()
                .sorted(Comparator.comparing(SeriesKey::toString))
                .toList();
    }

    /** All records of one series, oldest first. */
    public List<PriceRecord> history(SeriesKey key) {
        return all.stream()
                .filter(record -> record.key().equals(key))
                .sorted(Comparator.comparing(PriceRecord::date))
                .toList();
    }

    public Optional<PriceRecord> latest(SeriesKey key) {
        return all.stream()
                .filter(record -> record.key().equals(key))
                .max(Comparator.comparing(PriceRecord::date));
    }

    /** Inclusive first and last actual observation dates, taken from the records themselves. */
    public Optional<LocalDate[]> coverage(SeriesKey key) {
        List<PriceRecord> history = history(key);
        if (history.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new LocalDate[]{history.get(0).date(), history.get(history.size() - 1).date()});
    }

    public List<SeriesKey> allSeries() {
        return all.stream()
                .map(PriceRecord::key)
                .distinct()
                .sorted(Comparator.comparing(SeriesKey::toString))
                .toList();
    }

    private static boolean same(String a, String b) {
        return a != null && a.equalsIgnoreCase(b);
    }
}
