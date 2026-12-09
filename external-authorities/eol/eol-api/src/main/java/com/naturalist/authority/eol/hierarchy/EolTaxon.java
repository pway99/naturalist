package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * An accepted taxon in EOL's hierarchy. The root, Life, has no parent. {@code canonicalName} is the
 * name without authorship or rank markers; {@code scientificName} is as published.
 */
public record EolTaxon(
        EolTaxonName name,
        @Nullable EolTaxonName parent,
        String scientificName,
        String canonicalName,
        @Nullable String authorship,
        @Nullable EolRank rank,
        @Nullable EolPageId pageId,
        @Nullable EolLandmark landmark,
        EolProvenance provenance
) implements NamedEntity<EolTaxonName> {

    /** True unless the taxon is its own parent. */
    boolean notOwnParent() {
        return parent == null || !parent.equals(name);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .entityNameOrNull(parent, "parent")
                .isTrue(notOwnParent(), "notOwnParent")
                .notBlank(scientificName, "scientificName")
                .notBlank(canonicalName, "canonicalName")
                .namedValueOrNull(rank, "rank")
                .namedValueOrNull(pageId, "pageId")
                .namedValueOrNull(landmark, "landmark")
                .valueObject(provenance, "provenance");
    }
}
