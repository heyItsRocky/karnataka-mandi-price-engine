package cropprice;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Entry point: loads the prepared CSV files, reports import quality, then starts the menu. */
public final class Main {

    private static final String DEFAULT_DATA_DIR = "data/prepared";
    private static final String DEFAULT_SOURCE_TYPE = "OFFICIAL_DOWNLOADED";

    public static void main(String[] args) {
        Path dataDir = Path.of(DEFAULT_DATA_DIR);
        int minWeeks = ForecastService.DEFAULT_MIN_WEEKS;
        boolean demo = false;
        String demoCrop = null;
        String demoMarket = null;
        Path mandiDb = null;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--data" -> {
                    if (i + 1 >= args.length) {
                        fail("--data needs a folder path");
                    }
                    dataDir = Path.of(args[++i]);
                }
                case "--min-weeks" -> {
                    if (i + 1 >= args.length) {
                        fail("--min-weeks needs a number");
                    }
                    try {
                        minWeeks = Integer.parseInt(args[++i]);
                    } catch (NumberFormatException e) {
                        fail("--min-weeks must be a whole number");
                    }
                    if (minWeeks < 1) {
                        fail("--min-weeks must be at least 1");
                    }
                }
                case "--demo" -> demo = true;
                case "--demo-crop" -> {
                    if (i + 1 >= args.length) {
                        fail("--demo-crop needs a crop name");
                    }
                    demoCrop = args[++i];
                }
                case "--demo-market" -> {
                    if (i + 1 >= args.length) {
                        fail("--demo-market needs a market name");
                    }
                    demoMarket = args[++i];
                }
                case "--mandi-db" -> {
                    if (i + 1 >= args.length) {
                        fail("--mandi-db needs a database file path");
                    }
                    mandiDb = Path.of(args[++i]);
                }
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

        if (!Files.isDirectory(dataDir) && mandiDb == null) {
            System.err.println("Data folder not found: " + dataDir.toAbsolutePath());
            System.err.println("Create it and add one prepared CSV per source, or pass --data <folder>.");
            System.exit(1);
        }

        CsvDataLoader.LoadResult loaded;
        if (Files.isDirectory(dataDir)) {
            try {
                loaded = CsvDataLoader.loadDirectory(dataDir, DEFAULT_SOURCE_TYPE);
            } catch (IOException e) {
                System.err.println("Could not read the data folder: " + e.getMessage());
                System.exit(1);
                return;
            }
        } else {
            loaded = new CsvDataLoader.LoadResult(List.of(), List.of(), List.of());
        }

        List<PriceRecord> records = new ArrayList<>(loaded.records());
        long dbRecordCount = 0;
        if (mandiDb != null) {
            try (MandiDb db = new MandiDb(mandiDb)) {
                List<PriceRecord> fromDb = db.loadRecords();
                records.addAll(fromDb);
                dbRecordCount = fromDb.size();
            } catch (SQLException e) {
                System.err.println("Could not read the mandi database: " + e.getMessage());
                System.exit(1);
                return;
            }
        }

        if (records.isEmpty()) {
            System.err.println("No usable price records were loaded from " + dataDir.toAbsolutePath()
                    + (mandiDb != null ? " or " + mandiDb.toAbsolutePath() : ""));
            System.err.println("Every row was rejected or every file was empty. See the import summary below.");
            printImportSummary(loaded, dataDir);
            System.exit(1);
        }

        printImportSummary(loaded, dataDir);
        if (mandiDb != null) {
            ConsolePrinter.kv("AGMARKNET DB records", String.valueOf(dbRecordCount)
                    + "  (" + mandiDb + ")");
        }
        printSyntheticBanner(loaded, dataDir);

        String dataLabel = mandiDb == null
                ? dataDir.toString()
                : dataDir + " + " + mandiDb;
        ConsoleMenu menu = new ConsoleMenu(new PriceService(records), minWeeks)
                .withDataLabel(dataLabel)
                .withDemoSelection(demoCrop, demoMarket);
        if (demo) {
            menu.runDemo();
        } else {
            menu.run();
        }
    }

    private static void printImportSummary(CsvDataLoader.LoadResult loaded, Path dataDir) {
        ConsolePrinter.heading("IMPORT SUMMARY");
        ConsolePrinter.kv("Data folder", dataDir.toAbsolutePath().toString());
        ConsolePrinter.kv("Run date", LocalDate.now().toString());
        ConsolePrinter.kv("Records accepted", String.valueOf(loaded.records().size()));
        ConsolePrinter.kv("Rows rejected", String.valueOf(loaded.rejectedCount()));

        List<CsvDataLoader.Rejection> rejections = loaded.rejections();
        if (!rejections.isEmpty()) {
            ConsolePrinter.subheading("Rejected rows");
            int shown = Math.min(rejections.size(), 20);
            for (int i = 0; i < shown; i++) {
                CsvDataLoader.Rejection rejection = rejections.get(i);
                ConsolePrinter.note(rejection.file() + ":" + rejection.line() + " — " + rejection.reason());
            }
            if (rejections.size() > shown) {
                ConsolePrinter.note("... and " + (rejections.size() - shown) + " more.");
            }
        }

        for (String warning : loaded.warnings()) {
            ConsolePrinter.note("warning: " + warning);
        }
    }

    private static void printSyntheticBanner(CsvDataLoader.LoadResult loaded, Path dataDir) {
        boolean pathSaysTest = dataDir.toString().toLowerCase().contains("testdata");
        boolean sourceSaysTest = loaded.records().stream()
                .anyMatch(record -> record.source().toUpperCase().contains("SYNTHETIC"));
        if (pathSaysTest || sourceSaysTest) {
            ConsolePrinter.banner("SYNTHETIC TEST DATA — every price below was generated for testing. "
                    + "These are NOT real mandi prices and must not be presented as such.");
        }
    }

    private static void usage() {
        System.out.println("Crop Price Console");
        System.out.println();
        System.out.println("  java -cp out cropprice.Main [options]");
        System.out.println();
        System.out.println("  --data <folder>    folder of prepared CSV files (default: " + DEFAULT_DATA_DIR + ")");
        System.out.println("  --mandi-db <file>  AGMARKNET SQLite database to load in addition to the CSV folder");
        System.out.println("  --min-weeks <n>    weekly observations required before forecasting (default: "
                + ForecastService.DEFAULT_MIN_WEEKS + ")");
        System.out.println("  --demo             run a scripted demonstration and exit");
        System.out.println("  --demo-crop <name> crop to show in the demonstration");
        System.out.println("  --demo-market <n>  market to show in the demonstration");
        System.out.println("  --help             show this message");
    }

    private static void fail(String message) {
        System.err.println(message);
        System.exit(2);
    }
}
