package com.naturalist.eol.importer;

import org.jspecify.annotations.Nullable;

/**
 * Lines of Postgres {@code COPY}'s text format: tab-separated, {@code \N} for null, and a backslash escape for a
 * backslash, tab, newline or carriage return inside a value, so any text round-trips byte for byte.
 */
public final class CopyRows {

    private CopyRows() {
    }

    /** Appends one row of {@code values} to {@code rows}, ending it with a newline. */
    public static void append(StringBuilder rows, @Nullable String... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                rows.append('\t');
            }
            String value = values[i];
            if (value == null) {
                rows.append("\\N");
                continue;
            }
            for (int c = 0; c < value.length(); c++) {
                char ch = value.charAt(c);
                switch (ch) {
                    case '\\' -> rows.append("\\\\");
                    case '\t' -> rows.append("\\t");
                    case '\n' -> rows.append("\\n");
                    case '\r' -> rows.append("\\r");
                    default -> rows.append(ch);
                }
            }
        }
        rows.append('\n');
    }
}
