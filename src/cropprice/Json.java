package cropprice;

import java.time.LocalDate;
import java.util.Map;

/**
 * Minimal JSON writer for the read-only web demo.
 *
 * <p>Supports the small set of types the API builds: maps, iterables, strings, numbers,
 * booleans, {@link LocalDate} and {@code null}. Non-finite doubles become {@code null}
 * because JSON has no NaN or Infinity.
 */
public final class Json {

    private Json() {
    }

    public static String write(Object value) {
        StringBuilder out = new StringBuilder(512);
        append(out, value);
        return out.toString();
    }

    private static void append(StringBuilder out, Object value) {
        if (value == null) {
            out.append("null");
            return;
        }
        if (value instanceof String text) {
            quote(out, text);
            return;
        }
        if (value instanceof LocalDate date) {
            quote(out, date.toString());
            return;
        }
        if (value instanceof Boolean flag) {
            out.append(flag);
            return;
        }
        if (value instanceof Double number) {
            if (number.isNaN() || number.isInfinite()) {
                out.append("null");
            } else {
                out.append(number);
            }
            return;
        }
        if (value instanceof Float number) {
            if (number.isNaN() || number.isInfinite()) {
                out.append("null");
            } else {
                out.append(number);
            }
            return;
        }
        if (value instanceof Number number) {
            out.append(number);
            return;
        }
        if (value instanceof Map<?, ?> map) {
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) {
                    out.append(',');
                }
                first = false;
                quote(out, String.valueOf(entry.getKey()));
                out.append(':');
                append(out, entry.getValue());
            }
            out.append('}');
            return;
        }
        if (value instanceof Iterable<?> items) {
            out.append('[');
            boolean first = true;
            for (Object item : items) {
                if (!first) {
                    out.append(',');
                }
                first = false;
                append(out, item);
            }
            out.append(']');
            return;
        }
        quote(out, String.valueOf(value));
    }

    private static void quote(StringBuilder out, String text) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }
}
