package cropprice;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;

/**
 * Read-only HTTP API and static-file server for the web demo.
 *
 * <p>The console application remains the primary interface. This server reuses the same
 * {@link PriceService}, {@link MarketInsightService}, {@link ForecastService} and
 * {@link MetricsCalculator} classes, so the web output is derived from exactly the same
 * one-series-at-a-time calculations.
 */
public final class WebServer {

    private static final int MAX_SERIES_OPTIONS = 400;

    private final WebData data;
    private final Path webRoot;

    public WebServer(List<PriceRecord> records, Path webRoot, int minWeeks) {
        this.data = new WebData(records, minWeeks);
        this.webRoot = webRoot.toAbsolutePath().normalize();
    }

    public void start(int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/healthz", exchange -> sendText(exchange, 200, "ok\n"));
        server.createContext("/api/meta", this::handleMeta);
        server.createContext("/api/series", this::handleSeries);
        server.createContext("/api/history", this::handleHistory);
        server.createContext("/api/insight", this::handleInsight);
        server.createContext("/api/districts", exchange -> sendJson(exchange, 200, data.districtsJson()));
        server.createContext("/api/commodities", exchange -> sendJson(exchange, 200, data.commoditiesJson()));
        server.createContext("/", this::handleStatic);
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();

        long ready = data.series().stream().filter(WebData.SeriesInfo::forecastReady).count();
        System.out.println("Web demo ready: http://localhost:" + port);
        System.out.println("Series loaded: " + data.series().size() + " (" + ready + " forecast-ready)");
        WebData.SeriesInfo fallback = data.info(data.defaultId());
        if (fallback != null) {
            System.out.println("Default series: " + fallback.key().crop() + " / "
                    + fallback.key().market() + " (" + fallback.key().source() + ")");
        }
    }

    private void handleMeta(HttpExchange exchange) throws IOException {
        sendJson(exchange, 200, data.meta());
    }

    private void handleSeries(HttpExchange exchange) throws IOException {
        Map<String, String> query = queryParams(exchange);
        if (!query.isEmpty()) {
            sendJson(exchange, 200, data.search(
                    query.getOrDefault("q", ""),
                    query.getOrDefault("district", ""),
                    query.getOrDefault("crop", ""),
                    Boolean.parseBoolean(query.getOrDefault("ready", "false")),
                    intParam(query, "limit", 50),
                    intParam(query, "offset", 0)));
            return;
        }

        List<Map<String, Object>> options = new ArrayList<>();
        WebData.SeriesInfo fallback = data.info(data.defaultId());
        boolean fallbackIncluded = false;
        for (WebData.SeriesInfo info : data.series()) {
            boolean isFallback = fallback != null && info.id() == fallback.id();
            if (info.forecastReady() || isFallback) {
                if (options.size() >= MAX_SERIES_OPTIONS && !isFallback) {
                    continue;
                }
                options.add(data.seriesJson(info));
                if (isFallback) {
                    fallbackIncluded = true;
                }
            }
        }
        if (!fallbackIncluded && fallback != null) {
            options.add(data.seriesJson(fallback));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("defaultId", data.defaultId());
        out.put("count", options.size());
        out.put("series", options);
        sendJson(exchange, 200, out);
    }

    private void handleHistory(HttpExchange exchange) throws IOException {
        Integer id = readId(exchange);
        if (id == null) {
            return;
        }
        WebData.SeriesInfo info = data.info(id);
        if (info == null) {
            sendError(exchange, 404, "series not found");
            return;
        }

        List<PriceRecord> records = data.records(id);
        List<Map<String, Object>> daily = new ArrayList<>(records.size());
        for (PriceRecord record : records) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", record.date().toString());
            row.put("modal", round(record.modalPrice()));
            row.put("min", round(record.minPrice()));
            row.put("max", round(record.maxPrice()));
            daily.add(row);
        }

        List<Map<String, Object>> weekly = new ArrayList<>();
        for (WeekPoint week : WeekPoint.aggregate(records)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("monday", week.monday().toString());
            row.put("sunday", week.sunday().toString());
            row.put("mean", round(week.meanModal()));
            row.put("days", week.daysObserved());
            row.put("min", round(week.minModal()));
            row.put("max", round(week.maxModal()));
            weekly.add(row);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("series", data.seriesJson(info));
        out.put("daily", daily);
        out.put("weekly", weekly);
        sendJson(exchange, 200, out);
    }

    private void handleInsight(HttpExchange exchange) throws IOException {
        Integer id = readId(exchange);
        if (id == null) {
            return;
        }
        Optional<MarketInsightService.Insight> maybe = data.insight(id);
        if (maybe.isEmpty()) {
            sendError(exchange, 404, "series not found");
            return;
        }

        MarketInsightService.Insight insight = maybe.get();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("series", data.seriesJson(data.info(id)));

        PriceRecord latest = insight.latest();
        Map<String, Object> latestJson = new LinkedHashMap<>();
        latestJson.put("date", latest.date().toString());
        latestJson.put("modal", round(latest.modalPrice()));
        latestJson.put("min", round(latest.minPrice()));
        latestJson.put("max", round(latest.maxPrice()));
        latestJson.put("unit", latest.unit());
        latestJson.put("market", latest.market());
        latestJson.put("district", latest.district());
        latestJson.put("state", latest.state());
        latestJson.put("variety", latest.variety());
        latestJson.put("grade", latest.grade());
        latestJson.put("ageDays", insight.ageDays());
        out.put("latest", latestJson);
        out.put("completeWeeks", insight.completeWeeks());
        out.put("movement", insight.movement().map(WebServer::movementJson).orElse(null));
        out.put("range", insight.recentRange().map(WebServer::rangeJson).orElse(null));
        out.put("forecast", forecastJson(insight.forecast()));
        out.put("metrics", metricsJson(insight.metrics()));

        sendJson(exchange, 200, out);
    }

    private static Map<String, Object> movementJson(MarketInsightService.WeekMovement movement) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("latestWeek", movement.latest().monday().toString());
        out.put("previousWeek", movement.previous().monday().toString());
        out.put("latestMean", round(movement.latest().meanModal()));
        out.put("previousMean", round(movement.previous().meanModal()));
        out.put("absolute", round(movement.absoluteChange()));
        out.put("percent", movement.percentageChange());
        out.put("direction", movement.direction().name());
        return out;
    }

    private static Map<String, Object> rangeJson(MarketInsightService.RecentRange range) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("start", range.periodStart().toString());
        out.put("end", range.periodEnd().toString());
        out.put("weeks", range.weeksUsed());
        out.put("highestDate", range.highest().date().toString());
        out.put("highest", round(range.highest().modalPrice()));
        out.put("lowestDate", range.lowest().date().toString());
        out.put("lowest", round(range.lowest().modalPrice()));
        return out;
    }

    private static Map<String, Object> forecastJson(MarketInsightService.ForecastSummary summary) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("available", summary.available());
        out.put("weeksObserved", summary.weeksObserved());
        out.put("minWeeks", summary.minWeeks());
        out.put("historicalProjection", summary.historicalProjection());

        List<Map<String, Object>> items = new ArrayList<>();
        for (ForecastService.Forecast forecast : summary.forecasts()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("method", forecast.methodLabel());
            item.put("k", forecast.kUsed());
            item.put("value", round(forecast.value()));
            item.put("targetMonday", forecast.targetMonday().toString());
            item.put("targetSunday", forecast.targetSunday().toString());
            item.put("targetInPast", forecast.targetInPast());
            items.add(item);
        }
        out.put("items", items);
        return out;
    }

    private static List<Map<String, Object>> metricsJson(List<MetricsCalculator.Metrics> metrics) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (MetricsCalculator.Metrics metric : metrics) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("method", metric.methodLabel());
            item.put("k", metric.kUsed());
            item.put("testCount", metric.testCount());
            item.put("testStart", metric.testStart().toString());
            item.put("testEnd", metric.testEnd().toString());
            item.put("mae", round(metric.mae()));
            item.put("rmse", round(metric.rmse()));
            item.put("mape", metric.mape());
            item.put("naiveMae", round(metric.naiveMae()));
            item.put("baseline", metric.baseline());
            item.put("beatsNaive", metric.beatsNaive());
            out.add(item);
        }
        return out;
    }

    private static Map<String, String> queryParams(HttpExchange exchange) throws IOException {
        Map<String, String> out = new LinkedHashMap<>();
        String raw = exchange.getRequestURI().getRawQuery();
        if (raw == null || raw.isBlank()) {
            return out;
        }
        for (String part : raw.split("&")) {
            int equals = part.indexOf('=');
            if (equals <= 0) {
                continue;
            }
            String key = URLDecoder.decode(part.substring(0, equals), StandardCharsets.UTF_8);
            String value = URLDecoder.decode(part.substring(equals + 1), StandardCharsets.UTF_8);
            out.put(key, value);
        }
        return out;
    }

    private static int intParam(Map<String, String> query, String name, int fallback) {
        String value = query.get(name);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private Integer readId(HttpExchange exchange) throws IOException {
        String query = exchange.getRequestURI().getRawQuery();
        if (query == null || query.isBlank()) {
            sendError(exchange, 400, "missing id");
            return null;
        }
        for (String part : query.split("&")) {
            int equals = part.indexOf('=');
            if (equals > 0 && part.substring(0, equals).equals("id")) {
                try {
                    int id = Integer.parseInt(URLDecoder.decode(part.substring(equals + 1),
                            StandardCharsets.UTF_8));
                    if (id < 0) {
                        sendError(exchange, 400, "invalid id");
                        return null;
                    }
                    return id;
                } catch (NumberFormatException e) {
                    sendError(exchange, 400, "invalid id");
                    return null;
                }
            }
        }
        sendError(exchange, 400, "missing id");
        return null;
    }

    private void handleStatic(HttpExchange exchange) throws IOException {
        String requestPath = exchange.getRequestURI().getPath();
        if (requestPath.equals("/")) {
            requestPath = "/index.html";
        }
        Path file = webRoot.resolve(requestPath.substring(1)).normalize();
        if (!file.startsWith(webRoot)) {
            sendError(exchange, 403, "forbidden");
            return;
        }
        if (!Files.isRegularFile(file)) {
            sendError(exchange, 404, "not found");
            return;
        }

        byte[] body = Files.readAllBytes(file);
        exchange.getResponseHeaders().set("Content-Type", contentType(file));
        exchange.getResponseHeaders().set("Cache-Control",
                requestPath.startsWith("/vendor/") ? "public, max-age=86400" : "no-cache");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static String contentType(Path file) {
        String name = file.getFileName().toString().toLowerCase();
        if (name.endsWith(".html")) {
            return "text/html; charset=utf-8";
        }
        if (name.endsWith(".css")) {
            return "text/css; charset=utf-8";
        }
        if (name.endsWith(".js")) {
            return "text/javascript; charset=utf-8";
        }
        if (name.endsWith(".json")) {
            return "application/json; charset=utf-8";
        }
        if (name.endsWith(".svg")) {
            return "image/svg+xml";
        }
        if (name.endsWith(".ico")) {
            return "image/x-icon";
        }
        return "application/octet-stream";
    }

    private static void sendJson(HttpExchange exchange, int status, Object value) throws IOException {
        byte[] body = Json.write(value).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static void sendText(HttpExchange exchange, int status, String text) throws IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static void sendError(HttpExchange exchange, int status, String message) throws IOException {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("error", message);
        sendJson(exchange, status, out);
    }

    private static double round(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return value;
        }
        return Math.round(value * 100.0) / 100.0;
    }
}
