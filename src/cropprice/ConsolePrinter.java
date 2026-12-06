package cropprice;

import java.util.List;
import java.util.Locale;

/** Formatted text output. Every result must be readable without a graphical interface. */
public final class ConsolePrinter {

    private static final int WIDTH = 78;

    private ConsolePrinter() {
    }

    public static void heading(String title) {
        System.out.println();
        System.out.println("=".repeat(WIDTH));
        System.out.println(title);
        System.out.println("=".repeat(WIDTH));
    }

    public static void subheading(String title) {
        System.out.println();
        System.out.println(title);
        System.out.println("-".repeat(Math.min(WIDTH, Math.max(8, title.length()))));
    }

    public static void kv(String key, String value) {
        System.out.printf("  %-24s %s%n", key + ":", value);
    }

    public static void note(String text) {
        System.out.println("  " + text);
    }

    public static void warning(String text) {
        System.out.println();
        System.out.println("  !! " + text);
    }

    public static void banner(String text) {
        System.out.println();
        System.out.println("*".repeat(WIDTH));
        for (String line : wrap(text, WIDTH - 4)) {
            System.out.println("  " + line);
        }
        System.out.println("*".repeat(WIDTH));
    }

    public static void table(String[] headers, boolean[] rightAligned, List<String[]> rows) {
        int[] widths = new int[headers.length];
        for (int i = 0; i < headers.length; i++) {
            widths[i] = headers[i].length();
        }
        for (String[] row : rows) {
            for (int i = 0; i < headers.length && i < row.length; i++) {
                widths[i] = Math.max(widths[i], row[i].length());
            }
        }

        StringBuilder header = new StringBuilder();
        for (int i = 0; i < headers.length; i++) {
            header.append(pad(headers[i], widths[i], rightAligned[i]));
            if (i < headers.length - 1) {
                header.append("  ");
            }
        }
        System.out.println(header);
        System.out.println("-".repeat(header.length()));

        for (String[] row : rows) {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < headers.length; i++) {
                String value = i < row.length ? row[i] : "";
                line.append(pad(value, widths[i], rightAligned[i]));
                if (i < headers.length - 1) {
                    line.append("  ");
                }
            }
            System.out.println(line);
        }
    }

    public static String money(double value) {
        return String.format(Locale.ENGLISH, "%,.2f", value);
    }

    public static String percent(double value) {
        return Double.isNaN(value) ? "n/a" : String.format(Locale.ENGLISH, "%.2f%%", value);
    }

    public static String num(double value) {
        return String.format(Locale.ENGLISH, "%.2f", value);
    }

    private static String pad(String value, int width, boolean rightAligned) {
        if (value.length() >= width) {
            return value;
        }
        String fill = " ".repeat(width - value.length());
        return rightAligned ? fill + value : value + fill;
    }

    private static List<String> wrap(String text, int width) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (current.length() > 0 && current.length() + 1 + word.length() > width) {
                lines.add(current.toString());
                current.setLength(0);
            }
            if (current.length() > 0) {
                current.append(' ');
            }
            current.append(word);
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }
}
