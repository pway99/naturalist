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
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ArachnidFamilyTest {

    private static final Observer observer = Observer.forClass(ArachnidFamilyTest.class);

    @Test
    void fullyPopulatedFamilyIsValid() {
        MethodObserver methodObserver = observer.forMethod("fullyPopulatedFamilyIsValid");

        InvariantObservation result = methodObserver.namedEntity(family(HuntingStrategy.AMBUSH), "family");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullHuntingStrategyIsAViolation() {
        MethodObserver methodObserver = observer.forMethod("nullHuntingStrategyIsAViolation");

        InvariantObservation result = methodObserver.namedEntity(family(null), "family");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".family.huntingStrategy");
    }

    @Test
    void allNullComponentsReportEveryViolation() {
        MethodObserver methodObserver = observer.forMethod("allNullComponentsReportEveryViolation");
        ArachnidFamily family = new ArachnidFamily(null, null, null, null, null, null, null, null);

        InvariantObservation result = methodObserver.namedEntity(family, "family");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".family.name",
                        ".family.orderName",
                        ".family.family",
                        ".family.description",
                        ".family.commonNames",
                        ".family.huntingStrategy");
    }

    @Test
    void roundTripsThroughJacksonWithNamesAsPlainSlugs() throws JsonProcessingException {
        ObjectMapper mapper = TestDataHelper.newBaseMapper();
        ArachnidFamily family = family(HuntingStrategy.WEB_BUILDER);

        String json = mapper.writeValueAsString(family);
        JsonNode tree = mapper.readTree(json);

        assertThat(tree.get("name").isTextual()).isTrue();
        assertThat(tree.get("name").asText()).isEqualTo("araneidae");
        assertThat(tree.get("orderName").asText()).isEqualTo("araneae");
        assertThat(mapper.readValue(json, ArachnidFamily.class)).isEqualTo(family);
    }

    private static ArachnidFamily family(HuntingStrategy huntingStrategy) {
        return new ArachnidFamily(
                ArachnidFamilyName.of("araneidae"),
                ArachnidOrderName.of("araneae"),
                TaxonomicFamily.of("Araneidae"),
                description(),
                Set.of(CommonName.of("orb weavers")),
                huntingStrategy,
                null, null);
    }

    @Test
    void withDescriptionReplacesOnlyTheDescription() {
        ArachnidFamily family = new ArachnidFamily(ArachnidFamilyName.of("araneidae"), ArachnidOrderName.of("araneae"),
                TaxonomicFamily.of("Araneidae"), description(), Set.of(CommonName.of("orb weavers")),
                HuntingStrategy.WEB_BUILDER, "in the garden", null);
        Description replacement = description();

        assertThat(family.withDescription(replacement)).isEqualTo(new ArachnidFamily(family.name(),
                family.orderName(), family.family(), replacement, family.commonNames(), family.huntingStrategy(),
                family.sightingNotes(), null));
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
