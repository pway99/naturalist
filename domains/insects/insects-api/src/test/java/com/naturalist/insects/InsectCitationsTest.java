package com.naturalist.insects;

import com.naturalist.ddd.WebAddress;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InsectCitationsTest {

    private static final Observer observer = Observer.forClass(InsectCitationsTest.class);

    private static OnlineSource citation(String slug, String title, String url) {
        return new OnlineSource(
                CitationName.of(slug),
                new AuthorityReference(
                        new AuthoritySource("eol", "Encyclopedia of Life"),
                        WebAddress.of(url)),
                title, null, null, null);
    }

    @Test
    void validView_hasNoInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("validView_hasNoInvariantViolations");

        InsectCitations view = new InsectCitations(
                InsectSpeciesName.of("battus-philenor"),
                List.of(new InsectCitations.RankedCitation(
                        citation("eol-lepidoptera-747", "Lepidoptera",
                                "https://eol.org/pages/747"),
                        InsectOrderName.of("lepidoptera"),
                        "EOL page")));

        InvariantObservation result = methodObserver.observable(view, "view");
        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullComponents_reportInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("nullComponents_reportInvariantViolations");

        InsectCitations view = new InsectCitations(null, null);

        InvariantObservation result = methodObserver.observable(view, "view");
        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".view.subject", ".view.citations");
    }

    @Test
    void validRankedCitation_hasNoInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("validRankedCitation_hasNoInvariantViolations");

        InsectCitations.RankedCitation rc = new InsectCitations.RankedCitation(
                citation("eol-battus-philenor-130502", "Battus philenor",
                        "https://eol.org/pages/130502"),
                InsectFamilyName.of("papilionidae"),
                null);

        InvariantObservation result = methodObserver.observable(rc, "rankedCitation");
        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullRankedCitationComponents_reportInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("nullRankedCitationComponents_reportInvariantViolations");

        InsectCitations.RankedCitation rc = new InsectCitations.RankedCitation(
                null, null, null);

        InvariantObservation result = methodObserver.observable(rc, "rankedCitation");
        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".rankedCitation.citation", ".rankedCitation.attachedAt");
    }
}
