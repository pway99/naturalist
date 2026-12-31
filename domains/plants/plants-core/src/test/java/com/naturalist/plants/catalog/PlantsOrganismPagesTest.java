package com.naturalist.plants.catalog;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.catalog.CataloguedOrganism;
import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.OrganismGroup;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.plants.PlantCommand;
import com.naturalist.plants.PlantEntityCollections.GenusCollection;
import com.naturalist.plants.PlantFamilyName;
import com.naturalist.plants.PlantGenusName;
import com.naturalist.plants.PlantOrderName;
import com.naturalist.plants.PlantQuery;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** {@link PlantsOrganismPages} over the JSON test catalogue, under the N+1 select gate. */
class PlantsOrganismPagesTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    PlantsOrganismPages organismPages;
    @Wired
    PlantQuery query;
    @Wired
    PlantCommand.SpeciesCommand speciesCommand;

    private static final EolPageId NOBODYS_PAGE = EolPageId.of("999999999999");

    private static final CataloguedOrganism SPECIES = new CataloguedOrganism(
            new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aristolochia-californica")), EolPageId.of("596608"),
            OrganismGroup.PLANT, DisplayName.of("California Dutchman's pipe"),
            ScientificName.of("Aristolochia californica"));
    private static final CataloguedOrganism UNNAMED_SPECIES = new CataloguedOrganism(
            new EntityRef(new PlantsDomain(), PlantSpeciesName.of("solanum-lycopersicum")), EolPageId.of("392557"),
            OrganismGroup.PLANT, DisplayName.of("Solanum lycopersicum"),
            ScientificName.of("Solanum lycopersicum"));
    private static final CataloguedOrganism GENUS = new CataloguedOrganism(
            new EntityRef(new PlantsDomain(), PlantGenusName.of("aristolochia")), EolPageId.of("39965425"),
            OrganismGroup.PLANT, DisplayName.of("Birthwort"),
            ScientificName.of("Aristolochia"));
    private static final CataloguedOrganism FAMILY = new CataloguedOrganism(
            new EntityRef(new PlantsDomain(), PlantFamilyName.of("aristolochiaceae")), EolPageId.of("4204"),
            OrganismGroup.PLANT, DisplayName.of("Birthwort Family"),
            ScientificName.of("Aristolochiaceae"));
    private static final CataloguedOrganism ORDER = new CataloguedOrganism(
            new EntityRef(new PlantsDomain(), PlantOrderName.of("piperales")), EolPageId.of("4203"),
            OrganismGroup.PLANT, DisplayName.of("Pepper order"),
            ScientificName.of("Piperales"));

    @Test
    void domain_isPlants() {
        assertThat(organismPages.domain()).isEqualTo(new PlantsDomain());
    }

    @Test
    void onPages_answersCataloguedOnly() {
        assertThat(organismPages.onPages(Set.of(SPECIES.page(), NOBODYS_PAGE)))
                .isEqualTo(Map.of(SPECIES.page(), SPECIES));
    }

    /** Several of a rank, and a genus asked for beside species of it and of another: the select gate holds the reads to one a rank. */
    @Test
    void onPages_everyRank() {
        assertThat(organismPages.onPages(Set.of(SPECIES.page(), UNNAMED_SPECIES.page(), GENUS.page(), FAMILY.page(),
                ORDER.page())))
                .isEqualTo(Map.of(SPECIES.page(), SPECIES, UNNAMED_SPECIES.page(), UNNAMED_SPECIES,
                        GENUS.page(), GENUS, FAMILY.page(), FAMILY, ORDER.page(), ORDER));
    }

    @Test
    void onPages_empty_readsNothing() {
        // it has no queries, so any read fails
        PlantsOrganismPages withoutQueries = new PlantsOrganismPages(null, null, null, null, null);

        assertThat(withoutQueries.onPages(Set.of())).isEmpty();
    }

    @Test
    void onPages_brokenPageBesideAGoodOne_stillAnswersForTheGoodOne() {
        assertThat(organismPages.onPages(Set.of(SPECIES.page(), EolPageId.of("not-a-page"))))
                .containsOnlyKeys(SPECIES.page());
    }

    @Test
    void onPages_null_answersNothingAndIsCounted() {
        assertThat(organismPages.onPages(null)).isEmpty();

        assertThat(nte.counts().violations("PlantsOrganismPages.onPages.pages")).hasSize(1);
    }

    @Test
    void species_carriesLabelAndGroup() {
        assertThat(organismPages.species("aristolochia-californica")).contains(SPECIES);
    }

    @Test
    void species_withoutCommonName_isLabelledByItsScientificName() {
        assertThat(organismPages.species("solanum-lycopersicum")).contains(UNNAMED_SPECIES);
    }

    @Test
    void species_withoutAnEolPage_isEmpty() {
        speciesCommand.update(query.species().getByName(PlantSpeciesName.of("aristolochia-californica")).orElseThrow().withEolPage(null));

        assertThat(organismPages.species("aristolochia-californica")).isEmpty();
    }

    @Test
    void aSpeciesWhoseGenusIsMissing_isLeftOutAndCounted() {
        PlantsOrganismPages withoutGenera = new PlantsOrganismPages(query.species(),
                holdingNothing(PlantQuery.GenusQuery.class, GenusCollection.of(List.of())), query.families(), query.orders(),
                query.eolPages());

        assertThat(withoutGenera.onPages(Set.of(SPECIES.page()))).isEmpty();
        assertThat(withoutGenera.species("aristolochia-californica")).isEmpty();

        assertThat(nte.counts().violations("PlantsOrganismPages.onPages.genus")).isNotEmpty();
        assertThat(nte.counts().violations("PlantsOrganismPages.species.genus")).isNotEmpty();
    }

    @Test
    void species_unknownSlug_isEmpty() {
        assertThat(organismPages.species("not-a-species-xx")).isEmpty();
    }

    @Test
    void species_higherRankSlug_isEmpty() {
        assertThat(organismPages.species("aristolochiaceae")).isEmpty();
    }

    @Test
    void species_malformedSlug_isEmptyAndCounted() {
        assertThat(organismPages.species("Not A Slug")).isEmpty();
        assertThat(organismPages.species(null)).isEmpty();

        assertThat(nte.counts().violations("PlantsOrganismPages.species.slug")).isNotEmpty();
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
