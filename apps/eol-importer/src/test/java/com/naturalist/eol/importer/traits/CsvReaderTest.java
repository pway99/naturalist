package com.naturalist.eol.importer.traits;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CsvReaderTest {

    private static List<List<String>> read(String csv) throws IOException {
        List<List<String>> records = new ArrayList<>();
        try (CsvReader reader = new CsvReader(new StringReader(csv))) {
            for (List<String> record = reader.next(); record != null; record = reader.next()) {
                records.add(record);
            }
        }
        return records;
    }

    @Test
    void quotedFields_keepCommasQuotesTabsAndLineBreaks() throws IOException {
        assertThat(read("a,\"b, \"\"c\"\"\td\r\ne\nf\",g\n"))
                .containsExactly(List.of("a", "b, \"c\"\td\r\ne\nf", "g"));
    }

    @Test
    void recordsEndAtAnyLineBreak_andBlankLinesAreNotRecords() throws IOException {
        assertThat(read("a,b\r\n\nc,d\re,f"))
                .containsExactly(List.of("a", "b"), List.of("c", "d"), List.of("e", "f"));
    }

    @Test
    void emptyFields_readAsEmpty_includingTheLast() throws IOException {
        assertThat(read(",x,\n\"\",,\"\"\n"))
                .containsExactly(List.of("", "x", ""), List.of("", "", ""));
    }

    @Test
    void aLongField_crossesTheBuffer() throws IOException {
        String text = "y".repeat(200_000);
        assertThat(read("\"" + text + "\",z\n")).containsExactly(List.of(text, "z"));
    }
}
