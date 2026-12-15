package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * Where a proposed lineage lands in EOL's hierarchy: the taxon it was placed at and that taxon's lineage,
 * both absent when nothing matched, plus a finding per proposed name.
 */
public record EolPlacement(
        @Nullable EolTaxon placed,
        @Nullable EolLineage lineage,
        List<EolFinding> findings,
        EolReleaseName release
) implements ReadModel {

    public boolean isPlaced() {
        return placed != null;
    }

    /** True when a step of the lineage has exactly this canonical name (case-sensitive). */
    public boolean lineageContains(String canonicalName) {
        return lineage != null && lineage.steps().stream()
                .anyMatch(step -> step.canonicalName().equals(canonicalName));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntityOrNull(placed, "placed")
                .readModelOrNull(lineage, "lineage")
                .isTrue((placed == null) == (lineage == null), "placedIffLineage")
                .notNull(findings, "findings")
                .valueObjectCollection(findings, "findings")
                .entityName(release, "release");
    }
}
