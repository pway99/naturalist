package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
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

    private static final Observer observer = Observer.forClass(EolPlacement.class);

    public boolean isPlaced() {
        return placed != null;
    }

    /** True when a step of the lineage has exactly this canonical name (case-sensitive). */
    public boolean lineageContains(String canonicalName) {
        MethodObserver methodObserver = observer.forMethod("lineageContains");
        methodObserver.arguments(i -> i.notBlank(canonicalName, "canonicalName"))
                .throwWhenInvalid();
        if (lineage == null) {
            return false;
        }
        methodObserver.state(s -> s
                .notNull(lineage.steps(), "lineageSteps")
                .noNullElements(lineage.steps(), "lineageSteps"))
                .throwWhenInvalid();
        return lineage.steps().stream()
                .anyMatch(step -> canonicalName.equals(step.canonicalName()));
    }

    /** True unless both are present and the lineage's last step is not the placed taxon. */
    private boolean lineageEndsAtPlaced() {
        if (placed == null || lineage == null || lineage.steps() == null || lineage.steps().isEmpty()) {
            return true;
        }
        EolLineage.Step last = lineage.steps().getLast();
        return last != null && Objects.equals(last.taxon(), placed.name());
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntityOrNull(placed, "placed")
                .readModelOrNull(lineage, "lineage")
                .isTrue((placed == null) == (lineage == null), "placedIffLineage")
                .isTrue(lineageEndsAtPlaced(), "lineageEndsAtPlaced")
                .valueObjectCollection(findings, "findings")
                .entityName(release, "release");
    }
}
