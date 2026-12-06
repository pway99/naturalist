package com.naturalist.arachnids;

import com.naturalist.arachnids.catalog.ArachnidsCatalogContribution;
import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.MatchKind;
import com.naturalist.catalog.SearchHit;
import com.naturalist.catalog.SearchResults;
import com.naturalist.catalog.inmem.CatalogAssembly;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Pages;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The contribution and the arachnid queries it reads come from the test graph: the contribution through
 * {@code ArachnidsCatalogTestContextInternal}, the queries through {@link ArachnidsTestContextInternal}.
 */
class ArachnidsCatalogContributionTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ArachnidQuery.OrderQuery orderQuery;
    @Wired
    ArachnidQuery.FamilyQuery familyQuery;
    @Wired
    ArachnidQuery.GenusQuery genusQuery;
    @Wired
    ArachnidQuery.SpeciesQuery speciesQuery;
    @Wired
    ArachnidsCatalogContribution contribution;

    @Test
    void domainIsArachnids() {
        assertThat(contribution.domain()).isEqualTo(new ArachnidsDomain());
    }

    @Test
    void constructorRejectsNullQueries() {
        assertThatThrownBy(() -> new ArachnidsCatalogContribution(null, familyQuery, genusQuery, orderQuery))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("species");
        assertThatThrownBy(() -> new ArachnidsCatalogContribution(speciesQuery, null, genusQuery, orderQuery))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("families");
        assertThatThrownBy(() -> new ArachnidsCatalogContribution(speciesQuery, familyQuery, null, orderQuery))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("genera");
        assertThatThrownBy(() -> new ArachnidsCatalogContribution(speciesQuery, familyQuery, genusQuery, null))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("orders");
    }

    @Test
    void contributionEmitsOneSearchableEntityPerRecord() {
        long expected = Pages.stream(1000, speciesQuery::findPage).count()
                + Pages.stream(1000, familyQuery::findPage).count()
                + Pages.stream(1000, genusQuery::findPage).count()
                + Pages.stream(1000, orderQuery::findPage).count();

        assertThat(contribution.searchableEntities().count()).isEqualTo(expected);
    }

    @Test
    void everySearchableEntityIsAttributedToTheArachnidsDomain() {
        contribution.searchableEntities().forEach(entity ->
                assertThat(entity.target().domain()).isEqualTo(new ArachnidsDomain()));
    }

    @Test
    void crabFindsTheSpeciesAndTheFamily() {
        Catalog catalog = CatalogAssembly.from(contribution);
        EntityRef species = new EntityRef(new ArachnidsDomain(), ArachnidSpeciesName.of("misumessus-oblongus"));
        EntityRef family = new EntityRef(new ArachnidsDomain(), ArachnidFamilyName.of("thomisidae"));

        assertThat(targetsOf(catalog.search("crab")))
                .as("'crab' should resolve to %s and %s", species, family)
                .contains(species, family);
    }

    @Test
    void speciesIsReachableBySlugBinomialGenusAbbreviationAndCommonName() {
        Catalog catalog = CatalogAssembly.from(contribution);
        EntityRef expected = new EntityRef(new ArachnidsDomain(), ArachnidSpeciesName.of("misumessus-oblongus"));

        assertThat(catalog.search("misumessus-oblongus").stream())
                .anyMatch(h -> h.target().equals(expected) && h.kind() == MatchKind.EXACT_SLUG);
        assertThat(targetsOf(catalog.search("Misumessus oblongus"))).contains(expected);
        assertThat(targetsOf(catalog.search("Misumessus"))).contains(expected);
        assertThat(targetsOf(catalog.search("M. oblongus"))).contains(expected);
        assertThat(targetsOf(catalog.search("Green Crab Spider"))).contains(expected);
    }

    @Test
    void ranksAreSearchableBySlugAndEpithet() {
        Catalog catalog = CatalogAssembly.from(contribution);
        EntityRef order = new EntityRef(new ArachnidsDomain(), ArachnidOrderName.of("araneae"));
        EntityRef family = new EntityRef(new ArachnidsDomain(), ArachnidFamilyName.of("thomisidae"));
        EntityRef genus = new EntityRef(new ArachnidsDomain(), ArachnidGenusName.of("misumessus"));

        assertThat(catalog.search("araneae").stream())
                .anyMatch(h -> h.target().equals(order) && h.kind() == MatchKind.EXACT_SLUG);
        assertThat(targetsOf(catalog.search("Thomisidae"))).contains(family);
        assertThat(catalog.search("misumessus").stream())
                .anyMatch(h -> h.target().equals(genus) && h.kind() == MatchKind.EXACT_SLUG);
    }

    @Test
    void unknownTokenReturnsEmptyResults() {
        assertThat(CatalogAssembly.from(contribution).search("zzzzzzz").isEmpty()).isTrue();
    }

    private static List<EntityRef> targetsOf(SearchResults results) {
        return results.stream().map(SearchHit::target).toList();
    }
}
