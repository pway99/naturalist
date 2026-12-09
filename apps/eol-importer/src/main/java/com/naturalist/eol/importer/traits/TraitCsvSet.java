package com.naturalist.eol.importer.traits;

import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The TraitBank CSV set the export step writes (apps/eol-importer/src/main/neo4j/README.md): nine CSV files and
 * {@code source.txt} in one directory. {@link #open} refuses, before anything else happens, a directory that lacks a
 * file or whose file lacks a column the importer reads, naming every one. Columns are found by header name, never by
 * position; a column the importer does not read is ignored. An empty field reads as null.
 */
public final class TraitCsvSet {

    static final String SOURCE = "source.txt";
    private static final int MAX_DESCRIPTION = 240;

    private static final Observer observer = Observer.forClass(TraitCsvSet.class);

    /** One file of the set and the columns the importer reads from it. */
    public enum File {
        TRAITS("traits.csv", List.of("eol_pk", "page_id", "resource_id", "predicate", "value_term", "object_page_id",
            "literal", "measurement", "units", "normal_measurement", "normal_units", "scientific_name", "source",
            "citation", "method", "remarks", "sample_size", "sex", "life_stage", "statistical_method")),
        PEOPLE("trait_people.csv", List.of("eol_pk", "role", "term")),
        METADATA("metadata.csv", List.of("eol_pk", "predicate", "value_term", "literal", "measurement", "units")),
        TRAIT_METADATA("trait_metadata.csv", List.of("trait_pk", "metadata_pk", "position")),
        INFERRED("inferred.csv", List.of("page_id", "trait_pk")),
        TERMS("terms.csv", List.of("uri", "label", "kind")),
        TERM_PARENTS("term_parents.csv", List.of("uri", "parent_uri")),
        RESOURCES("resources.csv", List.of("resource_id", "repository_id", "name", "description")),
        UNREADABLE("unreadable.csv", List.of("node_id", "eol_pk", "error"));

        private final String fileName;
        private final List<String> columns;

        File(String fileName, List<String> columns) {
            this.fileName = fileName;
            this.columns = columns;
        }

        public String fileName() {
            return fileName;
        }

        public List<String> columns() {
            return columns;
        }
    }

    private final Path directory;
    private final Map<String, String> source;

    private TraitCsvSet(Path directory, Map<String, String> source) {
        this.directory = directory;
        this.source = source;
    }

    /** Opens the set in {@code directory}, checking every file's header and reading {@value #SOURCE}. */
    public static TraitCsvSet open(Path directory) {
        MethodObserver methodObserver = observer.forMethod("open");
        methodObserver.arguments(i -> i
                .notNull(directory, "directory"))
                .throwWhenInvalid();
        methodObserver.state(s -> s
                .isTrue(Files.isDirectory(directory), "directoryExists"))
                .throwWhenInvalid(() -> new IllegalArgumentException(directory + " is not a directory"));
        List<String> problems = new ArrayList<>();
        for (File file : File.values()) {
            Path path = directory.resolve(file.fileName());
            if (!Files.isRegularFile(path)) {
                problems.add(file.fileName() + " is missing");
                continue;
            }
            Map<String, Integer> positions = header(path, methodObserver);
            for (String column : file.columns()) {
                if (!positions.containsKey(column)) {
                    problems.add(file.fileName() + " lacks the column " + column);
                }
            }
        }
        Path sourcePath = directory.resolve(SOURCE);
        if (!Files.isRegularFile(sourcePath)) {
            problems.add(SOURCE + " is missing");
        }
        methodObserver.state(s -> s
                .isTrue(problems.isEmpty(), "completeCsvSet"))
                .throwWhenInvalid(() -> new IllegalArgumentException("The TraitBank CSV set in " + directory
                        + " is incomplete: " + String.join("; ", problems) + ". Nothing was changed."));
        return new TraitCsvSet(directory, readSource(sourcePath, methodObserver));
    }

    /** The {@code key=value} lines of {@value #SOURCE}, in their order. */
    public Map<String, String> source() {
        return source;
    }

    /** A fresh reader of {@code file}'s rows, after its header; the caller closes it. */
    public Rows rows(File file) {
        MethodObserver methodObserver = observer.forMethod("rows");
        methodObserver.arguments(i -> i
                .notNull(file, "file"))
                .throwWhenInvalid();
        Path path = directory.resolve(file.fileName());
        CsvReader reader = reader(path, methodObserver);
        try {
            return new Rows(file, reader, positions(reader.next()));
        } catch (IOException e) {
            methodObserver.noticeError("headerRead", e, Handling.WRAPPED);
            closeQuietly(reader, methodObserver);
            throw new UncheckedIOException("Cannot read " + path, e);
        }
    }

    /** The rows of one file, read by column name. */
    public static final class Rows implements Closeable {

        private final File file;
        private final CsvReader reader;
        private final Map<String, Integer> positions;
        private @Nullable List<String> current;

        private Rows(File file, CsvReader reader, Map<String, Integer> positions) {
            this.file = file;
            this.reader = reader;
            this.positions = positions;
        }

        /** Moves to the next row; false at the end of the file. */
        public boolean next() throws IOException {
            current = reader.next();
            return current != null;
        }

        /** The current row's {@code column}: null when empty, or past the end of a short row. */
        public @Nullable String get(String column) {
            Integer position = positions.get(column);
            if (current == null || position == null || position >= current.size()) {
                return null;
            }
            String value = current.get(position);
            return value.isEmpty() ? null : value;
        }

        /** The current row as {@code column=value} pairs of the columns the importer reads, shortened, for a report. */
        public String describe() {
            List<String> cells = new ArrayList<>();
            for (String column : file.columns()) {
                String value = get(column);
                if (value != null) {
                    cells.add(column + "=" + (value.length() > 80 ? value.substring(0, 80) + "…" : value));
                }
            }
            String described = file.fileName() + ": " + String.join(", ", cells);
            return described.length() > MAX_DESCRIPTION ? described.substring(0, MAX_DESCRIPTION) + "…" : described;
        }

        @Override
        public void close() throws IOException {
            reader.close();
        }
    }

    private static Map<String, Integer> header(Path path, MethodObserver methodObserver) {
        CsvReader reader = reader(path, methodObserver);
        try (reader) {
            return positions(reader.next());
        } catch (IOException e) {
            methodObserver.noticeError("headerRead", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot read " + path, e);
        }
    }

    private static Map<String, Integer> positions(@Nullable List<String> header) {
        Map<String, Integer> positions = new HashMap<>();
        if (header == null) {
            return positions;
        }
        for (int i = 0; i < header.size(); i++) {
            String name = header.get(i).strip();
            if (i == 0 && name.startsWith("﻿")) {
                name = name.substring(1);
            }
            positions.putIfAbsent(name, i);
        }
        return positions;
    }

    private static CsvReader reader(Path path, MethodObserver methodObserver) {
        try {
            return new CsvReader(new InputStreamReader(Files.newInputStream(path), StandardCharsets.UTF_8));
        } catch (IOException e) {
            methodObserver.noticeError("fileOpen", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot open " + path, e);
        }
    }

    private static Map<String, String> readSource(Path path, MethodObserver methodObserver) {
        Map<String, String> source = new LinkedHashMap<>();
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                int equals = line.indexOf('=');
                if (equals > 0) {
                    source.put(line.substring(0, equals).strip(), line.substring(equals + 1).strip());
                }
            }
        } catch (IOException e) {
            methodObserver.noticeError("sourceRead", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot read " + path, e);
        }
        return source;
    }

    private static void closeQuietly(CsvReader reader, MethodObserver methodObserver) {
        try {
            reader.close();
        } catch (IOException e) {
            methodObserver.noticeError("readerClose", e, Handling.SWALLOWED);
        }
    }
}
