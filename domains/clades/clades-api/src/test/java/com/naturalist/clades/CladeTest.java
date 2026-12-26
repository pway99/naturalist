package com.naturalist.clades;

import java.util.Arrays;
import java.util.HashSet;
import com.naturalist.RandomValue;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CladeTest {

    private static final Observer observer = Observer.forClass(CladeTest.class);

    private static final EolPageId ROSIDS = EolPageId.of("47107717");
    private static final EolPageId FABALES = EolPageId.of("4276");
    private static final CitationName APG_IV = CitationName.of("apg-iv-2016");
    private static final CitationName CHASE = CitationName.of("chase-2016");
    private static final CladeName FABIDS = CladeName.of("fabids");

    @Test
    void aBookmarkNeedsNoReference() {
        MethodObserver methodObserver = observer.forMethod("aBookmarkNeedsNoReference");

        InvariantObservation result = methodObserver.observable(Clade.citing(rosids(), Set.of()), "clade");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void aBetweenRungsCladeWithAReferenceIsValid() {
        MethodObserver methodObserver = observer.forMethod("aBetweenRungsCladeWithAReferenceIsValid");

        InvariantObservation result = methodObserver.observable(Clade.citing(fabids(), Set.of(APG_IV)), "clade");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void aBetweenRungsCladeWithoutAReferenceIsAViolation() {
        MethodObserver methodObserver = observer.forMethod("aBetweenRungsCladeWithoutAReferenceIsAViolation");

        InvariantObservation result = methodObserver.observable(Clade.citing(fabids(), Set.of()), "clade");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".clade.betweenRungsHasReference");
    }

    @Test
    void aReferenceOfAnotherCladeIsAViolation() {
        MethodObserver methodObserver = observer.forMethod("aReferenceOfAnotherCladeIsAViolation");
        Clade clade = Clade.of(fabids(), Set.of(CladeReference.of(CladeName.of("malvids"), APG_IV)));

        InvariantObservation result = methodObserver.observable(clade, "clade");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".clade.referencesBelongToClade");
    }

    @Test
    void aCitationNamedTwiceIsAViolation() {
        MethodObserver methodObserver = observer.forMethod("aCitationNamedTwiceIsAViolation");
        Clade clade = Clade.of(fabids(), Set.of(CladeReference.of(FABIDS, APG_IV), CladeReference.of(FABIDS, APG_IV)));

        InvariantObservation result = methodObserver.observable(clade, "clade");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".clade.distinctCitations");
    }

    @Test
    void anInvalidReferenceIsAViolation() {
        MethodObserver methodObserver = observer.forMethod("anInvalidReferenceIsAViolation");
        Clade clade = Clade.of(fabids(), Set.of(CladeReference.of(null, FABIDS, APG_IV)));

        InvariantObservation result = methodObserver.observable(clade, "clade");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".clade.references.id");
    }

    @Test
    void allNullComponentsReportEveryViolation() {
        MethodObserver methodObserver = observer.forMethod("allNullComponentsReportEveryViolation");

        InvariantObservation result = methodObserver.observable(new Clade(null, null), "clade");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".clade.info", ".clade.references");
    }

    @Test
    void citingMintsOneReferenceOfThisCladePerCitation() {
        Clade clade = Clade.citing(fabids(), Set.of(APG_IV, CHASE));

        assertThat(clade.name()).isEqualTo(FABIDS);
        assertThat(clade.citations()).containsExactlyInAnyOrder(APG_IV, CHASE);
        assertThat(clade.references()).extracting(CladeReference::clade).containsOnly(FABIDS);
        assertThat(clade.references()).extracting(CladeReference::id).doesNotHaveDuplicates();
    }

    private static CladeInfo rosids() {
        return CladeInfo.of(CladeName.of("rosids"), "Rosids", description(), CladeInfo.OnEol.of(ROSIDS));
    }

    private static CladeInfo fabids() {
        return CladeInfo.of(FABIDS, "Fabids", description(), CladeInfo.BetweenRungs.of(ROSIDS, Set.of(FABALES)));
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    @Test
    void citingRefusesABadOrMissingCitation() {
        Set<CitationName> withMissing = new HashSet<>(Arrays.asList(APG_IV, null));

        assertThatThrownBy(() -> Clade.citing(fabids(), Set.of(APG_IV, CitationName.of("Not A Slug"))))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("citations");
        assertThatThrownBy(() -> Clade.citing(fabids(), withMissing))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("citations");
    }
}
