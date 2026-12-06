package cropprice;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal RFC 4180 CSV reader.
 *
 * <p>Handles quoted fields, commas inside quotes, escaped double quotes, CRLF and a UTF-8 BOM.
 * A naive {@code split(",")} would corrupt rows such as {@code "Azadpur, Delhi"}.
 */
public final class Csv {

    private Csv() {
    }

    public static List<List<String>> readAll(Reader reader) throws IOException {
        StringBuilder sb = new StringBuilder();
        char[] buffer = new char[8192];
        int read;
        while ((read = reader.read(buffer)) != -1) {
            sb.append(buffer, 0, read);
        }
        return parse(sb.toString());
    }

    static List<List<String>> parse(String text) {
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1);
        }

        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        int i = 0;

        while (i < text.length()) {
            char c = text.charAt(i);

            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i += 2;
                        continue;
                    }
                    quoted = false;
                    i++;
                    continue;
                }
                field.append(c);
                i++;
                continue;
            }

            switch (c) {
                case '"' -> {
                    quoted = true;
                    i++;
                }
                case ',' -> {
                    row.add(field.toString());
                    field.setLength(0);
                    i++;
                }
                case '\r' -> i++;
                case '\n' -> {
                    row.add(field.toString());
                    field.setLength(0);
                    rows.add(row);
                    row = new ArrayList<>();
                    i++;
                }
                default -> {
                    field.append(c);
                    i++;
                }
            }
        }

        if (field.length() > 0 || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row);
        }

        rows.removeIf(r -> r.size() == 1 && r.get(0).isBlank());
        return rows;
    }
}
