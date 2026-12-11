package cropprice;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Entry point for the optional read-only web demo.
 *
 * <pre>
 *   ./serve.sh
 *   ./serve.sh --mandi-db agmarknet/karnataka.db --port 8080
 * </pre>
 *
 * <p>Honours the {@code PORT} environment variable used by Railway, Render and most other
 * container hosts. The console entry point ({@link Main}) is unchanged.
 */
public final class WebMain {

    private static final Path DEFAULT_DATA = Path.of("data/prepared");
    private static final Path DEFAULT_WEB = Path.of("web");

    private WebMain() {
    }

    public static void main(String[] args) {
        Path dataDir = DEFAULT_DATA;
        Path mandiDb = null;
        Path webDir = DEFAULT_WEB;
        int minWeeks = ForecastService.DEFAULT_MIN_WEEKS;
        Integer portArg = null;
        boolean dataExplicit = false;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--data" -> {
                    dataDir = Path.of(need(args, ++i, "--data"));
                    dataExplicit = true;
                }
                case "--mandi-db" -> mandiDb = Path.of(need(args, ++i, "--mandi-db"));
                case "--web" -> webDir = Path.of(need(args, ++i, "--web"));
                case "--min-weeks" -> minWeeks = Integer.parseInt(need(args, ++i, "--min-weeks"));
                case "--port" -> portArg = Integer.parseInt(need(args, ++i, "--port"));
                case "--help", "-h" -> {
                    usage();
                    return;
                }
                default -> {
                    System.err.println("Unknown option: " + args[i]);
                    usage();
                    System.exit(2);
                }
            }
        }

        int port = portArg != null ? portArg : envPort();
        if (!Files.isDirectory(webDir)) {
            System.err.println("Web root not found: " + webDir.toAbsolutePath());
            System.exit(1);
        }

        List<PriceRecord> records = new ArrayList<>();
        CsvDataLoader.LoadResult loaded = null;
        // With a database, the prepared CSV folder is loaded only when the caller asks for
        // it explicitly; otherwise the Karnataka dataset is the demo's single source.
        if (Files.isDirectory(dataDir) && (mandiDb == null || dataExplicit)) {
            try {
                loaded = CsvDataLoader.loadDirectory(dataDir, "OFFICIAL_DOWNLOADED");
                records.addAll(loaded.records());
            } catch (IOException e) {
                System.err.println("Could not read the data folder: " + e.getMessage());
                System.exit(1);
            }
        } else if (mandiDb != null && !dataExplicit) {
            System.out.println("CSV folder skipped; using the SQLite database only.");
        }

        if (mandiDb != null) {
            try (MandiDb db = new MandiDb(mandiDb)) {
                records.addAll(db.loadRecords());
            } catch (SQLException e) {
                System.err.println("Could not read the mandi database: " + e.getMessage());
                System.exit(1);
            }
        }

        if (records.isEmpty()) {
            System.err.println("No usable price records were loaded from " + dataDir.toAbsolutePath()
                    + (mandiDb == null ? "" : " or " + mandiDb.toAbsolutePath()));
            System.err.println("Pass --mandi-db agmarknet/karnataka.db or --data <folder>.");
            System.exit(1);
        }

        if (loaded != null) {
            System.out.println("CSV records: " + loaded.records().size()
                    + " (rejected rows: " + loaded.rejectedCount() + ")");
        }
        if (mandiDb != null) {
            System.out.println("SQLite records: " + (records.size() - (loaded == null ? 0 : loaded.records().size())));
        }
        System.out.println("Total records: " + records.size());

        try {
            new WebServer(records, webDir, minWeeks).start(port);
        } catch (IOException e) {
            System.err.println("Could not start the web server: " + e.getMessage());
            System.exit(1);
        }
    }

    private static int envPort() {
        String value = System.getenv("PORT");
        if (value == null || value.isBlank()) {
            return 8080;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 8080;
        }
    }

    private static String need(String[] args, int index, String option) {
        if (index >= args.length) {
            System.err.println(option + " needs a value");
            System.exit(2);
        }
        return args[index];
    }

    private static void usage() {
        System.out.println("Crop Price Console — web demo");
        System.out.println();
        System.out.println("  ./serve.sh [options]");
        System.out.println();
        System.out.println("  --data <folder>    prepared CSV folder (default: data/prepared)");
        System.out.println("  --mandi-db <file>  AGMARKNET SQLite database");
        System.out.println("  --web <folder>     static web root (default: web)");
        System.out.println("  --port <n>         HTTP port (default: $PORT or 8080)");
        System.out.println("  --min-weeks <n>    weeks required before forecasting (default: "
                + ForecastService.DEFAULT_MIN_WEEKS + ")");
        System.out.println("  --help             show this message");
    }
}
