package cropprice;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Forecast preparation and prediction for a single series.
 *
 * <p>The target is always the next ISO week immediately after the last week that actually
 * contains an observation. It is not anchored to the run date, so an old series produces an
 * explicitly historical projection.
 */
public final class ForecastService {

    public static final int DEFAULT_MIN_WEEKS = 30;
    public static final int MIN_K = 2;
    public static final int MAX_K = 8;

    public record Forecast(
            String methodLabel,
            int kUsed,
            double value,
            LocalDate targetMonday,
            LocalDate targetSunday,
            boolean targetInPast) {
    }

    private ForecastService() {
    }

    public static boolean hasEnoughHistory(List<WeekPoint> weeks, int minWeeks) {
        return weeks.size() >= minWeeks;
    }

    public static LocalDate targetMonday(List<WeekPoint> weeks) {
        return weeks.get(weeks.size() - 1).monday().plusWeeks(1);
    }

    public static Forecast forecast(List<WeekPoint> weeks, Method method) {
        return forecast(weeks, method, LocalDate.now());
    }

    /**
     * @param runDate the program run date; injected so callers and tests agree on whether
     *                the target week is already behind them
     */
    public static Forecast forecast(List<WeekPoint> weeks, Method method, LocalDate runDate) {
        int k = method == Method.MOVING_AVERAGE
                ? chooseK(weeks, MIN_K, Math.min(MAX_K, weeks.size() - 1))
                : 0;
        LocalDate monday = targetMonday(weeks);
        LocalDate sunday = monday.plusDays(6);
        String label = method == Method.MOVING_AVERAGE ? method.label() + " (k=" + k + ")" : method.label();
        // The projection is historical only once the whole target week is behind us.
        // A target week that contains the run date is still the current week.
        return new Forecast(label, k, predict(weeks, method, k), monday, sunday,
                sunday.isBefore(runDate));
    }

    /** Predicts the value of the week after the end of {@code history}. */
    public static double predict(List<WeekPoint> history, Method method, int k) {
        int last = history.size() - 1;
        return switch (method) {
            case NAIVE -> history.get(last).meanModal();
            case MOVING_AVERAGE -> movingAverage(history, k);
            case LINEAR_REGRESSION -> regress(history);
        };
    }

    public static double movingAverage(List<WeekPoint> history, int k) {
        int window = Math.max(1, Math.min(k, history.size()));
        double sum = 0.0;
        for (int i = history.size() - window; i < history.size(); i++) {
            sum += history.get(i).meanModal();
        }
        return sum / window;
    }

    /**
     * Least squares on (calendar week index, modal price). The x value is the real distance in
     * weeks from the first observation, so missing weeks stay as gaps instead of collapsing.
     */
    public static double regress(List<WeekPoint> history) {
        int n = history.size();
        if (n < 2) {
            return history.get(n - 1).meanModal();
        }
        LocalDate base = history.get(0).monday();
        double sumX = 0.0;
        double sumY = 0.0;
        double sumXX = 0.0;
        double sumXY = 0.0;
        for (WeekPoint week : history) {
            double x = ChronoUnit.WEEKS.between(base, week.monday());
            double y = week.meanModal();
            sumX += x;
            sumY += y;
            sumXX += x * x;
            sumXY += x * y;
        }
        double denominator = n * sumXX - sumX * sumX;
        if (Math.abs(denominator) < 1e-9) {
            return history.get(n - 1).meanModal();
        }
        double slope = (n * sumXY - sumX * sumY) / denominator;
        double intercept = (sumY - slope * sumX) / n;
        double nextX = ChronoUnit.WEEKS.between(base, history.get(n - 1).monday()) + 1;
        return Math.max(0.0, intercept + slope * nextX);
    }

    /** Chooses k using training data only, by walk-forward MAE. Ties prefer the smaller window. */
    public static int chooseK(List<WeekPoint> training, int minK, int maxK) {
        int best = minK;
        double bestError = Double.MAX_VALUE;
        for (int k = minK; k <= maxK; k++) {
            if (training.size() < k + 2) {
                break;
            }
            double error = walkForwardMae(training, k);
            if (error < bestError - 1e-9) {
                bestError = error;
                best = k;
            }
        }
        return best;
    }

    private static double walkForwardMae(List<WeekPoint> points, int k) {
        double sum = 0.0;
        int count = 0;
        for (int i = k; i < points.size(); i++) {
            double predicted = movingAverage(points.subList(0, i), k);
            sum += Math.abs(points.get(i).meanModal() - predicted);
            count++;
        }
        return count == 0 ? Double.MAX_VALUE : sum / count;
    }
}
