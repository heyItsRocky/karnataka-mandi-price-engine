package cropprice;

import java.time.LocalDate;

/**
 * One observed wholesale mandi price record, carrying its full provenance.
 *
 * <p>A record never loses its source identity: matching crop/market/date/price rows from two
 * different sources stay as two separate records.
 */
public record PriceRecord(
        String source,
        String sourceType,
        String crop,
        String market,
        String district,
        String state,
        String variety,
        String grade,
        LocalDate date,
        double minPrice,
        double maxPrice,
        double modalPrice,
        String unit) {

    public SeriesKey key() {
        return new SeriesKey(source, crop, market, variety, grade, unit);
    }

    /** "North West Delhi, Delhi" or just the market name when district/state are unknown. */
    public String location() {
        StringBuilder sb = new StringBuilder(market);
        if (!district.isBlank()) {
            sb.append(", ").append(district);
        }
        if (!state.isBlank()) {
            sb.append(", ").append(state);
        }
        return sb.toString();
    }
}
