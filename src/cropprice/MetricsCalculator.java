package cropprice;

import java.time.LocalDate;
import java.util.List;

/**
 * Chronological validation for one series.
 *
 * <p>The earliest 80% of observed weeks form the training portion and the latest 20% form the test
 * portion, evaluated one week ahead in walk-forward order. Only weeks that actually contain an
 * observation are test points; missing calendar weeks are not invented. At every test point the
 * prediction uses information available before that point only.
 */
public final class MetricsCalculator {

    public record Metrics(
            String methodLabel,
            int kUsed,
            int testCount,
            LocalDate testStart,
            LocalDate testEnd,
            double mae,
            double rmse,
            double mape,
            double naiveMae,
            boolean baseline) {

        public boolean beatsNaive() {
            return !baseline && mae < naiveMae;
        }
    }

    private MetricsCalculator() {
    }

    /** Returns {@code null} when the series is too short to evaluate. */
    public static Metrics evaluate(List<WeekPoint> weeks, Method method) {
        int n = weeks.size();
        int split = (int) Math.floor(n * 0.8);
        if (split < 2 || n - split < 1) {
            return null;
        }

        List<WeekPoint> training = weeks.subList(0, split);
        int k = method == Method.MOVING_AVERAGE
                ? ForecastService.chooseK(training, ForecastService.MIN_K,
                        Math.min(ForecastService.MAX_K, training.size() - 1))
                : 0;

        double absoluteSum = 0.0;
        double squaredSum = 0.0;
        double percentageSum = 0.0;
        double naiveAbsoluteSum = 0.0;
        int count = 0;
        int percentageCount = 0;

        for (int i = split; i < n; i++) {
            List<WeekPoint> history = weeks.subList(0, i);
            double actual = weeks.get(i).meanModal();
            double predicted = ForecastService.predict(history, method, k);
            double naive = history.get(history.size() - 1).meanModal();

            absoluteSum += Math.abs(actual - predicted);
            squaredSum += (actual - predicted) * (actual - predicted);
            naiveAbsoluteSum += Math.abs(actual - naive);
            if (Math.abs(actual) > 1e-9) {
                percentageSum += Math.abs((actual - predicted) / actual) * 100.0;
                percentageCount++;
            }
            count++;
        }

        String label = method == Method.MOVING_AVERAGE ? method.label() + " (k=" + k + ")" : method.label();
        return new Metrics(
                label,
                k,
                count,
                weeks.get(split).monday(),
                weeks.get(n - 1).monday(),
                absoluteSum / count,
                Math.sqrt(squaredSum / count),
                percentageCount == 0 ? Double.NaN : percentageSum / percentageCount,
                naiveAbsoluteSum / count,
                method == Method.NAIVE);
    }
}
