package cropprice;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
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

    record DistrictAgg(
            String district,
            int rows,
            int markets,
            int crops,
            int series,
            int forecastReady,
            LocalDate first,
            LocalDate last) {
    }

    record CommodityAgg(
            String crop,
            int rows,
            int markets,
            int districts,
            int series,
            int forecastReady,
            LocalDate last) {
    }

    private static final class Tally {
        int rows;
        int series;
        int ready;
        final Set<String> markets = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        final Set<String> crops = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        final Set<String> districts = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        LocalDate first;
        LocalDate last;
    }

    private final Map<SeriesKey, List<PriceRecord>> byKey;
    private final List<SeriesInfo> series;
    private final int defaultId;
    private final int minWeeks;
    private final Map<String, Object> meta;
    private final String[] districtOf;
    private final List<DistrictAgg> districts;
    private final List<CommodityAgg> commodities;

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

        this.districtOf = new String[series.size()];
        for (SeriesInfo info : series) {
            List<PriceRecord> list = byKey.get(info.key());
            districtOf[info.id()] = list.isEmpty() ? "" : list.get(0).district();
        }
        this.districts = buildDistricts(records);
        this.commodities = buildCommodities(records);
    }

    private List<DistrictAgg> buildDistricts(List<PriceRecord> records) {
        Map<String, Tally> map = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (PriceRecord record : records) {
            if (record.district() == null || record.district().isBlank()) {
                continue;
            }
            Tally tally = map.computeIfAbsent(record.district(), key -> new Tally());
            tally.rows++;
            tally.markets.add(record.market());
            tally.crops.add(record.crop());
            if (tally.first == null || record.date().isBefore(tally.first)) {
                tally.first = record.date();
            }
            if (tally.last == null || record.date().isAfter(tally.last)) {
                tally.last = record.date();
            }
        }
        for (SeriesInfo info : series) {
            String district = districtOf[info.id()];
            if (district == null || district.isBlank()) {
                continue;
            }
            Tally tally = map.computeIfAbsent(district, key -> new Tally());
            tally.series++;
            if (info.forecastReady()) {
                tally.ready++;
            }
        }

        List<DistrictAgg> out = new ArrayList<>(map.size());
        for (Map.Entry<String, Tally> entry : map.entrySet()) {
            Tally tally = entry.getValue();
            out.add(new DistrictAgg(entry.getKey(), tally.rows, tally.markets.size(),
                    tally.crops.size(), tally.series, tally.ready, tally.first, tally.last));
        }
        out.sort(Comparator.comparingInt(DistrictAgg::rows).reversed()
                .thenComparing(DistrictAgg::district, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(out);
    }

    private List<CommodityAgg> buildCommodities(List<PriceRecord> records) {
        Map<String, Tally> map = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (PriceRecord record : records) {
            if (record.crop() == null || record.crop().isBlank()) {
                continue;
            }
            Tally tally = map.computeIfAbsent(record.crop(), key -> new Tally());
            tally.rows++;
            tally.markets.add(record.market());
            tally.districts.add(record.district());
            if (tally.last == null || record.date().isAfter(tally.last)) {
                tally.last = record.date();
            }
        }
        for (SeriesInfo info : series) {
            Tally tally = map.computeIfAbsent(info.key().crop(), key -> new Tally());
            tally.series++;
            if (info.forecastReady()) {
                tally.ready++;
            }
        }

        List<CommodityAgg> out = new ArrayList<>(map.size());
        for (Map.Entry<String, Tally> entry : map.entrySet()) {
            Tally tally = entry.getValue();
            out.add(new CommodityAgg(entry.getKey(), tally.rows, tally.markets.size(),
                    tally.districts.size(), tally.series, tally.ready, tally.last));
        }
        out.sort(Comparator.comparingInt(CommodityAgg::rows).reversed()
                .thenComparing(CommodityAgg::crop, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(out);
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
        out.put("district", districtOf[info.id()]);
        out.put("variety", info.key().variety());
        out.put("grade", info.key().grade());
        out.put("unit", info.key().unit());
        out.put("records", info.records());
        out.put("weeks", info.weeks());
        out.put("latest", info.latest().toString());
        out.put("forecastReady", info.forecastReady());
        return out;
    }

    List<Map<String, Object>> districtsJson() {
        List<Map<String, Object>> out = new ArrayList<>(districts.size());
        for (DistrictAgg agg : districts) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("district", agg.district());
            row.put("rows", agg.rows());
            row.put("markets", agg.markets());
            row.put("crops", agg.crops());
            row.put("series", agg.series());
            row.put("forecastReady", agg.forecastReady());
            row.put("first", agg.first());
            row.put("last", agg.last());
            out.add(row);
        }
        return out;
    }

    List<Map<String, Object>> commoditiesJson() {
        List<Map<String, Object>> out = new ArrayList<>(commodities.size());
        for (CommodityAgg agg : commodities) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("crop", agg.crop());
            row.put("rows", agg.rows());
            row.put("markets", agg.markets());
            row.put("districts", agg.districts());
            row.put("series", agg.series());
            row.put("forecastReady", agg.forecastReady());
            row.put("last", agg.last());
            out.add(row);
        }
        return out;
    }

    /**
     * Paged series search for the explorer page. A blank query with no filters returns the
     * first page of every series, so the page never has to load all 3,900 rows at once.
     */
    Map<String, Object> search(String q, String district, String crop, boolean readyOnly,
            int limit, int offset) {
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        String districtFilter = district == null ? "" : district.trim().toLowerCase(Locale.ROOT);
        String cropFilter = crop == null ? "" : crop.trim().toLowerCase(Locale.ROOT);

        List<SeriesInfo> matches = new ArrayList<>();
        for (SeriesInfo info : series) {
            if (readyOnly && !info.forecastReady()) {
                continue;
            }
            if (!cropFilter.isEmpty()
                    && !info.key().crop().toLowerCase(Locale.ROOT).equals(cropFilter)) {
                continue;
            }
            String seriesDistrict = districtOf[info.id()];
            if (!districtFilter.isEmpty()
                    && (seriesDistrict == null
                            || !seriesDistrict.toLowerCase(Locale.ROOT).equals(districtFilter))) {
                continue;
            }
            if (!needle.isEmpty()) {
                String haystack = (info.key().crop() + " " + info.key().market() + " "
                        + info.key().variety() + " " + seriesDistrict + " "
                        + info.key().source()).toLowerCase(Locale.ROOT);
                if (!haystack.contains(needle)) {
                    continue;
                }
            }
            matches.add(info);
        }

        int total = matches.size();
        int pageSize = Math.max(1, Math.min(limit, 200));
        int from = Math.max(0, Math.min(offset, total));
        int to = Math.min(from + pageSize, total);
        List<Map<String, Object>> items = new ArrayList<>(to - from);
        for (int i = from; i < to; i++) {
            items.add(seriesJson(matches.get(i)));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", total);
        out.put("offset", from);
        out.put("limit", to - from);
        out.put("series", items);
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
