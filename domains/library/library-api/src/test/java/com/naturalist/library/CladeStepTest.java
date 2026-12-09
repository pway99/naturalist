package com.naturalist.library;

import com.naturalist.authority.CitationName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class CladeStepTest {

    private static final Observer observer = Observer.forClass(CladeStepTest.class);

    @Test
    void validBookmarkWithRank() {
        MethodObserver methodObserver = observer.forMethod("validBookmarkWithRank");
        CladeStep step = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("animalia"), "Animalia", null,
                Optional.of(LinealRank.KINGDOM), CladeRegion.ANIMAL, null, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void validBookmarkWithDescriptionNodeAndReferences() {
        MethodObserver methodObserver = observer.forMethod("validBookmarkWithDescriptionNodeAndReferences");
        CladeStep step = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("holometabola"), "Holometabola",
                EolPageId.of("38541712"), Optional.empty(), CladeRegion.ANIMAL,
                new Description("a", "b", "c", "d"), List.of(CitationName.of("peters-2017")));

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void eolNodeWithoutName_isValid() {
        MethodObserver methodObserver = observer.forMethod("eolNodeWithoutName_isValid");
        CladeStep step = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Pterygota", EolPageId.of("8614"),
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void eolNodeWithName_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("eolNodeWithName_reportsViolation");
        CladeStep step = CladeStep.of(CladeStep.Kind.EOL_NODE, CladeName.of("pterygota"), "Pterygota",
                EolPageId.of("8614"), Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".step.eolNodeHasNoName");
    }

    @Test
    void bookmarkWithoutName_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("bookmarkWithoutName_reportsViolation");
        CladeStep step = CladeStep.of(CladeStep.Kind.BOOKMARK, null, "Holometabola", null,
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".step.name");
    }

    @Test
    void betweenRungsWithMalformedName_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("betweenRungsWithMalformedName_reportsViolation");
        CladeStep step = CladeStep.of(CladeStep.Kind.BETWEEN_RUNGS, CladeName.of("Not A Slug"), "Anthophila", null,
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".step.name");
    }

    @Test
    void invalidNodeDescriptionAndReference_reportViolations() {
        MethodObserver methodObserver = observer.forMethod("invalidNodeDescriptionAndReference_reportViolations");
        CladeStep step = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("insecta"), "Insecta",
                EolPageId.of("not-a-page"), Optional.empty(), CladeRegion.ANIMAL,
                new Description(null, "b", "c", "d"), List.of(CitationName.of("Not A Slug")));

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".step.node", ".step.description.preschool", ".step.references");
    }

    @Test
    void nullComponentsProduceExpectedViolations() {
        MethodObserver methodObserver = observer.forMethod("nullComponentsProduceExpectedViolations");
        CladeStep step = CladeStep.of(null, null, null, null, null, null, null, null);

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".step.kind",
                        ".step.name",
                        ".step.displayName",
                        ".step.rank",
                        ".step.region",
                        ".step.references");
    }
}
