package com.naturalist.eol.importer.traits;

import org.jspecify.annotations.Nullable;

import java.io.Closeable;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads RFC 4180 CSV one record at a time, through a buffer of its own, so a file of any size streams. A quoted field
 * keeps its commas, doubled quotes (as one), tabs, carriage returns and newlines as written; outside quotes a record
 * ends at {@code \n}, {@code \r\n} or {@code \r}. A blank line is not a record. A quote inside an unquoted field is
 * kept as text, and an unterminated quoted field ends at the end of the input: the reader judges nothing, the
 * importer's checks do.
 */
final class CsvReader implements Closeable {

    private static final int END = -1;

    private final Reader in;
    private final char[] buffer = new char[1 << 16];
    private int length;
    private int position;
    private final StringBuilder field = new StringBuilder();

    CsvReader(Reader in) {
        this.in = in;
    }

    /** The next record's fields, {@code ""} for an empty one; null at the end of the input. */
    @Nullable
    List<String> next() throws IOException {
        int c = read();
        while (c == '\n' || c == '\r') {
            c = read();
        }
        if (c == END) {
            return null;
        }
        List<String> record = new ArrayList<>();
        field.setLength(0);
        boolean quoted = false;
        while (true) {
            if (quoted) {
                if (c == END) {
                    record.add(field.toString());
                    return record;
                }
                if (c == '"') {
                    int following = read();
                    if (following == '"') {
                        field.append('"');
                    } else {
                        quoted = false;
                        c = following;
                        continue;
                    }
                } else {
                    field.append((char) c);
                }
            } else if (c == ',') {
                record.add(field.toString());
                field.setLength(0);
            } else if (c == '\n' || c == END) {
                record.add(field.toString());
                return record;
            } else if (c == '\r') {
                int following = read();
                if (following != '\n' && following != END) {
                    position--;
                }
                record.add(field.toString());
                return record;
            } else if (c == '"' && field.isEmpty()) {
                quoted = true;
            } else {
                field.append((char) c);
            }
            c = read();
        }
    }

    private int read() throws IOException {
        if (position >= length) {
            length = in.read(buffer, 0, buffer.length);
            position = 0;
            if (length <= 0) {
                length = 0;
                return END;
            }
        }
        return buffer[position++];
    }

    @Override
    public void close() throws IOException {
        in.close();
    }
}
