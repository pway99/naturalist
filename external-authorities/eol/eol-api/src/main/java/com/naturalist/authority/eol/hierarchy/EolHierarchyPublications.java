package com.naturalist.authority.eol.hierarchy;

/**
 * Outward port to where the DH is published (Zenodo). Every DH upload belongs to one Zenodo concept record, so
 * asking about any member answers the newest upload.
 */
public interface EolHierarchyPublications {

    /** The concept record every DH upload belongs to: the record to ask about before any release is imported. */
    String CONCEPT_RECORD = "13239662";

    /**
     * The newest upload in the concept {@code zenodoRecord} belongs to. Throws a {@link RuntimeException} when the
     * answer cannot be had (no connection, a timeout, an error status, a body that is not a record).
     */
    PublishedRelease latest(String zenodoRecord);
}
