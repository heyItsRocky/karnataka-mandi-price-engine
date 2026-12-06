package cropprice;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
    private final MarketInsightService insightService;

    public ConsoleMenu(PriceService service, int minWeeks) {
        this.service = service;
        this.minWeeks = minWeeks;
        this.input = new Scanner(System.in);
        this.insightService = new MarketInsightService(service, LocalDate.now(), minWeeks);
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
        demoMode = true;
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
        printInsight(key);
    }

    private String dataLabel = "data/prepared";
    private String demoCrop;
    private String demoMarket;
    private boolean demoMode;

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
            System.out.println("  2) Historical prices (paged)");
            System.out.println("  3) Source coverage / date gap or overlap");
            System.out.println("  4) Forecast and validation metrics");
            System.out.println("  5) Market insight summary");
            System.out.println("  6) Weekly summary — browse week by week");
            System.out.println("  7) Choose another crop / market / source");
            System.out.println("  8) Exit");
            int choice = askInt("Choose an operation: ", 1, 8);
            switch (choice) {
                case 1 -> printLatest(key);
                case 2 -> printHistory(key);
                case 3 -> printCoverage(key);
                case 4 -> printForecast(key);
                case 5 -> printInsight(key);
                case 6 -> printWeeklyBrowse(key);
                case 7 -> {
                    return Nav.BACK;
                }
                case 8 -> {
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

        if (demoMode) {
            ConsolePrinter.table(new String[]{"Date", "Day", "Min", "Max", "Modal"},
                    new boolean[]{false, false, true, true, true}, historyRows(history));
            ConsolePrinter.note("Chronological, this source series only. Dates without observations are absent, not filled.");
        } else {
            ConsolePrinter.note("Chronological, this source series only. Dates without observations are absent, not filled.");
            historyPager(history);
        }
    }

    /** One page of 20 daily rows at a time; n = next, p = previous, q = back. */
    private void historyPager(List<PriceRecord> history) {
        final int pageSize = 20;
        int pages = (history.size() + pageSize - 1) / pageSize;
        int page = 0;
        while (true) {
            int from = page * pageSize;
            int to = Math.min(history.size(), from + pageSize);
            ConsolePrinter.subheading("Page " + (page + 1) + " of " + pages
                    + "  (rows " + (from + 1) + "–" + to + " of " + history.size() + ")");
            ConsolePrinter.table(new String[]{"Date", "Day", "Min", "Max", "Modal"},
                    new boolean[]{false, false, true, true, true},
                    historyRows(history.subList(from, to)));

            StringBuilder prompt = new StringBuilder("  ");
            if (page > 0) {
                prompt.append("p) previous   ");
            }
            if (page < pages - 1) {
                prompt.append("n) next   ");
            }
            prompt.append("q) back to operations: ");
            System.out.print(prompt);
            String line = readLine().toLowerCase(Locale.ROOT);
            if (line.startsWith("n") && page < pages - 1) {
                page++;
            } else if (line.startsWith("p") && page > 0) {
                page--;
            } else if (line.startsWith("q") || line.isEmpty()) {
                return;
            } else {
                System.out.println("  Enter n, p or q.");
            }
        }
    }

    private static List<String[]> historyRows(List<PriceRecord> records) {
        List<String[]> rows = new ArrayList<>(records.size());
        for (PriceRecord record : records) {
            rows.add(new String[]{
                    record.date().toString(),
                    record.date().getDayOfWeek().toString().substring(0, 3),
                    ConsolePrinter.money(record.minPrice()),
                    ConsolePrinter.money(record.maxPrice()),
                    ConsolePrinter.money(record.modalPrice())});
        }
        return rows;
    }

    /** Weekly aggregation table; typing a week number drills into its seven daily rows. */
    private void printWeeklyBrowse(SeriesKey key) {
        List<PriceRecord> history = service.history(key);
        ConsolePrinter.heading("WEEKLY SUMMARY — " + key.crop() + " @ " + key.market());
        if (history.isEmpty()) {
            ConsolePrinter.warning("No records for this series.");
            return;
        }
        List<WeekPoint> weeks = WeekPoint.aggregate(history);
        ConsolePrinter.kv("Source", key.source() + " [" + service.sourceType(key.source()) + "]");
        ConsolePrinter.kv("Variety / grade", key.variety() + " / " + key.grade());
        ConsolePrinter.kv("Unit", key.unit());
        ConsolePrinter.kv("Weeks with observations", String.valueOf(weeks.size()));

        List<String[]> rows = new ArrayList<>(weeks.size());
        for (int i = 0; i < weeks.size(); i++) {
            WeekPoint week = weeks.get(i);
            rows.add(new String[]{
                    String.valueOf(i + 1),
                    week.monday() + " to " + week.sunday(),
                    ConsolePrinter.money(week.meanModal()),
                    week.daysObserved() + "/7",
                    ConsolePrinter.money(week.minModal()),
                    ConsolePrinter.money(week.maxModal())});
        }
        ConsolePrinter.table(new String[]{"#", "Week (Mon–Sun)", "Avg modal", "Days", "Min", "Max"},
                new boolean[]{true, false, true, true, true, true}, rows);
        ConsolePrinter.note("Weeks without observations are absent; nothing is filled or treated as zero.");

        while (true) {
            System.out.print("  Week number for daily rows, or q to go back: ");
            String line = readLine();
            if (line.isEmpty() || line.equalsIgnoreCase("q")) {
                return;
            }
            try {
                int number = Integer.parseInt(line);
                if (number >= 1 && number <= weeks.size()) {
                    printWeekDetail(key, history, weeks.get(number - 1), number);
                } else {
                    System.out.println("  Please enter a number between 1 and " + weeks.size() + ".");
                }
            } catch (NumberFormatException e) {
                System.out.println("  That is not a week number.");
            }
        }
    }

    /** Daily rows of one selected week; absent days are shown as — and never filled. */
    private void printWeekDetail(SeriesKey key, List<PriceRecord> history, WeekPoint week, int number) {
        ConsolePrinter.subheading("Week " + number + ": " + week.monday() + " to " + week.sunday());
        ConsolePrinter.kv("Average modal", ConsolePrinter.money(week.meanModal()) + " " + key.unit());
        ConsolePrinter.kv("Days observed", week.daysObserved() + "/7");

        List<String[]> rows = new ArrayList<>(7);
        for (int i = 0; i < 7; i++) {
            LocalDate day = week.monday().plusDays(i);
            PriceRecord match = null;
            for (PriceRecord record : history) {
                if (record.date().equals(day)) {
                    match = record;
                    break;
                }
            }
            String dayLabel = day.getDayOfWeek().toString().substring(0, 3);
            if (match == null) {
                rows.add(new String[]{day.toString(), dayLabel, "—", "—", "—"});
            } else {
                rows.add(new String[]{day.toString(), dayLabel,
                        ConsolePrinter.money(match.minPrice()),
                        ConsolePrinter.money(match.maxPrice()),
                        ConsolePrinter.money(match.modalPrice())});
            }
        }
        ConsolePrinter.table(new String[]{"Date", "Day", "Min", "Max", "Modal"},
                new boolean[]{false, false, true, true, true}, rows);
        ConsolePrinter.note("Absent days are shown as —; they are not filled or treated as zero.");
    }

    /** Reads one trimmed line; end of input behaves like "q" so scripts can never hang. */
    private String readLine() {
        if (!input.hasNextLine()) {
            return "q";
        }
        return input.nextLine().trim();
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

    /**
     * Market Insight Summary — four sections over the current series, built entirely from
     * {@link MarketInsightService} results. No calculation happens here.
     */
    private void printInsight(SeriesKey key) {
        Optional<MarketInsightService.Insight> found = insightService.insight(key);
        ConsolePrinter.heading("MARKET INSIGHT SUMMARY — " + key.crop() + " @ " + key.market());
        if (found.isEmpty()) {
            ConsolePrinter.warning("No records for this series.");
            return;
        }
        MarketInsightService.Insight insight = found.get();
        PriceRecord latest = insight.latest();

        ConsolePrinter.kv("Source", key.source() + " [" + service.sourceType(key.source()) + "]");
        ConsolePrinter.kv("Variety / grade", key.variety() + " / " + key.grade());
        ConsolePrinter.kv("Unit", key.unit());

        ConsolePrinter.subheading("Latest observation");
        ConsolePrinter.kv("Modal price", ConsolePrinter.money(latest.modalPrice()) + " " + latest.unit());
        ConsolePrinter.kv("Observation date", latest.date().toString());
        ConsolePrinter.kv("Source and type", latest.source() + " [" + latest.sourceType() + "]");
        ConsolePrinter.kv("Data age", insight.ageDays() + " calendar day(s) before " + LocalDate.now());
        if (insight.ageDays() > 30) {
            ConsolePrinter.warning("This is the latest available observation, not a current market price.");
            ConsolePrinter.note("It is " + insight.ageDays()
                    + " days old. The observation date is not the file download date.");
        }

        ConsolePrinter.subheading("Weekly price movement");
        Optional<MarketInsightService.WeekMovement> movement = insight.movement();
        if (movement.isEmpty()) {
            ConsolePrinter.warning("No consecutive complete ISO weeks are available for comparison.");
            ConsolePrinter.kv("Complete ISO weeks", String.valueOf(insight.completeWeeks()));
            if (insight.completeWeeks() < 2) {
                ConsolePrinter.note("Two fully elapsed ISO weeks are required for a week-over-week comparison.");
            } else {
                ConsolePrinter.note("The ISO week immediately before the latest complete week has no observations.");
            }
            ConsolePrinter.note("Missing weeks are never treated as zero and are never filled in.");
        } else {
            MarketInsightService.WeekMovement m = movement.get();
            ConsolePrinter.kv("Latest complete week", m.latest().monday() + " to " + m.latest().sunday()
                    + "  (" + m.latest().daysObserved() + "/7 days observed)");
            ConsolePrinter.kv("Previous complete week", m.previous().monday() + " to " + m.previous().sunday()
                    + "  (" + m.previous().daysObserved() + "/7 days observed)");
            ConsolePrinter.kv("Average modal, latest", ConsolePrinter.money(m.latest().meanModal()) + " " + key.unit());
            ConsolePrinter.kv("Average modal, previous", ConsolePrinter.money(m.previous().meanModal()) + " " + key.unit());
            ConsolePrinter.kv("Absolute change", signedMoney(m.absoluteChange()) + " " + key.unit());
            ConsolePrinter.kv("Percentage change", ConsolePrinter.percent(m.percentageChange()));
            ConsolePrinter.kv("Direction", m.direction().toString());
            if (Double.isNaN(m.percentageChange())) {
                ConsolePrinter.note("The previous complete week average is zero, so a percentage change is not defined.");
            }
            ConsolePrinter.note("Only fully elapsed weeks are compared; the current week is excluded.");
        }

        ConsolePrinter.subheading("Recent price range");
        Optional<MarketInsightService.RecentRange> recent = insight.recentRange();
        if (recent.isEmpty()) {
            ConsolePrinter.warning("No complete ISO week is available, so no recent range can be stated.");
        } else {
            MarketInsightService.RecentRange range = recent.get();
            ConsolePrinter.kv("Period", range.periodStart() + " to " + range.periodEnd()
                    + "  (last " + range.weeksUsed() + " complete ISO week(s))");
            ConsolePrinter.kv("Highest daily modal", ConsolePrinter.money(range.highest().modalPrice())
                    + " on " + range.highest().date());
            ConsolePrinter.kv("Lowest daily modal", ConsolePrinter.money(range.lowest().modalPrice())
                    + " on " + range.lowest().date());
            ConsolePrinter.note("Daily observations from complete weeks only; missing days are absent, not filled.");
        }

        ConsolePrinter.subheading("Forecast summary");
        MarketInsightService.ForecastSummary forecast = insight.forecast();
        if (!forecast.available()) {
            ConsolePrinter.warning("Insufficient history for forecast.");
            ConsolePrinter.kv("Required", forecast.minWeeks() + " weekly observations");
            ConsolePrinter.kv("Available", forecast.weeksObserved() + " weekly observations");
            ConsolePrinter.note("No forecast is invented. Sources are never combined to reach the threshold.");
        } else {
            List<String[]> forecastRows = new ArrayList<>();
            for (ForecastService.Forecast f : forecast.forecasts()) {
                forecastRows.add(new String[]{f.methodLabel(),
                        f.targetMonday() + " to " + f.targetSunday(),
                        ConsolePrinter.money(f.value()),
                        key.unit()});
            }
            ConsolePrinter.table(new String[]{"Method", "Target week (Mon-Sun)", "Estimated modal price", "Unit"},
                    new boolean[]{false, false, true, false}, forecastRows);

            ForecastService.Forecast naive = forecast.forecasts().get(0);
            ConsolePrinter.kv("Target week starts", naive.targetMonday().toString());
            ConsolePrinter.kv("Target week ends", naive.targetSunday().toString());
            if (forecast.historicalProjection()) {
                ConsolePrinter.warning("Historical projection based on older observations — not a current market outlook.");
                ConsolePrinter.note("The target week ended "
                        + ChronoUnit.DAYS.between(naive.targetSunday(), LocalDate.now())
                        + " day(s) before the program run date.");
            } else if (!naive.targetMonday().isAfter(LocalDate.now())) {
                ConsolePrinter.note("The target week contains the program run date; this is a current-week projection.");
            } else {
                ConsolePrinter.note("The target week starts after the program run date.");
            }
        }

        ConsolePrinter.subheading("Validation summary");
        if (insight.metrics().isEmpty()) {
            ConsolePrinter.warning("Not enough validation data for this series.");
            ConsolePrinter.note("No metric is borrowed from another series.");
        } else {
            List<String[]> metricRows = new ArrayList<>();
            for (MetricsCalculator.Metrics result : insight.metrics()) {
                String verdict;
                if (result.baseline()) {
                    verdict = "baseline";
                } else if (result.beatsNaive()) {
                    verdict = "beats naive by " + ConsolePrinter.money(result.naiveMae() - result.mae());
                } else {
                    verdict = "does not beat naive";
                }
                metricRows.add(new String[]{
                        result.methodLabel(),
                        String.valueOf(result.testCount()),
                        result.testStart() + " to " + result.testEnd(),
                        ConsolePrinter.money(result.mae()),
                        ConsolePrinter.money(result.rmse()),
                        ConsolePrinter.percent(result.mape()),
                        verdict});
            }
            ConsolePrinter.table(new String[]{"Method", "Test pts", "Test week range", "MAE", "RMSE", "MAPE", "vs naive"},
                    new boolean[]{false, true, false, true, true, true, false}, metricRows);
            ConsolePrinter.note("MAE and RMSE are in " + key.unit() + ". Metrics cover this series only.");
            ConsolePrinter.note("No score is pooled across crops, markets or sources.");
        }
    }

    /** Prefixes a positive change with "+" so the direction is readable at a glance. */
    private static String signedMoney(double value) {
        return (value > 0 ? "+" : "") + ConsolePrinter.money(value);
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
