package cropprice;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Read-only, pre-grouped view of the loaded records for the web demo.
 *
 * <p>Records are grouped by {@link SeriesKey} once at startup, so each request works on
 * exactly one series and never mixes sources, crops, markets, varieties, grades or units.
 */
final class WebData {

    record SeriesInfo(
            int id,
            SeriesKey key,
            int records,
            int weeks,
            LocalDate latest,
            boolean forecastReady) {
    }

    private final Map<SeriesKey, List<PriceRecord>> byKey;
    private final List<SeriesInfo> series;
    private final int defaultId;
    private final int minWeeks;
    private final Map<String, Object> meta;

    WebData(List<PriceRecord> records, int minWeeks) {
        this.minWeeks = minWeeks;

        Map<SeriesKey, List<PriceRecord>> grouped = new LinkedHashMap<>();
        for (PriceRecord record : records) {
            grouped.computeIfAbsent(record.key(), key -> new ArrayList<>()).add(record);
        }
        for (List<PriceRecord> list : grouped.values()) {
            list.sort(Comparator.comparing(PriceRecord::date)
                    .thenComparing(PriceRecord::variety)
                    .thenComparing(PriceRecord::grade));
        }

        List<SeriesInfo> found = new ArrayList<>(grouped.size());
        for (Map.Entry<SeriesKey, List<PriceRecord>> entry : grouped.entrySet()) {
            List<PriceRecord> list = entry.getValue();
            int weeks = WeekPoint.aggregate(list).size();
            found.add(new SeriesInfo(0, entry.getKey(), list.size(), weeks,
                    list.get(list.size() - 1).date(), weeks >= minWeeks));
        }
        found.sort(Comparator
                .comparing((SeriesInfo s) -> !s.forecastReady())
                .thenComparing(Comparator.comparingInt(SeriesInfo::weeks).reversed())
                .thenComparing(Comparator.comparingInt(SeriesInfo::records).reversed())
                .thenComparing(s -> s.key().source(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(s -> s.key().crop(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(s -> s.key().market(), String.CASE_INSENSITIVE_ORDER));

        List<SeriesInfo> indexed = new ArrayList<>(found.size());
        for (int i = 0; i < found.size(); i++) {
            SeriesInfo s = found.get(i);
            indexed.add(new SeriesInfo(i, s.key(), s.records(), s.weeks(), s.latest(), s.forecastReady()));
        }

        this.byKey = grouped;
        this.series = List.copyOf(indexed);
        this.defaultId = findDefault();
        this.meta = buildMeta(records);
    }

    private int findDefault() {
        for (SeriesInfo s : series) {
            if (s.key().source().equalsIgnoreCase("AGMARKNET")
                    && s.key().crop().equalsIgnoreCase("Alasande Gram")
                    && s.key().market().equalsIgnoreCase("APMC Hubballi")) {
                return s.id();
            }
        }
        return series.isEmpty() ? -1 : series.get(0).id();
    }

    private Map<String, Object> buildMeta(List<PriceRecord> records) {
        LocalDate from = null;
        LocalDate to = null;
        Set<String> districts = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Set<String> markets = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Set<String> crops = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Set<String> sources = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

        for (PriceRecord record : records) {
            if (from == null || record.date().isBefore(from)) {
                from = record.date();
            }
            if (to == null || record.date().isAfter(to)) {
                to = record.date();
            }
            if (!record.district().isBlank()) {
                districts.add(record.district());
            }
            if (!record.market().isBlank()) {
                markets.add(record.market());
            }
            if (!record.crop().isBlank()) {
                crops.add(record.crop());
            }
            if (!record.source().isBlank()) {
                sources.add(record.source());
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("rows", records.size());
        out.put("dateFrom", from == null ? null : from.toString());
        out.put("dateTo", to == null ? null : to.toString());
        out.put("districts", districts.size());
        out.put("markets", markets.size());
        out.put("crops", crops.size());
        out.put("sources", new ArrayList<>(sources));
        out.put("series", byKey.size());
        out.put("forecastReady", series.stream().filter(SeriesInfo::forecastReady).count());
        out.put("minWeeks", minWeeks);
        out.put("generatedAt", java.time.OffsetDateTime.now().toString());
        return out;
    }

    Map<String, Object> meta() {
        return meta;
    }

    List<SeriesInfo> series() {
        return series;
    }

    int defaultId() {
        return defaultId;
    }

    SeriesInfo info(int id) {
        if (id < 0 || id >= series.size()) {
            return null;
        }
        return series.get(id);
    }

    List<PriceRecord> records(int id) {
        SeriesInfo info = info(id);
        return info == null ? List.of() : byKey.get(info.key());
    }

    Map<String, Object> seriesJson(SeriesInfo info) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", info.id());
        out.put("source", info.key().source());
        out.put("crop", info.key().crop());
        out.put("market", info.key().market());
        out.put("variety", info.key().variety());
        out.put("grade", info.key().grade());
        out.put("unit", info.key().unit());
        out.put("records", info.records());
        out.put("weeks", info.weeks());
        out.put("latest", info.latest().toString());
        out.put("forecastReady", info.forecastReady());
        return out;
    }

    Optional<MarketInsightService.Insight> insight(int id) {
        SeriesInfo info = info(id);
        if (info == null) {
            return Optional.empty();
        }
        PriceService oneSeries = new PriceService(byKey.get(info.key()));
        MarketInsightService service = new MarketInsightService(oneSeries, LocalDate.now(), minWeeks);
        return service.insight(info.key());
    }
}
