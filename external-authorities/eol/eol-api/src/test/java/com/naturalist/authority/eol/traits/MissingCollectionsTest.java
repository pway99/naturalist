package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

/** A record handed no collection holds an empty one, and counts it under its own constructor. */
class MissingCollectionsTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void term_withoutParents() {
        EolTermUri uri = EolTermUri.of("http://purl.obolibrary.org/obo/ENVO_01000174");

        assertThat(new EolTerm(EolTermName.forUri(uri), uri, "forest", null, null).parents()).isEmpty();
        assertThat(counts.violations("EolTerm.constructor.parents")).hasSize(1);
    }

    @Test
    void pageTraits_withoutGroupsOrTerms() {
        EolPageTraits view = new EolPageTraits(EolPageId.of("1045608"), null, null);

        assertThat(view.groups()).isEmpty();
        assertThat(view.terms()).isEmpty();
        assertThat(counts.violations("EolPageTraits.constructor.groups")).hasSize(1);
        assertThat(counts.violations("EolPageTraits.constructor.terms")).hasSize(1);
    }

    @Test
    void group_withoutEntries() {
        assertThat(new EolPageTraits.Group(null, 0, 1, null).first()).isEmpty();
        assertThat(counts.all()).filteredOn(count -> count.name().endsWith("Group.constructor.first")).hasSize(1);
    }

    @Test
    void partnerSearch_withoutPredicatesOrSources() {
        EolPartnerSearch search = new EolPartnerSearch(EolPageId.of("1045608"), null, null);

        assertThat(search.predicates()).isEmpty();
        assertThat(search.sources()).isEmpty();
        assertThat(counts.violations("EolPartnerSearch.constructor.predicates")).hasSize(1);
        assertThat(counts.violations("EolPartnerSearch.constructor.sources")).hasSize(1);
    }

    @Test
    void attribution_withoutReferences() {
        EolAttribution attribution = new EolAttribution(null, null, "GloBI", null, EolLicence.CC_BY_4_0, null, null, null);

        assertThat(attribution.references()).isEmpty();
        assertThat(counts.violations("EolAttribution.constructor.references")).hasSize(1);
    }
}
