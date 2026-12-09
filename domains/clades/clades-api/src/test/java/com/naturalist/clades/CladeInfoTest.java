package com.naturalist.clades;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.RandomValue;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.TestDataHelper;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CladeInfoTest {

    private static final Observer observer = Observer.forClass(CladeInfoTest.class);

    private static final EolPageId ROSIDS = EolPageId.of("47107717");
    private static final EolPageId FABALES = EolPageId.of("4276");

    @Test
    void aBookmarkIsValid() {
        MethodObserver methodObserver = observer.forMethod("aBookmarkIsValid");

        InvariantObservation result = methodObserver.namedEntity(rosids(), "clade");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void aBetweenRungsCladeIsValidWithoutReferencesOfItsOwn() {
        MethodObserver methodObserver = observer.forMethod("aBetweenRungsCladeIsValidWithoutReferencesOfItsOwn");

        InvariantObservation result = methodObserver.namedEntity(fabids(), "clade");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void aBetweenRungsCladeGathersAtLeastOneNode() {
        MethodObserver methodObserver = observer.forMethod("aBetweenRungsCladeGathersAtLeastOneNode");
        CladeInfo clade = fabids().withPlacement(CladeInfo.BetweenRungs.of(ROSIDS, Set.of()));

        InvariantObservation result = methodObserver.namedEntity(clade, "clade");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".clade.placement.lower");
    }

    @Test
    void theUpperNodeIsNotAlsoALowerOne() {
        MethodObserver methodObserver = observer.forMethod("theUpperNodeIsNotAlsoALowerOne");
        CladeInfo clade = fabids().withPlacement(CladeInfo.BetweenRungs.of(ROSIDS, Set.of(ROSIDS, FABALES)));

        InvariantObservation result = methodObserver.namedEntity(clade, "clade");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".clade.placement.upperNotInLower");
    }

    @Test
    void eolNodesLongerThanTheStoreHoldsAreInvalid() {
        MethodObserver methodObserver = observer.forMethod("eolNodesLongerThanTheStoreHoldsAreInvalid");
        EolPageId tooLong = EolPageId.of("9".repeat(CladeInfo.MAX_EOL_NODE_LENGTH + 1));
        CladeInfo bookmark = fabids().withPlacement(CladeInfo.OnEol.of(tooLong));
        CladeInfo betweenRungs = fabids().withPlacement(CladeInfo.BetweenRungs.of(tooLong, Set.of(tooLong(2))));

        assertThat(methodObserver.namedEntity(bookmark, "clade")
                .violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".clade.placement.node");
        assertThat(methodObserver.namedEntity(betweenRungs, "clade")
                .violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".clade.placement.upper", ".clade.placement.lower");
    }

    private static EolPageId tooLong(Integer leading) {
        return EolPageId.of(leading + "0".repeat(CladeInfo.MAX_EOL_NODE_LENGTH));
    }

    @Test
    void allNullComponentsReportEveryViolation() {
        MethodObserver methodObserver = observer.forMethod("allNullComponentsReportEveryViolation");

        InvariantObservation result = methodObserver.namedEntity(new CladeInfo(null, null, null, null), "clade");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".clade.name",
                        ".clade.displayName",
                        ".clade.description",
                        ".clade.placement");
    }

    @Test
    void nodesNamesEveryEolNodeOfThePlacement() {
        assertThat(rosids().placement().nodes()).containsExactly(ROSIDS);
        assertThat(fabids().placement().nodes()).containsExactlyInAnyOrder(ROSIDS, FABALES);
        assertThat(fabids().isBetweenRungs()).isTrue();
        assertThat(rosids().isBetweenRungs()).isFalse();
    }

    @Test
    void roundTripsThroughJacksonWithAKindedPlacement() throws JsonProcessingException {
        ObjectMapper mapper = TestDataHelper.newBaseMapper();
        CladeInfo fabids = fabids();

        String json = mapper.writeValueAsString(fabids);
        JsonNode tree = mapper.readTree(json);

        assertThat(tree.get("name").asText()).isEqualTo("fabids");
        assertThat(tree.get("placement").get("kind").asText()).isEqualTo("BETWEEN_RUNGS");
        assertThat(tree.get("placement").get("upper").asText()).isEqualTo("47107717");
        assertThat(tree.get("placement").get("lower").get(0).asText()).isEqualTo("4276");
        assertThat(tree.has("betweenRungs")).isFalse();
        assertThat(mapper.readValue(json, CladeInfo.class)).isEqualTo(fabids);
        CladeInfo rosids = rosids();
        assertThat(mapper.readValue(mapper.writeValueAsString(rosids), CladeInfo.class)).isEqualTo(rosids);
    }

    private static CladeInfo rosids() {
        return CladeInfo.of(CladeName.of("rosids"), "Rosids", description(), CladeInfo.OnEol.of(ROSIDS));
    }

    private static CladeInfo fabids() {
        return CladeInfo.of(CladeName.of("fabids"), "Fabids", description(),
                CladeInfo.BetweenRungs.of(ROSIDS, Set.of(FABALES)));
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
