package cropprice;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Reads one source-specific prepared CSV and validates every row.
 *
 * <p>Column names are matched through an alias table so that an Agmarknet export
 * ({@code Commodity, Market, Arrival_Date, Min_Price, ...}) and a hand-prepared file
 * ({@code crop, market, date, min_price, ...}) both load without editing.
 *
 * <p>Rows are rejected — never repaired — when required fields are missing, a date is invalid or
 * in the future, a price is non-numeric or non-positive, the minimum exceeds the maximum, the
 * modal price falls outside the min/max range, or the unit is unknown.
 */
public final class CsvDataLoader {

    public record Rejection(String file, int line, String reason) {
    }

    public record LoadResult(List<PriceRecord> records, List<Rejection> rejections, List<String> warnings) {
        public int rejectedCount() {
            return rejections.size();
        }
    }

    private static final LocalDate TODAY = LocalDate.now();

    /**
     * Strict resolver on purpose: the default SMART style silently rewrites 31/02/2026 to
     * 28/02/2026, which would turn an invalid row into a fabricated observation.
     */
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            strict("uuuu-MM-dd"),
            strict("d/M/uuuu"),
            strict("d-M-uuuu"),
            strict("uuuu/M/d"),
            strict("d MMM uuuu"),
            strict("d MMMM uuuu"));

    private static final Map<String, String> CANONICAL = new HashMap<>();

    static {
        alias("crop", "crop", "commodity", "crop name", "commodity name");
        alias("market", "market", "market name", "mandi", "mandi name");
        alias("district", "district", "district name");
        alias("state", "state", "state name");
        alias("variety", "variety", "variety name");
        alias("grade", "grade", "grade name");
        alias("date", "date", "arrival date", "observation date", "price date", "date of arrival");
        alias("min", "min", "min price", "minimum price");
        alias("max", "max", "max price", "maximum price");
        alias("modal", "modal", "modal price", "mode price");
        alias("unit", "unit", "units", "price unit");
        alias("source", "source", "source name");
        alias("source_type", "source type", "sourcetype");
    }

    private CsvDataLoader() {
    }

    private static void alias(String canonical, String... names) {
        for (String name : names) {
            CANONICAL.put(name, canonical);
        }
    }

    private static DateTimeFormatter strict(String pattern) {
        return DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)
                .withResolverStyle(ResolverStyle.STRICT);
    }

    public static LoadResult loadDirectory(Path directory, String defaultSourceType) throws IOException {
        List<Path> files;
        try (Stream<Path> listing = Files.list(directory)) {
            files = listing
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv"))
                    .sorted()
                    .toList();
        }

        List<PriceRecord> records = new ArrayList<>();
        List<Rejection> rejections = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        for (Path file : files) {
            LoadResult result = load(file, stem(file), defaultSourceType);
            records.addAll(result.records());
            rejections.addAll(result.rejections());
            warnings.addAll(result.warnings());
        }
        return new LoadResult(records, rejections, warnings);
    }

    public static LoadResult load(Path file, String defaultSource, String defaultSourceType) throws IOException {
        String fileName = file.getFileName().toString();
        List<PriceRecord> records = new ArrayList<>();
        List<Rejection> rejections = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        List<List<String>> rows = Csv.readAll(Files.newBufferedReader(file, StandardCharsets.UTF_8));
        if (rows.isEmpty()) {
            rejections.add(new Rejection(fileName, 0, "file is empty"));
            return new LoadResult(records, rejections, warnings);
        }

        Map<String, Integer> index = new LinkedHashMap<>();
        List<String> header = rows.get(0);
        for (int i = 0; i < header.size(); i++) {
            String canonical = CANONICAL.get(normalizeHeader(header.get(i)));
            if (canonical != null) {
                index.putIfAbsent(canonical, i);
            }
        }

        List<String> missing = new ArrayList<>();
        for (String required : List.of("crop", "market", "date", "min", "max", "modal")) {
            if (!index.containsKey(required)) {
                missing.add(required);
            }
        }
        if (!missing.isEmpty()) {
            rejections.add(new Rejection(fileName, 1,
                    "missing required column(s): " + String.join(", ", missing)));
            return new LoadResult(records, rejections, warnings);
        }

        if (!index.containsKey("unit")) {
            warnings.add(fileName + ": no unit column found; assuming Rs/quintal");
        }

        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            int line = i + 1;

            String crop = cell(row, index, "crop");
            String market = cell(row, index, "market");
            String dateRaw = cell(row, index, "date");
            String minRaw = cell(row, index, "min");
            String maxRaw = cell(row, index, "max");
            String modalRaw = cell(row, index, "modal");

            if (crop.isEmpty() || market.isEmpty() || dateRaw.isEmpty()
                    || minRaw.isEmpty() || maxRaw.isEmpty() || modalRaw.isEmpty()) {
                rejections.add(new Rejection(fileName, line, "missing required field"));
                continue;
            }

            LocalDate date = parseDate(dateRaw);
            if (date == null) {
                rejections.add(new Rejection(fileName, line, "invalid date: " + dateRaw));
                continue;
            }
            if (date.isAfter(TODAY)) {
                rejections.add(new Rejection(fileName, line, "future observation date: " + dateRaw));
                continue;
            }

            Double min = parsePrice(minRaw);
            Double max = parsePrice(maxRaw);
            Double modal = parsePrice(modalRaw);
            if (min == null || max == null || modal == null) {
                rejections.add(new Rejection(fileName, line, "non-numeric price"));
                continue;
            }
            if (min <= 0 || max <= 0 || modal <= 0) {
                rejections.add(new Rejection(fileName, line, "non-positive price"));
                continue;
            }
            if (min > max) {
                rejections.add(new Rejection(fileName, line,
                        "minimum greater than maximum (" + minRaw + " > " + maxRaw + ")"));
                continue;
            }
            if (modal < min || modal > max) {
                rejections.add(new Rejection(fileName, line,
                        "modal price outside min/max range (" + modalRaw + ")"));
                continue;
            }

            String unitRaw = index.containsKey("unit") ? cell(row, index, "unit") : "Rs/quintal";
            String unit = normalizeUnit(unitRaw);
            if (unit == null) {
                rejections.add(new Rejection(fileName, line, "unknown unit: " + unitRaw));
                continue;
            }

            String source = index.containsKey("source") ? cell(row, index, "source") : "";
            if (source.isEmpty()) {
                source = defaultSource;
            }
            String sourceType = index.containsKey("source_type") ? cell(row, index, "source_type") : "";
            if (sourceType.isEmpty()) {
                sourceType = defaultSourceType;
            }

            records.add(new PriceRecord(
                    source,
                    sourceType,
                    crop,
                    market,
                    cell(row, index, "district"),
                    cell(row, index, "state"),
                    orDefault(cell(row, index, "variety"), "Other"),
                    orDefault(cell(row, index, "grade"), "Other"),
                    date,
                    min,
                    max,
                    modal,
                    unit));
        }

        return new LoadResult(records, rejections, warnings);
    }

    private static String normalizeHeader(String header) {
        String value = header == null ? "" : header.trim().toLowerCase(Locale.ROOT);
        int paren = value.indexOf('(');
        if (paren > 0) {
            value = value.substring(0, paren).trim();
        }
        // data.gov.in exports encode spaces as _x0020_, e.g. Min_x0020_Price.
        value = value.replaceAll("(?i)_x0020_", " ");
        value = value.replace('_', ' ').replace('\u00A0', ' ');
        return value.replaceAll("\\s+", " ").trim();
    }

    private static String cell(List<String> row, Map<String, Integer> index, String key) {
        Integer position = index.get(key);
        if (position == null || position >= row.size()) {
            return "";
        }
        String value = row.get(position);
        return value == null ? "" : value.trim();
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static LocalDate parseDate(String raw) {
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                return LocalDate.parse(value, format);
            } catch (DateTimeParseException ignored) {
                // try the next supported layout
            }
        }
        return null;
    }

    private static Double parsePrice(String raw) {
        String value = raw.trim().toLowerCase(Locale.ROOT)
                .replace(",", "")
                .replace("\u20B9", "")
                .replace("rs.", "")
                .replace("rs", "")
                .replace("/quintal", "")
                .trim();
        if (value.isEmpty()) {
            return null;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String normalizeUnit(String raw) {
        String value = raw.trim().toLowerCase(Locale.ROOT)
                .replace("\u20B9", "rs")
                .replace(".", "")
                .replace(" ", "");
        return switch (value) {
            case "", "quintal", "rs/quintal", "inr/quintal", "rsperquintal", "rs/qtl" -> "Rs/quintal";
            case "kg", "rs/kg", "inr/kg", "rsperkg" -> "Rs/kg";
            default -> null;
        };
    }

    private static String stem(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            name = name.substring(0, dot);
        }
        return name.replace('_', ' ').trim();
    }
}
