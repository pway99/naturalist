package com.naturalist.insects.catalog;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.catalog.CataloguedOrganism;
import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.OrganismGroup;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.insects.InsectCommand;
import com.naturalist.insects.InsectEntityCollections.GenusCollection;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectQuery;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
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

/** {@link InsectsOrganismPages} over the JSON test catalogue, under the N+1 select gate. */
class InsectsOrganismPagesTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectsOrganismPages organismPages;
    @Wired
    InsectQuery query;
    @Wired
    InsectCommand.SpeciesCommand speciesCommand;

    private static final EolPageId NOBODYS_PAGE = EolPageId.of("999999999999");

    private static final CataloguedOrganism SPECIES = new CataloguedOrganism(
            new EntityRef(new InsectsDomain(), InsectSpeciesName.of("battus-philenor")), EolPageId.of("130502"),
            OrganismGroup.INSECT, DisplayName.of("Pipevine Swallowtail"),
            ScientificName.of("Battus philenor"));
    private static final CataloguedOrganism UNNAMED_SPECIES = new CataloguedOrganism(
            new EntityRef(new InsectsDomain(), InsectSpeciesName.of("drosophila-funebris")), EolPageId.of("733824"),
            OrganismGroup.INSECT, DisplayName.of("Drosophila funebris"),
            ScientificName.of("Drosophila funebris"));
    private static final CataloguedOrganism GENUS = new CataloguedOrganism(
            new EntityRef(new InsectsDomain(), InsectGenusName.of("battus")), EolPageId.of("46947847"),
            OrganismGroup.INSECT, DisplayName.of("Pipevine Swallowtail Genus"),
            ScientificName.of("Battus"));
    private static final CataloguedOrganism FAMILY = new CataloguedOrganism(
            new EntityRef(new InsectsDomain(), InsectFamilyName.of("syrphidae")), EolPageId.of("9017"),
            OrganismGroup.INSECT, DisplayName.of("hoverfly"),
            ScientificName.of("Syrphidae"));
    private static final CataloguedOrganism ORDER = new CataloguedOrganism(
            new EntityRef(new InsectsDomain(), InsectOrderName.of("diptera")), EolPageId.of("421"),
            OrganismGroup.INSECT, DisplayName.of("true flies"),
            ScientificName.of("Diptera"));

    @Test
    void domain_isInsects() {
        assertThat(organismPages.domain()).isEqualTo(new InsectsDomain());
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
        InsectsOrganismPages withoutQueries = new InsectsOrganismPages(null, null, null, null, null);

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

        assertThat(nte.counts().violations("InsectsOrganismPages.onPages.pages")).hasSize(1);
    }

    @Test
    void species_carriesLabelAndGroup() {
        assertThat(organismPages.species("battus-philenor")).contains(SPECIES);
    }

    @Test
    void species_withoutCommonName_isLabelledByItsScientificName() {
        assertThat(organismPages.species("drosophila-funebris")).contains(UNNAMED_SPECIES);
    }

    @Test
    void species_withoutAnEolPage_isEmpty() {
        speciesCommand.update(query.species().getByName(InsectSpeciesName.of("battus-philenor")).orElseThrow().withEolPage(null));

        assertThat(organismPages.species("battus-philenor")).isEmpty();
    }

    @Test
    void aSpeciesWhoseGenusIsMissing_isLeftOutAndCounted() {
        InsectsOrganismPages withoutGenera = new InsectsOrganismPages(query.species(),
                holdingNothing(InsectQuery.GenusQuery.class, GenusCollection.of(List.of())), query.families(), query.orders(),
                query.eolPages());

        assertThat(withoutGenera.onPages(Set.of(SPECIES.page()))).isEmpty();
        assertThat(withoutGenera.species("battus-philenor")).isEmpty();

        assertThat(nte.counts().violations("InsectsOrganismPages.onPages.genus")).isNotEmpty();
        assertThat(nte.counts().violations("InsectsOrganismPages.species.genus")).isNotEmpty();
    }

    @Test
    void species_unknownSlug_isEmpty() {
        assertThat(organismPages.species("not-a-species-xx")).isEmpty();
    }

    @Test
    void species_higherRankSlug_isEmpty() {
        assertThat(organismPages.species("syrphidae")).isEmpty();
    }

    @Test
    void species_malformedSlug_isEmptyAndCounted() {
        assertThat(organismPages.species("Not A Slug")).isEmpty();
        assertThat(organismPages.species(null)).isEmpty();

        assertThat(nte.counts().violations("InsectsOrganismPages.species.slug")).isNotEmpty();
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
