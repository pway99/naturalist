package com.naturalist.identification;

import org.jspecify.annotations.Nullable;

/** Writes a new rank's four Durrell descriptions and diagnostic features, worded for the receiving domain's expert. */
public interface RankDescriptionWriter {

    /**
     * Describes {@code taxonName} as an {@code expertWord} would, grounded in {@code sourceText} when given (an
     * authority's page for the taxon), and fills {@code extras}' fields when given. Never throws for a failed
     * generation: it answers {@link com.naturalist.fieldnotes.Description#PLACEHOLDER}, marked
     * {@link RankDescription#fallback()}.
     */
    RankDescription describe(String taxonName, String expertWord, @Nullable String sourceText,
                             @Nullable ReceiverExtrasSchema extras);
}
