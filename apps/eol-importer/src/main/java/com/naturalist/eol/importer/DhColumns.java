package com.naturalist.eol.importer;

import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Where each column the importer reads sits in a Dynamic Hierarchy header. Columns are found by name, never by
 * position: release 3.2 reordered them, and renamed {@code authority} to {@code scientificNameAuthorship}, so either
 * name is read as the authorship. {@code higherClassification} and any other column are ignored.
 */
public final class DhColumns {

    static final String AUTHORSHIP = "scientificNameAuthorship";
    static final String OLDER_AUTHORSHIP = "authority";

    /** Every column a row needs, the authorship aside. */
    static final List<String> REQUIRED = List.of("taxonID", "acceptedNameUsageID", "parentNameUsageID",
            "scientificName", "canonicalName", "taxonRank", "taxonomicStatus", "datasetID", "source",
            "furtherInformationURL", "eolID", "Landmark");

    private static final Observer observer = Observer.forClass(DhColumns.class);

    private final int taxonId;
    private final int acceptedNameUsageId;
    private final int parentNameUsageId;
    private final int scientificName;
    private final int canonicalName;
    private final int authorship;
    private final int taxonRank;
    private final int taxonomicStatus;
    private final int datasetId;
    private final int source;
    private final int furtherInformationUrl;
    private final int eolId;
    private final int landmark;

    private DhColumns(Map<String, Integer> positions) {
        taxonId = positions.get("taxonID");
        acceptedNameUsageId = positions.get("acceptedNameUsageID");
        parentNameUsageId = positions.get("parentNameUsageID");
        scientificName = positions.get("scientificName");
        canonicalName = positions.get("canonicalName");
        authorship = positions.containsKey(AUTHORSHIP) ? positions.get(AUTHORSHIP) : positions.get(OLDER_AUTHORSHIP);
        taxonRank = positions.get("taxonRank");
        taxonomicStatus = positions.get("taxonomicStatus");
        datasetId = positions.get("datasetID");
        source = positions.get("source");
        furtherInformationUrl = positions.get("furtherInformationURL");
        eolId = positions.get("eolID");
        landmark = positions.get("Landmark");
    }

    /**
     * The columns of {@code header}, a tab-separated header row. Refuses, with an {@link IllegalArgumentException}
     * naming every one, a header that lacks a required column.
     */
    public static DhColumns of(String header) {
        Map<String, Integer> positions = new HashMap<>();
        String[] names = header == null ? new String[0] : withoutLineEnd(header).split("\t", -1);
        for (int i = 0; i < names.length; i++) {
            positions.putIfAbsent(names[i].strip(), i);
        }
        List<String> missing = new ArrayList<>();
        for (String column : REQUIRED) {
            if (!positions.containsKey(column)) {
                missing.add(column);
            }
        }
        if (!positions.containsKey(AUTHORSHIP) && !positions.containsKey(OLDER_AUTHORSHIP)) {
            missing.add(AUTHORSHIP);
        }
        observer.state("of", s -> s
                .isTrue(missing.isEmpty(), "requiredColumnsPresent"))
                .throwWhenInvalid(() -> new IllegalArgumentException(
                        "The hierarchy file's header lacks the required columns " + String.join(", ", missing)));
        return new DhColumns(positions);
    }

    /** The row {@code line} holds; a cell past the end of a short line reads as {@code ""}. */
    public DhRow row(String line) {
        String[] cells = withoutLineEnd(line).split("\t", -1);
        return new DhRow(cell(cells, taxonId), cell(cells, acceptedNameUsageId), cell(cells, parentNameUsageId),
                cell(cells, scientificName), cell(cells, canonicalName), cell(cells, authorship),
                cell(cells, taxonRank), cell(cells, taxonomicStatus), cell(cells, datasetId), cell(cells, source),
                cell(cells, furtherInformationUrl), cell(cells, eolId), cell(cells, landmark));
    }

    private static String cell(String[] cells, int position) {
        return position < cells.length ? cells[position] : "";
    }

    private static String withoutLineEnd(String line) {
        return line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
    }
}
