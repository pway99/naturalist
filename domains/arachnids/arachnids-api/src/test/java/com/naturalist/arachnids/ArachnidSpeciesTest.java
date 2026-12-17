package com.naturalist.arachnids;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.RandomValue;
import com.naturalist.data.TestDataHelper;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ArachnidSpeciesTest {

    private static final Observer observer = Observer.forClass(ArachnidSpeciesTest.class);

    @Test
    void speciesWithoutHuntingStrategyIsValid() {
        MethodObserver methodObserver = observer.forMethod("speciesWithoutHuntingStrategyIsValid");

        InvariantObservation result = methodObserver.namedEntity(species(null), "species");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void speciesWithHuntingStrategyIsValid() {
        MethodObserver methodObserver = observer.forMethod("speciesWithHuntingStrategyIsValid");

        InvariantObservation result = methodObserver.namedEntity(species(HuntingStrategy.ACTIVE_PURSUIT), "species");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void allNullComponentsReportEveryRequiredViolation() {
        MethodObserver methodObserver = observer.forMethod("allNullComponentsReportEveryRequiredViolation");
        ArachnidSpecies species = new ArachnidSpecies(null, null, null, null, null, null, null, null);

        InvariantObservation result = methodObserver.namedEntity(species, "species");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".species.name",
                        ".species.genusName",
                        ".species.epithet",
                        ".species.description",
                        ".species.commonNames");
    }

    @Test
    void roundTripsThroughJacksonWithNamesAsPlainSlugs() throws JsonProcessingException {
        ObjectMapper mapper = TestDataHelper.newBaseMapper();
        ArachnidSpecies species = species(HuntingStrategy.AMBUSH);

        String json = mapper.writeValueAsString(species);
        JsonNode tree = mapper.readTree(json);

        assertThat(tree.get("name").isTextual()).isTrue();
        assertThat(tree.get("name").asText()).isEqualTo("misumena-vatia");
        assertThat(tree.get("genusName").asText()).isEqualTo("misumena");
        assertThat(mapper.readValue(json, ArachnidSpecies.class)).isEqualTo(species);
    }

    @Test
    void huntingStrategyOr_ownStrategyWinsOverTheFamilys() {
        assertThat(species(HuntingStrategy.WEB_BUILDER).huntingStrategyOr(family(HuntingStrategy.AMBUSH)))
                .contains(HuntingStrategy.WEB_BUILDER);
    }

    @Test
    void huntingStrategyOr_withoutAnOwnStrategy_isTheFamilys() {
        assertThat(species(null).huntingStrategyOr(family(HuntingStrategy.AMBUSH)))
                .contains(HuntingStrategy.AMBUSH);
    }

    @Test
    void huntingStrategyOr_ownStrategyStandsWithoutAFamily() {
        assertThat(species(HuntingStrategy.BURROW_AMBUSH).huntingStrategyOr(null))
                .contains(HuntingStrategy.BURROW_AMBUSH);
    }

    @Test
    void huntingStrategyOr_invalidFamilyIsNotKnown() {
        assertThat(species(null).huntingStrategyOr(family(null))).isEmpty();
    }

    @Test
    void huntingStrategyOr_neitherIsEmpty() {
        assertThat(species(null).huntingStrategyOr(null)).isEmpty();
    }

    private static ArachnidSpecies species(HuntingStrategy huntingStrategy) {
        return new ArachnidSpecies(
                ArachnidSpeciesName.of("misumena-vatia"),
                ArachnidGenusName.of("misumena"),
                TaxonomicSpecies.of("vatia"),
                description(),
                Set.of(CommonName.of("goldenrod crab spider")),
                huntingStrategy,
                null, null);
    }

    private static ArachnidFamily family(HuntingStrategy huntingStrategy) {
        return new ArachnidFamily(
                ArachnidFamilyName.of("thomisidae"),
                ArachnidOrderName.of("araneae"),
                TaxonomicFamily.of("Thomisidae"),
                description(),
                Set.of(CommonName.of("crab spiders")),
                huntingStrategy,
                null, null);
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
