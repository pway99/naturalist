package com.naturalist.library;

import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.Citation;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.WebAddress;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class CladeStepTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final Observer observer = Observer.forClass(CladeStepTest.class);

    private static Citation citation(String name, String title) {
        return new OnlineSource(CitationName.of(name),
                new AuthorityReference(new AuthoritySource("doi", "Digital Object Identifier"),
                        WebAddress.of("https://doi.org/10.1111/boj.12385")),
                title, "The Angiosperm Phylogeny Group", 2016, null);
    }

    @Test
    void validBookmarkWithRank() {
        MethodObserver methodObserver = observer.forMethod("validBookmarkWithRank");
        CladeStep step = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("animalia"), "Animalia", null, null,
                Optional.of(LinealRank.KINGDOM), CladeRegion.ANIMAL, null, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void validBookmarkWithDescriptionNodeAndReferences() {
        MethodObserver methodObserver = observer.forMethod("validBookmarkWithDescriptionNodeAndReferences");
        CladeStep step = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("holometabola"), "Holometabola",
                EolPageId.of("38541712"), null, Optional.empty(), CladeRegion.ANIMAL,
                new Description("a", "b", "c", "d"), List.of(citation("peters-2017", "Evolutionary history of the Hymenoptera")));

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void eolNodeWithoutName_isValid() {
        MethodObserver methodObserver = observer.forMethod("eolNodeWithoutName_isValid");
        CladeStep step = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Pterygota", EolPageId.of("8614"), null,
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void eolNodeWithName_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("eolNodeWithName_reportsViolation");
        CladeStep step = CladeStep.of(CladeStep.Kind.EOL_NODE, CladeName.of("pterygota"), "Pterygota",
                EolPageId.of("8614"), null, Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".step.eolNodeHasNoName");
    }

    @Test
    void bookmarkWithoutName_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("bookmarkWithoutName_reportsViolation");
        CladeStep step = CladeStep.of(CladeStep.Kind.BOOKMARK, null, "Holometabola", null, null,
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".step.name");
    }

    @Test
    void betweenRungsWithMalformedName_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("betweenRungsWithMalformedName_reportsViolation");
        CladeStep step = CladeStep.of(CladeStep.Kind.BETWEEN_RUNGS, CladeName.of("Not A Slug"), "Anthophila", null, null,
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".step.name");
    }

    @Test
    void invalidNodeDescriptionAndReference_reportViolations() {
        MethodObserver methodObserver = observer.forMethod("invalidNodeDescriptionAndReference_reportViolations");
        CladeStep step = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("insecta"), "Insecta",
                EolPageId.of("not-a-page"), null, Optional.empty(), CladeRegion.ANIMAL,
                new Description(null, "b", "c", "d"), List.of(citation("Not A Slug", "A title")));

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".step.node", ".step.description.preschool", ".step.references.name");
    }

    @Test
    void nullComponentsProduceExpectedViolations() {
        MethodObserver methodObserver = observer.forMethod("nullComponentsProduceExpectedViolations");
        CladeStep step = CladeStep.of(null, null, null, null, null, null, null, null, null);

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

    @Test
    void bookmarkWithItsEolName_isValid() {
        MethodObserver methodObserver = observer.forMethod("bookmarkWithItsEolName_isValid");
        CladeStep step = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("holometabola"), "Holometabola",
                EolPageId.of("38541712"), "Endopterygota", Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violations()).isEmpty();
        assertThat(step.eolNameDiffers()).isTrue();
    }

    @Test
    void blankEolName_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("blankEolName_reportsViolation");
        CladeStep step = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("holometabola"), "Holometabola",
                EolPageId.of("38541712"), " ", Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".step.eolName");
    }

    @Test
    void eolNameDiffers_isFalseWhenAbsentOrEqual() {
        CladeStep same = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("rosids"), "Rosids",
                EolPageId.of("47107717"), "Rosids", Optional.empty(), CladeRegion.PLANT, null, List.of());
        CladeStep absent = CladeStep.of(CladeStep.Kind.BETWEEN_RUNGS, CladeName.of("fabids"), "Fabids",
                null, null, Optional.empty(), CladeRegion.PLANT, null, List.of(citation("apg-iv-2016", "APG IV")));

        assertThat(same.eolNameDiffers()).isFalse();
        assertThat(absent.eolNameDiffers()).isFalse();
    }

    @Test
    void eolPage_isTheNodesEolPage_orNullWithoutANode() {
        CladeStep bookmark = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("holometabola"), "Holometabola",
                EolPageId.of("3016961"), "Endopterygota", Optional.empty(), CladeRegion.ANIMAL, null, List.of());
        CladeStep between = CladeStep.of(CladeStep.Kind.BETWEEN_RUNGS, CladeName.of("fabids"), "Fabids",
                null, null, Optional.empty(), CladeRegion.PLANT, null, List.of(citation("apg-iv-2016", "APG IV")));
        CladeStep malformed = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Hexapoda",
                EolPageId.of("not-a-page"), "Hexapoda", Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        assertThat(bookmark.eolPage()).isEqualTo(WebAddress.of("https://eol.org/pages/3016961"));
        assertThat(between.eolPage()).isNull();
        assertThat(malformed.eolPage()).isNull();
    }

    @Test
    void eolPage_ofAMalformedNode_isNullAndCountedAtWarn() {
        CladeStep malformed = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Hexapoda",
                EolPageId.of("not-a-page"), "Hexapoda", Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        assertThat(malformed.eolPage()).isNull();

        assertThat(counts.violations("CladeStep.eolPage.node")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
    }

    @Test
    void eolPage_withoutANode_isNullAndCountsNothing() {
        CladeStep between = CladeStep.of(CladeStep.Kind.BETWEEN_RUNGS, CladeName.of("fabids"), "Fabids",
                null, null, Optional.empty(), CladeRegion.PLANT, null, List.of());

        assertThat(between.eolPage()).isNull();

        assertThat(counts.violationsUnder("CladeStep.eolPage")).isEmpty();
    }
}
