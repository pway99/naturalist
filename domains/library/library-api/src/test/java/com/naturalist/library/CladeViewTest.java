package com.naturalist.library;

import com.naturalist.clades.CladeName;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class CladeViewTest {

    private static final Observer observer = Observer.forClass(CladeViewTest.class);

    @Test
    void validViewPassesAllInvariants() {
        MethodObserver methodObserver = observer.forMethod("validViewPassesAllInvariants");
        CladeView view = new CladeView(
                step("lepidoptera", "Lepidoptera", Optional.of(LinealRank.ORDER)),
                List.of(
                        step("eukaryota", "Eukaryota", Optional.empty()),
                        step("animalia", "Animalia", Optional.of(LinealRank.KINGDOM))),
                List.of(
                        step("papilionoidea", "Papilionoidea", Optional.empty())));

        InvariantObservation result = methodObserver.observable(view, "view");

        assertThat(result.violations()).isEmpty();
    }

    private static CladeStep step(String name, String displayName, Optional<LinealRank> rank) {
        return CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of(name), displayName, null, rank,
                CladeRegion.ANIMAL, null, List.of());
    }

    @Test
    void nullComponentsProduceExpectedViolations() {
        MethodObserver methodObserver = observer.forMethod("nullComponentsProduceExpectedViolations");
        CladeView view = new CladeView(null, null, null);

        InvariantObservation result = methodObserver.observable(view, "view");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".view.subject",
                        ".view.ancestry",
                        ".view.children");
    }
}
