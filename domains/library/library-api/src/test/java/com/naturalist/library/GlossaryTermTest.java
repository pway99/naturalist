package com.naturalist.library;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GlossaryTermTest {

    private static final Observer observer = Observer.forClass(GlossaryTermTest.class);

    @Test
    void validGlossaryTermPassesAllInvariants() {
        MethodObserver methodObserver = observer.forMethod("validGlossaryTermPassesAllInvariants");
        GlossaryTerm term = new GlossaryTerm(
                GlossaryTermName.of("conspicuous"),
                "Conspicuous",
                "Easily seen; standing out at a glance.",
                "Marks are ordered conspicuous to diagnostic.");

        InvariantObservation result = methodObserver.namedEntity(term, "glossaryTerm");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullExampleIsPermitted() {
        MethodObserver methodObserver = observer.forMethod("nullExampleIsPermitted");
        GlossaryTerm term = new GlossaryTerm(
                GlossaryTermName.of("diagnostic"),
                "Diagnostic",
                "Decisive for identification; the clinching feature.",
                null);

        InvariantObservation result = methodObserver.namedEntity(term, "glossaryTerm");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullRequiredComponentsProduceExpectedInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("nullRequiredComponentsProduceExpectedInvariantViolations");
        GlossaryTerm term = new GlossaryTerm(null, null, null, null);

        InvariantObservation result = methodObserver.namedEntity(term, "glossaryTerm");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".glossaryTerm.name",
                        ".glossaryTerm.term",
                        ".glossaryTerm.definition");
    }

    @Test
    void nameThatIsTheSlugOfAMultiWordTermIsValid() {
        MethodObserver methodObserver = observer.forMethod("nameThatIsTheSlugOfAMultiWordTermIsValid");
        GlossaryTerm term = new GlossaryTerm(
                GlossaryTermName.of("field-mark"),
                "Field mark",
                "A visible feature that tells one species from another.",
                null);

        InvariantObservation result = methodObserver.namedEntity(term, "glossaryTerm");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nameThatIsNotTheSlugOfTheTermIsReported() {
        MethodObserver methodObserver = observer.forMethod("nameThatIsNotTheSlugOfTheTermIsReported");
        GlossaryTerm term = new GlossaryTerm(
                GlossaryTermName.of("electrical-conductivity"),
                "EC",
                "How readily soil water carries an electric current.",
                null);

        InvariantObservation result = methodObserver.namedEntity(term, "glossaryTerm");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".glossaryTerm.nameIsSlugOfTerm");
    }
}
