package com.naturalist.vertebrates;

import com.naturalist.vertebrates.catalog.VertebratesCatalogContribution;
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

/**
 * The contribution and the vertebrate queries it reads come from the test graph: the contribution through
 * {@code VertebratesCatalogTestContextInternal}, the queries through {@link VertebratesTestContextInternal}.
 */
class VertebratesCatalogContributionTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    VertebrateQuery.OrderQuery orderQuery;
    @Wired
    VertebrateQuery.FamilyQuery familyQuery;
    @Wired
    VertebrateQuery.GenusQuery genusQuery;
    @Wired
    VertebrateQuery.SpeciesQuery speciesQuery;
    @Wired
    VertebratesCatalogContribution contribution;

    @Test
    void domainIsVertebrates() {
        assertThat(contribution.domain()).isEqualTo(new VertebratesDomain());
    }

    @Test
    void contributionEmitsOneSearchEntryPerRecord() {
        long expected = Pages.stream(1000, speciesQuery::findPage).count()
                + Pages.stream(1000, familyQuery::findPage).count()
                + Pages.stream(1000, genusQuery::findPage).count()
                + Pages.stream(1000, orderQuery::findPage).count();

        assertThat(contribution.searchEntries().count()).isEqualTo(expected);
    }

    @Test
    void everySearchEntryIsAttributedToTheVertebratesDomain() {
        contribution.searchEntries().forEach(entity ->
                assertThat(entity.target().domain()).isEqualTo(new VertebratesDomain()));
    }

    @Test
    void hummingbirdFindsTheSpeciesAndTheFamily() {
        Catalog catalog = CatalogAssembly.from(contribution);
        EntityRef species = new EntityRef(new VertebratesDomain(), VertebrateSpeciesName.of("calypte-anna"));
        EntityRef family = new EntityRef(new VertebratesDomain(), VertebrateFamilyName.of("trochilidae"));

        assertThat(targetsOf(catalog.search("hummingbird")))
                .as("'hummingbird' should resolve to %s and %s", species, family)
                .contains(species, family);
    }

    @Test
    void speciesIsReachableBySlugBinomialGenusAbbreviationAndCommonName() {
        Catalog catalog = CatalogAssembly.from(contribution);
        EntityRef expected = new EntityRef(new VertebratesDomain(), VertebrateSpeciesName.of("calypte-anna"));

        assertThat(catalog.search("calypte-anna").stream())
                .anyMatch(h -> h.target().equals(expected) && h.kind() == MatchKind.EXACT_SLUG);
        assertThat(targetsOf(catalog.search("Calypte anna"))).contains(expected);
        assertThat(targetsOf(catalog.search("Calypte"))).contains(expected);
        assertThat(targetsOf(catalog.search("C. anna"))).contains(expected);
        assertThat(targetsOf(catalog.search("Anna's hummingbird"))).contains(expected);
    }

    @Test
    void ranksAreSearchableBySlugAndEpithet() {
        Catalog catalog = CatalogAssembly.from(contribution);
        EntityRef order = new EntityRef(new VertebratesDomain(), VertebrateOrderName.of("apodiformes"));
        EntityRef family = new EntityRef(new VertebratesDomain(), VertebrateFamilyName.of("trochilidae"));
        EntityRef genus = new EntityRef(new VertebratesDomain(), VertebrateGenusName.of("calypte"));

        assertThat(catalog.search("apodiformes").stream())
                .anyMatch(h -> h.target().equals(order) && h.kind() == MatchKind.EXACT_SLUG);
        assertThat(targetsOf(catalog.search("Trochilidae"))).contains(family);
        assertThat(catalog.search("calypte").stream())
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
