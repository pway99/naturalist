package com.naturalist.eol.importer.traits;

import com.naturalist.eol.importer.CopyRows;
import org.jspecify.annotations.Nullable;
import org.postgresql.copy.CopyManager;

import java.io.IOException;
import java.io.StringReader;
import java.sql.SQLException;

/**
 * Rows on their way into one staging table through {@code COPY}, sent every {@value #ROWS} rows or
 * {@value #CHARS} characters, whichever comes first, so a file of any size streams in bounded memory.
 */
final class CopyBatch {

    private static final int ROWS = 20_000;
    private static final int CHARS = 8 << 20;

    private final CopyManager copy;
    private final String sql;
    private final StringBuilder rows = new StringBuilder();
    private int count;

    CopyBatch(CopyManager copy, String table, String columns) {
        this.copy = copy;
        this.sql = "COPY " + table + " (" + columns + ") FROM STDIN";
    }

    void add(@Nullable String... values) throws SQLException, IOException {
        CopyRows.append(rows, values);
        count++;
        if (count >= ROWS || rows.length() >= CHARS) {
            flush();
        }
    }

    void flush() throws SQLException, IOException {
        if (count == 0) {
            return;
        }
        copy.copyIn(sql, new StringReader(rows.toString()));
        rows.setLength(0);
        count = 0;
    }
}
