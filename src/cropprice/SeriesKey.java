package cropprice;

import java.util.Locale;
import java.util.Objects;

/**
 * Series identity: source + crop + market + variety + grade + unit.
 *
 * <p>Every lookup, history, aggregation, forecast and validation operation must filter to exactly
 * one of these. Comparison ignores case and surrounding whitespace so that "Tomato" and "tomato "
 * are treated as the same series.
 */
public record SeriesKey(
        String source,
        String crop,
        String market,
        String variety,
        String grade,
        String unit) {

    public SeriesKey {
        source = norm(source);
        crop = norm(crop);
        market = norm(market);
        variety = norm(variety);
        grade = norm(grade);
        unit = norm(unit);
    }

    private static String norm(String value) {
        return value == null ? "" : value.trim();
    }

    private static String fold(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SeriesKey that)) {
            return false;
        }
        return fold(source).equals(fold(that.source))
                && fold(crop).equals(fold(that.crop))
                && fold(market).equals(fold(that.market))
                && fold(variety).equals(fold(that.variety))
                && fold(grade).equals(fold(that.grade))
                && fold(unit).equals(fold(that.unit));
    }

    @Override
    public int hashCode() {
        return Objects.hash(fold(source), fold(crop), fold(market), fold(variety), fold(grade), fold(unit));
    }

    /** Grouping key used to decide whether two series are comparable for gap/overlap reporting. */
    public String comparableGroup() {
        return String.join("|", fold(crop), fold(market), fold(variety), fold(grade), fold(unit));
    }

    public String shortLabel() {
        return variety + " / " + grade + " / " + unit;
    }

    @Override
    public String toString() {
        return crop + " @ " + market + " [" + shortLabel() + "] — " + source;
    }
}
