package com.naturalist.arachnids.catalog;

import com.naturalist.arachnids.ArachnidCommand;
import com.naturalist.arachnids.ArachnidEntityCollections.GenusCollection;
import com.naturalist.arachnids.ArachnidFamilyName;
import com.naturalist.arachnids.ArachnidGenusName;
import com.naturalist.arachnids.ArachnidOrderName;
import com.naturalist.arachnids.ArachnidQuery;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.arachnids.ArachnidsDomain;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.catalog.CataloguedOrganism;
import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.OrganismGroup;
import com.naturalist.data.NaturalistTestExtension;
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

/** {@link ArachnidsOrganismPages} over the JSON test catalogue, under the N+1 select gate. */
class ArachnidsOrganismPagesTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ArachnidsOrganismPages organismPages;
    @Wired
    ArachnidQuery query;
    @Wired
    ArachnidCommand.SpeciesCommand speciesCommand;

    private static final EolPageId NOBODYS_PAGE = EolPageId.of("999999999999");

    private static final CataloguedOrganism SPECIES = new CataloguedOrganism(
            new EntityRef(new ArachnidsDomain(), ArachnidSpeciesName.of("argiope-aurantia")), EolPageId.of("1194666"),
            OrganismGroup.ARACHNID, DisplayName.of("Black-and-yellow Garden Spider"),
            ScientificName.of("Argiope aurantia"));
    private static final CataloguedOrganism UNNAMED_SPECIES = new CataloguedOrganism(
            new EntityRef(new ArachnidsDomain(), ArachnidSpeciesName.of("pardosa-milvina")), EolPageId.of("1197826"),
            OrganismGroup.ARACHNID, DisplayName.of("Pardosa milvina"),
            ScientificName.of("Pardosa milvina"));
    private static final CataloguedOrganism GENUS = new CataloguedOrganism(
            new EntityRef(new ArachnidsDomain(), ArachnidGenusName.of("argiope")), EolPageId.of("89196"),
            OrganismGroup.ARACHNID, DisplayName.of("garden spiders"),
            ScientificName.of("Argiope"));
    private static final CataloguedOrganism FAMILY = new CataloguedOrganism(
            new EntityRef(new ArachnidsDomain(), ArachnidFamilyName.of("salticidae")), EolPageId.of("186"),
            OrganismGroup.ARACHNID, DisplayName.of("jumping spiders"),
            ScientificName.of("Salticidae"));
    private static final CataloguedOrganism ORDER = new CataloguedOrganism(
            new EntityRef(new ArachnidsDomain(), ArachnidOrderName.of("araneae")), EolPageId.of("166"),
            OrganismGroup.ARACHNID, DisplayName.of("spiders"),
            ScientificName.of("Araneae"));

    @Test
    void domain_isArachnids() {
        assertThat(organismPages.domain()).isEqualTo(new ArachnidsDomain());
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
        ArachnidsOrganismPages withoutQueries = new ArachnidsOrganismPages(null, null, null, null, null);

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

        assertThat(nte.counts().violations("ArachnidsOrganismPages.onPages.pages")).hasSize(1);
    }

    @Test
    void species_carriesLabelAndGroup() {
        assertThat(organismPages.species("argiope-aurantia")).contains(SPECIES);
    }

    @Test
    void species_withoutCommonName_isLabelledByItsScientificName() {
        assertThat(organismPages.species("pardosa-milvina")).contains(UNNAMED_SPECIES);
    }

    @Test
    void species_withoutAnEolPage_isEmpty() {
        speciesCommand.update(query.species().getByName(ArachnidSpeciesName.of("argiope-aurantia")).orElseThrow().withEolPage(null));

        assertThat(organismPages.species("argiope-aurantia")).isEmpty();
    }

    @Test
    void aSpeciesWhoseGenusIsMissing_isLeftOutAndCounted() {
        ArachnidsOrganismPages withoutGenera = new ArachnidsOrganismPages(query.species(),
                holdingNothing(ArachnidQuery.GenusQuery.class, GenusCollection.of(List.of())), query.families(), query.orders(),
                query.eolPages());

        assertThat(withoutGenera.onPages(Set.of(SPECIES.page()))).isEmpty();
        assertThat(withoutGenera.species("argiope-aurantia")).isEmpty();

        assertThat(nte.counts().violations("ArachnidsOrganismPages.onPages.genus")).isNotEmpty();
        assertThat(nte.counts().violations("ArachnidsOrganismPages.species.genus")).isNotEmpty();
    }

    @Test
    void species_unknownSlug_isEmpty() {
        assertThat(organismPages.species("not-a-species-xx")).isEmpty();
    }

    @Test
    void species_higherRankSlug_isEmpty() {
        assertThat(organismPages.species("salticidae")).isEmpty();
    }

    @Test
    void species_malformedSlug_isEmptyAndCounted() {
        assertThat(organismPages.species("Not A Slug")).isEmpty();
        assertThat(organismPages.species(null)).isEmpty();

        assertThat(nte.counts().violations("ArachnidsOrganismPages.species.slug")).isNotEmpty();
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
