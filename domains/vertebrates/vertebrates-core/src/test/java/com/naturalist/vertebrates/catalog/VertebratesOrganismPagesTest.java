package com.naturalist.vertebrates.catalog;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.catalog.CataloguedOrganism;
import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.OrganismGroup;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.EntityName;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.taxonomy.TaxonomicSpecies;
import com.naturalist.test.context.Wired;
import com.naturalist.vertebrates.VertebrateCommand;
import com.naturalist.vertebrates.VertebrateEntityCollections.FamilyCollection;
import com.naturalist.vertebrates.VertebrateEntityCollections.GenusCollection;
import com.naturalist.vertebrates.VertebrateEntityCollections.OrderCollection;
import com.naturalist.vertebrates.VertebrateFamilyName;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateOrderName;
import com.naturalist.vertebrates.VertebrateQuery;
import com.naturalist.vertebrates.VertebrateSpecies;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import com.naturalist.vertebrates.VertebratesDomain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** {@link VertebratesOrganismPages} over the JSON test catalogue, under the N+1 select gate. */
class VertebratesOrganismPagesTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    VertebratesOrganismPages organismPages;
    @Wired
    VertebrateCommand.SpeciesCommand speciesCommand;
    @Wired
    VertebrateQuery query;

    private static final EolPageId NOBODYS_PAGE = EolPageId.of("999999999999");

    private static final CataloguedOrganism SCRUB_JAY = organism(VertebrateSpeciesName.of("aphelocoma-californica"),
            "45509986", OrganismGroup.BIRD, "California scrub-jay", "Aphelocoma californica");
    private static final CataloguedOrganism FENCE_LIZARD = organism(VertebrateSpeciesName.of("sceloporus-occidentalis"),
            "790717", OrganismGroup.REPTILE, "blue-belly", "Sceloporus occidentalis");
    private static final CataloguedOrganism SCRUB_JAYS = organism(VertebrateGenusName.of("aphelocoma"),
            "45509982", OrganismGroup.BIRD, "scrub-jays", "Aphelocoma");
    private static final CataloguedOrganism SPINY_LIZARDS = organism(VertebrateFamilyName.of("phrynosomatidae"),
            "8105", OrganismGroup.REPTILE, "spiny lizards and their relatives", "Phrynosomatidae");
    private static final CataloguedOrganism PERCHING_BIRDS = organism(VertebrateOrderName.of("passeriformes"),
            "1596", OrganismGroup.BIRD, "perching birds", "Passeriformes");

    @Test
    void domain_isVertebrates() {
        assertThat(organismPages.domain()).isEqualTo(new VertebratesDomain());
    }

    @Test
    void onPages_answersCataloguedOnly() {
        assertThat(organismPages.onPages(Set.of(SCRUB_JAY.page(), NOBODYS_PAGE)))
                .isEqualTo(Map.of(SCRUB_JAY.page(), SCRUB_JAY));
    }

    @Test
    void onPages_birdAndReptileApart() {
        assertThat(organismPages.onPages(Set.of(SCRUB_JAY.page(), FENCE_LIZARD.page())))
                .isEqualTo(Map.of(SCRUB_JAY.page(), SCRUB_JAY, FENCE_LIZARD.page(), FENCE_LIZARD));
    }

    /** Every rank takes its group from its order, and the select gate holds the reads to one a rank. */
    @Test
    void onPages_everyRank() {
        assertThat(organismPages.onPages(Set.of(SCRUB_JAY.page(), FENCE_LIZARD.page(), SCRUB_JAYS.page(),
                SPINY_LIZARDS.page(), PERCHING_BIRDS.page())))
                .isEqualTo(Map.of(SCRUB_JAY.page(), SCRUB_JAY, FENCE_LIZARD.page(), FENCE_LIZARD,
                        SCRUB_JAYS.page(), SCRUB_JAYS, SPINY_LIZARDS.page(), SPINY_LIZARDS,
                        PERCHING_BIRDS.page(), PERCHING_BIRDS));
    }

    @Test
    void onPages_empty_readsNothing() {
        // it has no queries, so any read fails
        VertebratesOrganismPages withoutQueries = new VertebratesOrganismPages(null, null, null, null, null);

        assertThat(withoutQueries.onPages(Set.of())).isEmpty();
    }

    @Test
    void onPages_brokenPageBesideAGoodOne_stillAnswersForTheGoodOne() {
        assertThat(organismPages.onPages(Set.of(SCRUB_JAY.page(), EolPageId.of("not-a-page"))))
                .containsOnlyKeys(SCRUB_JAY.page());
    }

    @Test
    void onPages_null_answersNothingAndIsCounted() {
        assertThat(organismPages.onPages(null)).isEmpty();

        assertThat(nte.counts().violations("VertebratesOrganismPages.onPages.pages")).hasSize(1);
    }

    @Test
    void aRankWhoseOrderIsMissing_isLeftOutAndCounted_neverGuessed() {
        VertebratesOrganismPages withoutOrders = new VertebratesOrganismPages(query.species(), query.genera(),
                query.families(),
                holdingNothing(VertebrateQuery.OrderQuery.class, OrderCollection.of(List.of())), query.eolPages());

        assertThat(withoutOrders.onPages(Set.of(SCRUB_JAY.page(), SPINY_LIZARDS.page()))).isEmpty();
        assertThat(withoutOrders.species("aphelocoma-californica")).isEmpty();

        assertThat(nte.counts().violations("VertebratesOrganismPages.onPages.order")).isNotEmpty();
        assertThat(nte.counts().violations("VertebratesOrganismPages.species.order")).isNotEmpty();
    }

    @Test
    void species_carriesLabelAndGroup() {
        assertThat(organismPages.species("aphelocoma-californica")).contains(SCRUB_JAY);
        assertThat(organismPages.species("sceloporus-occidentalis")).contains(FENCE_LIZARD);
    }

    @Test
    void species_withoutAnEolPage_isEmpty() {
        speciesCommand.update(query.species().getByName(VertebrateSpeciesName.of("aphelocoma-californica")).orElseThrow().withEolPage(null));

        assertThat(organismPages.species("aphelocoma-californica")).isEmpty();
    }

    @Test
    void aSpeciesWhoseGenusIsMissing_isLeftOutAndCounted() {
        VertebratesOrganismPages withoutGenera = new VertebratesOrganismPages(query.species(),
                holdingNothing(VertebrateQuery.GenusQuery.class, GenusCollection.of(List.of())), query.families(), query.orders(),
                query.eolPages());

        assertThat(withoutGenera.onPages(Set.of(SCRUB_JAY.page()))).isEmpty();
        assertThat(withoutGenera.species("aphelocoma-californica")).isEmpty();

        assertThat(nte.counts().violations("VertebratesOrganismPages.onPages.genus")).isNotEmpty();
        assertThat(nte.counts().violations("VertebratesOrganismPages.species.genus")).isNotEmpty();
    }

    @Test
    void aRankWhoseFamilyIsMissing_isLeftOutAndTheFamilyIsCounted() {
        VertebratesOrganismPages withoutFamilies = new VertebratesOrganismPages(query.species(), query.genera(),
                holdingNothing(VertebrateQuery.FamilyQuery.class, FamilyCollection.of(List.of())), query.orders(),
                query.eolPages());

        assertThat(withoutFamilies.onPages(Set.of(FENCE_LIZARD.page(), SCRUB_JAYS.page()))).isEmpty();
        assertThat(withoutFamilies.species("sceloporus-occidentalis")).isEmpty();

        // once for each of the two ranks left out
        assertThat(nte.counts().violations("VertebratesOrganismPages.onPages.family")).hasSize(2);
        assertThat(nte.counts().violations("VertebratesOrganismPages.onPages.order")).isEmpty();
        assertThat(nte.counts().violations("VertebratesOrganismPages.species.family")).hasSize(1);
    }

    @Test
    void withoutCommonName_isLabelledByItsScientificName() {
        VertebrateSpeciesName name = VertebrateSpeciesName.of("aphelocoma-unnamedxx");
        VertebrateSpecies scrubJay = query.species().getByName(VertebrateSpeciesName.of("aphelocoma-californica")).orElseThrow();
        speciesCommand.insert(new VertebrateSpecies(name, scrubJay.genusName(), TaxonomicSpecies.of("unnamedxx"),
                scrubJay.description(), Set.of(), EolPageId.of("999999999998")));
        CataloguedOrganism unnamed = organism(name, "999999999998", OrganismGroup.BIRD, "Aphelocoma unnamedxx",
                "Aphelocoma unnamedxx");

        assertThat(organismPages.species("aphelocoma-unnamedxx")).contains(unnamed);
        assertThat(organismPages.onPages(Set.of(unnamed.page()))).isEqualTo(Map.of(unnamed.page(), unnamed));
    }

    @Test
    void species_unknownSlug_isEmpty() {
        assertThat(organismPages.species("not-a-species-xx")).isEmpty();
    }

    @Test
    void species_higherRankSlug_isEmpty() {
        assertThat(organismPages.species("phrynosomatidae")).isEmpty();
    }

    @Test
    void species_malformedSlug_isEmptyAndCounted() {
        assertThat(organismPages.species("Not A Slug")).isEmpty();
        assertThat(organismPages.species(null)).isEmpty();

        assertThat(nte.counts().violations("VertebratesOrganismPages.species.slug")).isNotEmpty();
    }

    private static CataloguedOrganism organism(EntityName name, String page, OrganismGroup group, String label,
                                               String scientificName) {
        return new CataloguedOrganism(new EntityRef(new VertebratesDomain(), name), EolPageId.of(page), group,
                DisplayName.of(label), ScientificName.of(scientificName));
    }

    /** A query that holds nothing, which the catalogue's foreign keys do not let a test store. */
    private static <Q> Q holdingNothing(Class<Q> query, Object nothing) {
        return query.cast(Proxy.newProxyInstance(query.getClassLoader(), new Class<?>[]{query},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getByName" -> Optional.empty();
                    case "findByNameSet" -> nothing;
                    default -> throw new UnsupportedOperationException(method.getName());
                }));
    }
}
