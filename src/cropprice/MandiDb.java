package cropprice;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Read-only access to the AGMARKNET mandi price database produced by the Agmarknet 2.0
 * puller ({@code agmarknet/puller.py}).
 *
 * <p>Rows map 1:1 onto {@link PriceRecord}, so database records flow through the same
 * {@link PriceService} pipeline as the prepared CSV files. The AGMARKNET report API does not
 * publish a grade, so every record carries {@code "Other"} — the same default the CSV loader
 * applies when the column is absent.
 *
 * <p>Only rows that satisfy the project's price invariants (positive prices,
 * {@code min <= modal <= max}) are returned; anything else is filtered out in SQL rather
 * than repaired.
 *
 * <p>Usage: {@code java -cp out:lib/* cropprice.Main --mandi-db agmarknet/karnataka.db}
 */
public final class MandiDb implements AutoCloseable {

    /** Source label carried by every record read from the database. */
    public static final String SOURCE = "AGMARKNET";

    /** Source type paired with {@link #SOURCE}; mirrors Main's OFFICIAL_DOWNLOADED convention. */
    public static final String SOURCE_TYPE = "OFFICIAL_DOWNLOADED";

    private static final String SELECT_ALL = """
            SELECT date, state, district, market, commodity, variety,
                   min_price, max_price, modal_price, price_unit
              FROM prices
             WHERE min_price > 0 AND max_price > 0 AND modal_price > 0
               AND min_price <= max_price
               AND modal_price >= min_price AND modal_price <= max_price
             ORDER BY date, district, market, commodity, variety""";

    private static final String SELECT_LATEST = """
            SELECT date, state, district, market, commodity, variety,
                   min_price, max_price, modal_price, price_unit
              FROM prices
             WHERE date = (SELECT MAX(date) FROM prices)
               AND min_price > 0 AND max_price > 0 AND modal_price > 0
               AND min_price <= max_price
               AND modal_price >= min_price AND modal_price <= max_price
             ORDER BY district, market, commodity, variety""";

    private final Connection connection;

    /** Opens the database file; the file must already exist. */
    public MandiDb(Path dbFile) throws SQLException {
        if (!dbFile.toFile().isFile()) {
            throw new SQLException("database not found: " + dbFile.toAbsolutePath());
        }
        this.connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.toAbsolutePath());
    }

    /** Every valid price row in the database, oldest observation first. */
    public List<PriceRecord> loadRecords() throws SQLException {
        return query(SELECT_ALL);
    }

    /** Rows of the most recent observation date — a district-wise snapshot. */
    public List<PriceRecord> loadLatestDay() throws SQLException {
        return query(SELECT_LATEST);
    }

    /**
     * Rows whose commodity name matches {@code commodity} ignoring case and surrounding
     * whitespace, e.g. {@code recordsFor("Onion")}.
     */
    public List<PriceRecord> recordsFor(String commodity) throws SQLException {
        String sql = """
              SELECT date, state, district, market, commodity, variety,
                     min_price, max_price, modal_price, price_unit
                FROM prices
               WHERE commodity = ?
                 AND min_price > 0 AND max_price > 0 AND modal_price > 0
                 AND min_price <= max_price
                 AND modal_price >= min_price AND modal_price <= max_price
               ORDER BY date, district, market, variety""";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, commodity.trim());
            return read(statement);
        }
    }

    /** Distinct district names present in the database, alphabetically. */
    public List<String> districts() throws SQLException {
        try (var statement = connection.createStatement();
             var result = statement.executeQuery(
                     "SELECT DISTINCT district FROM prices WHERE district IS NOT NULL "
                             + "AND district <> '' ORDER BY district")) {
            List<String> names = new ArrayList<>();
            while (result.next()) {
                names.add(result.getString(1));
            }
            return names;
        }
    }

    /** Value of {@code MAX(date)} — the newest observation date stored. */
    public LocalDate latestDate() throws SQLException {
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT MAX(date) FROM prices")) {
            return result.next() ? LocalDate.parse(result.getString(1)) : null;
        }
    }

    /** Number of price rows stored, regardless of validity filters. */
    public long rowCount() throws SQLException {
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT COUNT(*) FROM prices")) {
            return result.next() ? result.getLong(1) : 0L;
        }
    }

    private List<PriceRecord> query(String sql) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            return read(statement);
        }
    }

    private List<PriceRecord> read(PreparedStatement statement) throws SQLException {
        List<PriceRecord> records = new ArrayList<>();
        try (ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                records.add(new PriceRecord(
                        SOURCE,
                        SOURCE_TYPE,
                        result.getString("commodity"),
                        result.getString("market"),
                        orEmpty(result.getString("district")),
                        orEmpty(result.getString("state")),
                        orDefault(result.getString("variety")),
                        "Other",
                        LocalDate.parse(result.getString("date")),
                        result.getDouble("min_price"),
                        result.getDouble("max_price"),
                        result.getDouble("modal_price"),
                        normalizeUnit(result.getString("price_unit"))));
            }
        }
        return records;
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private static String orDefault(String value) {
        return value == null || value.isBlank() ? "Other" : value.trim();
    }

    /** Maps API units such as {@code "Rs./Quintal"} onto the project's canonical spellings. */
    private static String normalizeUnit(String raw) {
        String value = raw == null ? "" : raw.toLowerCase(Locale.ROOT)
                .replace("\u20B9", "rs")
                .replace(".", "")
                .replace(" ", "");
        return switch (value) {
            case "rs/kg", "inr/kg", "rsperkg" -> "Rs/kg";
            default -> "Rs/quintal";
        };
    }

    @Override
    public void close() throws SQLException {
        connection.close();
    }
}
