package com.naturalist.library;

import com.naturalist.clades.CladeName;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;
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
                        step("papilionoidea", "Papilionoidea", Optional.empty())),
                Map.of(
                        CladeName.of("lepidoptera"), List.of(step("papilionoidea", "Papilionoidea", Optional.empty())),
                        CladeName.of("eukaryota"), List.of(step("animalia", "Animalia", Optional.of(LinealRank.KINGDOM)))));

        InvariantObservation result = methodObserver.observable(view, "view");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void cladeAncestry_keepsTheCladesInOrder_withoutThePlainEolNodes() {
        CladeStep eukaryota = step("eukaryota", "Eukaryota", Optional.empty());
        CladeStep opisthokonta = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Opisthokonta", null, null,
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());
        CladeStep animalia = step("animalia", "Animalia", Optional.of(LinealRank.KINGDOM));
        CladeStep troidini = CladeStep.of(CladeStep.Kind.BETWEEN_RUNGS, CladeName.of("troidini"), "Troidini", null,
                null, Optional.empty(), CladeRegion.ANIMAL, null, List.of());
        CladeView view = new CladeView(step("lepidoptera", "Lepidoptera", Optional.of(LinealRank.ORDER)),
                List.of(eukaryota, opisthokonta, animalia, troidini), List.of(), Map.of());

        assertThat(view.cladeAncestry()).containsExactly(eukaryota, animalia, troidini);
    }

    @Test
    void cladeAncestry_ofNoAncestry_isEmpty() {
        CladeView view = new CladeView(step("life", "Life", Optional.empty()), null, List.of(), Map.of());

        assertThat(view.cladeAncestry()).isEmpty();
    }

    private static CladeStep step(String name, String displayName, Optional<LinealRank> rank) {
        return CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of(name), displayName, null, null, rank,
                CladeRegion.ANIMAL, null, List.of());
    }

    @Test
    void nullComponentsProduceExpectedViolations() {
        MethodObserver methodObserver = observer.forMethod("nullComponentsProduceExpectedViolations");
        CladeView view = new CladeView(null, null, null, null);

        InvariantObservation result = methodObserver.observable(view, "view");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".view.subject",
                        ".view.ancestry",
                        ".view.children",
                        ".view.narrower");
    }

    @Test
    void anInvalidNarrowerStepIsAViolation() {
        MethodObserver methodObserver = observer.forMethod("anInvalidNarrowerStepIsAViolation");
        CladeStep subject = step("lepidoptera", "Lepidoptera", Optional.of(LinealRank.ORDER));
        CladeView view = new CladeView(subject, List.of(), List.of(),
                Map.of(CladeName.of("lepidoptera"), List.of(step("papilionoidea", " ", Optional.empty()))));

        InvariantObservation result = methodObserver.observable(view, "view");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .anySatisfy(name -> assertThat(name).startsWith(".view.narrower.steps"));
    }

    @Test
    void aNarrowerKeyThatIsNoCladeNameIsAViolation() {
        MethodObserver methodObserver = observer.forMethod("aNarrowerKeyThatIsNoCladeNameIsAViolation");
        CladeStep subject = step("lepidoptera", "Lepidoptera", Optional.of(LinealRank.ORDER));
        CladeView view = new CladeView(subject, List.of(), List.of(),
                Map.of(CladeName.of("Not A Slug"), List.of()));

        InvariantObservation result = methodObserver.observable(view, "view");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".view.narrower.clade");
    }

    @Test
    void anAbsentNarrowerListIsAViolation() {
        MethodObserver methodObserver = observer.forMethod("anAbsentNarrowerListIsAViolation");
        CladeStep subject = step("lepidoptera", "Lepidoptera", Optional.of(LinealRank.ORDER));
        CladeView view = new CladeView(subject, List.of(), null,
                Collections.singletonMap(CladeName.of("lepidoptera"), null));

        InvariantObservation result = methodObserver.observable(view, "view");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".view.children", ".view.narrower.steps");
    }

    @Test
    void aSubjectWhoseNarrowerEntryIsNotItsChildrenIsAViolation() {
        MethodObserver methodObserver = observer.forMethod("aSubjectWhoseNarrowerEntryIsNotItsChildrenIsAViolation");
        CladeStep subject = step("lepidoptera", "Lepidoptera", Optional.of(LinealRank.ORDER));
        CladeView view = new CladeView(subject, List.of(),
                List.of(step("papilionoidea", "Papilionoidea", Optional.empty())),
                Map.of(CladeName.of("lepidoptera"), List.of()));

        InvariantObservation result = methodObserver.observable(view, "view");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".view.subjectNarrowerIsChildren");
    }

    @Test
    void aNarrowerKeyOffTheTrailIsAViolation() {
        MethodObserver methodObserver = observer.forMethod("aNarrowerKeyOffTheTrailIsAViolation");
        CladeStep subject = step("lepidoptera", "Lepidoptera", Optional.of(LinealRank.ORDER));
        CladeView view = new CladeView(subject, List.of(), List.of(),
                Map.of(CladeName.of("lepidoptera"), List.of(), CladeName.of("plantae"), List.of()));

        InvariantObservation result = methodObserver.observable(view, "view");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".view.narrowerKeysOnTrail");
    }
}
