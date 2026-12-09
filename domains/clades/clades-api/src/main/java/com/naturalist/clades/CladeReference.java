package com.naturalist.clades;

import com.naturalist.authority.CitationName;
import com.naturalist.ddd.Entity;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * One citation that recognises a clade: the published source a student is pointed to, above all for a clade EOL's
 * tree does not have. A child of {@link CladeInfo} inside the {@link Clade} aggregate. {@code citation} names a
 * library citation by slug; the library holds the citation itself, and the {@link CladeCommand} checks it is there.
 */
public record CladeReference(
        CladeReferenceId id,
        CladeName clade,
        CitationName citation
) implements Entity<CladeReferenceId> {

    /** A new reference, with a freshly minted id. */
    public static CladeReference of(CladeName clade, CitationName citation) {
        return new CladeReference(CladeReferenceId.create(), clade, citation);
    }

    public static CladeReference of(CladeReferenceId id, CladeName clade, CitationName citation) {
        return new CladeReference(id, clade, citation);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .entityName(clade, "clade")
                .entityName(citation, "citation");
    }
}
