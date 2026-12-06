package cropprice;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Scanner;

/** Numbered terminal menus and the per-series report sections. */
public final class ConsoleMenu {

    private enum Nav {
        BACK,
        EXIT
    }

    private final PriceService service;
    private final Scanner input;
    private final int minWeeks;

    public ConsoleMenu(PriceService service, int minWeeks) {
        this.service = service;
        this.minWeeks = minWeeks;
        this.input = new Scanner(System.in);
    }

    public void run() {
        List<String> sources = service.sources();
        if (sources.isEmpty()) {
            System.out.println("No usable price records were loaded. Add a CSV file to the data folder.");
            return;
        }

        while (true) {
            String source = pickSource(sources);
            if (source == null) {
                return;
            }
            boolean leaveSource = false;
            while (!leaveSource) {
                String crop = pickCrop(source);
                if (crop == null) {
                    break;
                }
                String market = pickMarket(source, crop);
                if (market == null) {
                    continue;
                }
                List<SeriesKey> keys = service.seriesFor(source, crop, market);
                if (keys.isEmpty()) {
                    System.out.println("No series found for that selection.");
                    continue;
                }
                SeriesKey key = keys.size() == 1 ? keys.get(0) : pickSeries(keys);
                if (key == null) {
                    continue;
                }
                if (operations(key) == Nav.EXIT) {
                    return;
                }
            }
        }
    }

    /** Non-interactive run used to capture demonstration evidence. */
    public void runDemo() {
        List<String> sources = service.sources();
        if (sources.isEmpty()) {
            System.out.println("No usable price records were loaded.");
            return;
        }

        ConsolePrinter.heading("DEMONSTRATION RUN");
        ConsolePrinter.note("Data folder: " + dataLabel);
        ConsolePrinter.subheading("Available source datasets");
        List<String[]> sourceRows = new ArrayList<>();
        for (String source : sources) {
            sourceRows.add(new String[]{source, service.sourceType(source)});
        }
        ConsolePrinter.table(new String[]{"Source", "Source type"}, new boolean[]{false, false}, sourceRows);

        String source = sources.get(0);
        List<String> crops = service.crops(source);
        if (crops.isEmpty()) {
            System.out.println("No crops in source " + source);
            return;
        }
        String crop = crops.get(0);
        if (demoCrop != null) {
            crop = match(crops, demoCrop, "crop");
            if (crop == null) {
                return;
            }
        }
        List<String> markets = service.markets(source, crop);
        if (markets.isEmpty()) {
            System.out.println("No markets for " + crop + " in " + source);
            return;
        }
        String market = markets.get(0);
        if (demoMarket != null) {
            market = match(markets, demoMarket, "market");
            if (market == null) {
                return;
            }
        }
        List<SeriesKey> keys = service.seriesFor(source, crop, market);
        if (keys.isEmpty()) {
            System.out.println("No series for that selection.");
            return;
        }
        SeriesKey key = keys.get(0);

        ConsolePrinter.note("Selected: " + source + " / " + crop + " / " + market);
        printLatest(key);
        printHistory(key);
        printCoverage(key);
        printForecast(key);
    }

    private String dataLabel = "data/prepared";
    private String demoCrop;
    private String demoMarket;

    public ConsoleMenu withDataLabel(String label) {
        this.dataLabel = label;
        return this;
    }

    public ConsoleMenu withDemoSelection(String crop, String market) {
        this.demoCrop = crop;
        this.demoMarket = market;
        return this;
    }

    private String pickSource(List<String> sources) {
        ConsolePrinter.heading("CROP PRICE CONSOLE — SELECT A DATA SOURCE");
        for (int i = 0; i < sources.size(); i++) {
            System.out.printf("  %d) %s  [%s]%n", i + 1, sources.get(i), service.sourceType(sources.get(i)));
        }
        System.out.printf("  %d) Exit%n", sources.size() + 1);
        int choice = askInt("Choose a source: ", 1, sources.size() + 1);
        return choice == sources.size() + 1 ? null : sources.get(choice - 1);
    }

    private String pickCrop(String source) {
        List<String> crops = service.crops(source);
        if (crops.isEmpty()) {
            System.out.println("No crops available for this source.");
            return null;
        }
        ConsolePrinter.heading("SOURCE: " + source + "  [" + service.sourceType(source) + "]");
        System.out.println("  Select a crop:");
        for (int i = 0; i < crops.size(); i++) {
            System.out.printf("  %d) %s%n", i + 1, crops.get(i));
        }
        System.out.printf("  %d) Back to sources%n", crops.size() + 1);
        int choice = askInt("Choose a crop: ", 1, crops.size() + 1);
        return choice == crops.size() + 1 ? null : crops.get(choice - 1);
    }

    private String pickMarket(String source, String crop) {
        List<String> markets = service.markets(source, crop);
        if (markets.isEmpty()) {
            System.out.println("No markets available for this crop.");
            return null;
        }
        ConsolePrinter.heading("CROP: " + crop + "  —  select a market");
        for (int i = 0; i < markets.size(); i++) {
            System.out.printf("  %d) %s%n", i + 1, markets.get(i));
        }
        System.out.printf("  %d) Back to crops%n", markets.size() + 1);
        int choice = askInt("Choose a market: ", 1, markets.size() + 1);
        return choice == markets.size() + 1 ? null : markets.get(choice - 1);
    }

    private SeriesKey pickSeries(List<SeriesKey> keys) {
        ConsolePrinter.heading("SELECT SERIES (variety / grade / unit)");
        for (int i = 0; i < keys.size(); i++) {
            System.out.printf("  %d) %s%n", i + 1, keys.get(i).shortLabel());
        }
        System.out.printf("  %d) Back%n", keys.size() + 1);
        int choice = askInt("Choose a series: ", 1, keys.size() + 1);
        return choice == keys.size() + 1 ? null : keys.get(choice - 1);
    }

    private Nav operations(SeriesKey key) {
        while (true) {
            ConsolePrinter.heading("SERIES: " + key.crop() + " @ " + key.market());
            ConsolePrinter.kv("Source", key.source() + " [" + service.sourceType(key.source()) + "]");
            ConsolePrinter.kv("Variety / grade", key.variety() + " / " + key.grade());
            ConsolePrinter.kv("Unit", key.unit());
            System.out.println();
            System.out.println("  1) Latest available record");
            System.out.println("  2) Historical prices");
            System.out.println("  3) Source coverage / date gap or overlap");
            System.out.println("  4) Forecast and validation metrics");
            System.out.println("  5) Choose another crop / market / source");
            System.out.println("  6) Exit");
            int choice = askInt("Choose an operation: ", 1, 6);
            switch (choice) {
                case 1 -> printLatest(key);
                case 2 -> printHistory(key);
                case 3 -> printCoverage(key);
                case 4 -> printForecast(key);
                case 5 -> {
                    return Nav.BACK;
                }
                case 6 -> {
                    return Nav.EXIT;
                }
                default -> {
                    // askInt only returns values inside the accepted range
                }
            }
        }
    }

    private void printLatest(SeriesKey key) {
        Optional<PriceRecord> latest = service.latest(key);
        if (latest.isEmpty()) {
            ConsolePrinter.warning("No records for this series.");
            return;
        }
        PriceRecord record = latest.get();
        long age = ChronoUnit.DAYS.between(record.date(), LocalDate.now());

        ConsolePrinter.heading("LATEST AVAILABLE RECORD");
        ConsolePrinter.kv("Crop", record.crop());
        ConsolePrinter.kv("Market", record.location());
        ConsolePrinter.kv("Variety / grade", record.variety() + " / " + record.grade());
        ConsolePrinter.kv("Modal price", ConsolePrinter.money(record.modalPrice()) + " " + record.unit());
        ConsolePrinter.kv("Minimum price", ConsolePrinter.money(record.minPrice()) + " " + record.unit());
        ConsolePrinter.kv("Maximum price", ConsolePrinter.money(record.maxPrice()) + " " + record.unit());
        ConsolePrinter.kv("Observation date", record.date().toString());
        ConsolePrinter.kv("Source", record.source());
        ConsolePrinter.kv("Source type", record.sourceType());
        ConsolePrinter.kv("Record age", age + " calendar day(s) before " + LocalDate.now());

        if (age > 30) {
            ConsolePrinter.warning("This is the latest available observation, not a current market price.");
            ConsolePrinter.note("It is " + age + " days old. The observation date is not the file download date.");
        }
    }

    private void printHistory(SeriesKey key) {
        List<PriceRecord> history = service.history(key);
        if (history.isEmpty()) {
            ConsolePrinter.warning("No records for this series.");
            return;
        }

        ConsolePrinter.heading("HISTORICAL PRICES — " + key.crop() + " @ " + key.market());
        ConsolePrinter.kv("Source", key.source() + " [" + service.sourceType(key.source()) + "]");
        ConsolePrinter.kv("Variety / grade", key.variety() + " / " + key.grade());
        ConsolePrinter.kv("Unit", key.unit());
        ConsolePrinter.kv("Observations", String.valueOf(history.size()));

        List<String[]> rows = new ArrayList<>(history.size());
        for (PriceRecord record : history) {
            rows.add(new String[]{
                    record.date().toString(),
                    record.date().getDayOfWeek().toString().substring(0, 3),
                    ConsolePrinter.money(record.minPrice()),
                    ConsolePrinter.money(record.maxPrice()),
                    ConsolePrinter.money(record.modalPrice())});
        }
        ConsolePrinter.table(new String[]{"Date", "Day", "Min", "Max", "Modal"},
                new boolean[]{false, false, true, true, true}, rows);
        ConsolePrinter.note("Chronological, this source series only. Dates without observations are absent, not filled.");
    }

    private void printCoverage(SeriesKey key) {
        ConsolePrinter.heading("SOURCE COVERAGE — " + key.crop() + " @ " + key.market());
        ConsolePrinter.kv("Variety / grade", key.variety() + " / " + key.grade());
        ConsolePrinter.kv("Unit", key.unit());

        Optional<LocalDate[]> own = service.coverage(key);
        if (own.isEmpty()) {
            ConsolePrinter.warning("No records for this series.");
            return;
        }
        LocalDate[] range = own.get();
        ConsolePrinter.kv("Selected source", key.source() + " [" + service.sourceType(key.source()) + "]");
        ConsolePrinter.kv("First observation", range[0].toString());
        ConsolePrinter.kv("Last observation", range[1].toString());
        ConsolePrinter.kv("Span", (ChronoUnit.DAYS.between(range[0], range[1]) + 1) + " calendar days");

        List<CoverageService.Comparison> partners = CoverageService.partners(service, key);
        ConsolePrinter.subheading("Gap / overlap against comparable sources");
        if (partners.isEmpty()) {
            ConsolePrinter.note("No comparable series from another source exists for this crop, market,");
            ConsolePrinter.note("variety, grade and unit. A gap/overlap comparison is not applicable.");
            return;
        }

        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{key.source(), range[0].toString(), range[1].toString(), "selected", "-"});
        for (CoverageService.Comparison comparison : partners) {
            String other = comparison.sourceA().equalsIgnoreCase(key.source())
                    ? comparison.sourceB() : comparison.sourceA();
            LocalDate[] otherRange = service.coverage(
                    service.allSeries().stream()
                            .filter(k -> k.source().equalsIgnoreCase(other))
                            .filter(k -> k.comparableGroup().equals(key.comparableGroup()))
                            .findFirst()
                            .orElse(key)).orElse(range);
            rows.add(new String[]{other, otherRange[0].toString(), otherRange[1].toString(),
                    comparison.verdict(), String.valueOf(comparison.days())});
        }
        ConsolePrinter.table(new String[]{"Source", "First obs", "Last obs", "Verdict", "Days"},
                new boolean[]{false, false, false, false, true}, rows);

        for (CoverageService.Comparison comparison : partners) {
            ConsolePrinter.note(comparison.detail());
        }
        ConsolePrinter.note("Calculated from actual observation dates, not from file or download dates.");
    }

    private void printForecast(SeriesKey key) {
        List<PriceRecord> history = service.history(key);
        if (history.isEmpty()) {
            ConsolePrinter.warning("No records for this series.");
            return;
        }
        List<WeekPoint> weeks = WeekPoint.aggregate(history);

        ConsolePrinter.heading("FORECAST — " + key.crop() + " @ " + key.market());
        ConsolePrinter.kv("Source", key.source() + " [" + service.sourceType(key.source()) + "]");
        ConsolePrinter.kv("Variety / grade", key.variety() + " / " + key.grade());
        ConsolePrinter.kv("Unit", key.unit());
        ConsolePrinter.kv("Daily records", String.valueOf(history.size()));
        ConsolePrinter.kv("Weekly observations", String.valueOf(weeks.size()));

        WeekPoint first = weeks.get(0);
        WeekPoint last = weeks.get(weeks.size() - 1);
        ConsolePrinter.kv("First observed week", first.monday() + " to " + first.sunday());
        ConsolePrinter.kv("Last observed week", last.monday() + " to " + last.sunday()
                + (last.isPartial() ? "  (partial: " + last.daysObserved() + "/7 days)" : ""));

        if (!ForecastService.hasEnoughHistory(weeks, minWeeks)) {
            ConsolePrinter.warning("Insufficient history for forecast.");
            ConsolePrinter.kv("Required", minWeeks + " weekly observations");
            ConsolePrinter.kv("Available", weeks.size() + " weekly observations");
            ConsolePrinter.note("The latest price and history are still available for this series.");
            ConsolePrinter.note("Sources are never combined to reach the threshold.");
            return;
        }

        ConsolePrinter.subheading("Forecast for the next ISO week after the last observation");
        List<String[]> forecasts = new ArrayList<>();
        for (Method method : Method.values()) {
            ForecastService.Forecast forecast = ForecastService.forecast(weeks, method);
            forecasts.add(new String[]{
                    forecast.methodLabel(),
                    forecast.targetMonday() + " to " + forecast.targetSunday(),
                    ConsolePrinter.money(forecast.value()),
                    key.unit()});
        }
        ConsolePrinter.table(new String[]{"Method", "Target week (Mon-Sun)", "Estimated modal price", "Unit"},
                new boolean[]{false, false, true, false}, forecasts);

        ForecastService.Forecast naive = ForecastService.forecast(weeks, Method.NAIVE);
        ConsolePrinter.kv("Target week starts", naive.targetMonday().toString());
        ConsolePrinter.kv("Target week ends", naive.targetSunday().toString());
        if (naive.targetInPast()) {
            ConsolePrinter.warning("Historical projection based on older observations — not a current market outlook.");
            ConsolePrinter.note("The target week ended " + ChronoUnit.DAYS.between(naive.targetSunday(), LocalDate.now())
                    + " day(s) before the program run date.");
        } else if (!naive.targetMonday().isAfter(LocalDate.now())) {
            ConsolePrinter.note("The target week contains the program run date; this is a current-week projection.");
        } else {
            ConsolePrinter.note("The target week starts after the program run date.");
        }

        ConsolePrinter.subheading("Validation — chronological 80/20 split, one-week-ahead walk-forward");
        List<String[]> metrics = new ArrayList<>();
        for (Method method : Method.values()) {
            MetricsCalculator.Metrics result = MetricsCalculator.evaluate(weeks, method);
            if (result == null) {
                continue;
            }
            String verdict;
            if (result.baseline()) {
                verdict = "baseline";
            } else if (result.beatsNaive()) {
                verdict = "beats naive by " + ConsolePrinter.money(result.naiveMae() - result.mae());
            } else {
                verdict = "does not beat naive";
            }
            metrics.add(new String[]{
                    result.methodLabel(),
                    String.valueOf(result.testCount()),
                    result.testStart() + " to " + result.testEnd(),
                    ConsolePrinter.money(result.mae()),
                    ConsolePrinter.money(result.rmse()),
                    ConsolePrinter.percent(result.mape()),
                    verdict});
        }

        if (metrics.isEmpty()) {
            ConsolePrinter.warning("Not enough validation data for this series.");
            ConsolePrinter.note("No metric is borrowed from another series.");
            return;
        }

        ConsolePrinter.table(new String[]{"Method", "Test pts", "Test week range", "MAE", "RMSE", "MAPE", "vs naive"},
                new boolean[]{false, true, false, true, true, true, false}, metrics);
        ConsolePrinter.note("MAE and RMSE are in " + key.unit() + ". MAPE can be unstable for prices near zero.");
        ConsolePrinter.note("Metrics cover this series only. No score is pooled across crops, markets or sources.");
    }

    private static String match(List<String> options, String wanted, String kind) {
        for (String option : options) {
            if (option.equalsIgnoreCase(wanted)) {
                return option;
            }
        }
        System.err.println("No " + kind + " named \"" + wanted + "\". Available " + kind + "s:");
        for (String option : options) {
            System.err.println("  " + option);
        }
        return null;
    }

    private int askInt(String prompt, int min, int max) {
        while (true) {
            System.out.print(prompt);
            if (!input.hasNextLine()) {
                System.out.println();
                return max;
            }
            String line = input.nextLine().trim();
            if (line.isEmpty()) {
                continue;
            }
            try {
                int value = Integer.parseInt(line);
                if (value >= min && value <= max) {
                    return value;
                }
                System.out.println("  Please enter a number between " + min + " and " + max + ".");
            } catch (NumberFormatException e) {
                System.out.println("  That is not a number. Please try again.");
            }
        }
    }
}
