package com.naturalist.eol.importer;

/**
 * One line of a Dynamic Hierarchy {@code taxon.tsv}, as written: every cell verbatim, a missing or empty cell as
 * {@code ""}. {@link DhRowCheck} decides what it is; {@code higherClassification} is not read.
 */
public record DhRow(
        String taxonId,
        String acceptedNameUsageId,
        String parentNameUsageId,
        String scientificName,
        String canonicalName,
        String authorship,
        String taxonRank,
        String taxonomicStatus,
        String datasetId,
        String source,
        String furtherInformationUrl,
        String eolId,
        String landmark
) {
}
