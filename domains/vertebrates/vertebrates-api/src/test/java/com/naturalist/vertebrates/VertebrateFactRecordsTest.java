package com.naturalist.vertebrates;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.vertebrates.bird.BirdNesting;
import com.naturalist.vertebrates.bird.ChickDevelopment;
import com.naturalist.vertebrates.bird.NestType;
import com.naturalist.vertebrates.reptile.BirthMode;
import com.naturalist.vertebrates.reptile.ReptileBirth;
import com.naturalist.vertebrates.reptile.ReptileVenom;
import com.naturalist.vertebrates.reptile.VenomStatus;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class VertebrateFactRecordsTest {

    private static final Observer observer = Observer.forClass(VertebrateFactRecordsTest.class);

    private static final VertebrateSpeciesName KILLDEER = VertebrateSpeciesName.of("charadrius-vociferus");

    private static final VertebrateFamilyName VIPERS = VertebrateFamilyName.of("viperidae");

    @Test
    void aDietAndTheTimesNameAtLeastOne() {
        assertThat(violations(diet(Set.of(VertebrateFood.INVERTEBRATES)))).isEmpty();
        assertThat(violations(diet(Set.of()))).containsExactly(".fact.foods");
        assertThat(violations(new VertebrateActivity(VertebrateActivityId.create(), KILLDEER, Set.of())))
                .containsExactly(".fact.times");
    }

    @Test
    void aNestingRecordSaysSomething() {
        assertThat(violations(nesting(NestType.GROUND, null))).isEmpty();
        assertThat(violations(nesting(null, ChickDevelopment.UP_AND_RUNNING))).isEmpty();
        assertThat(violations(nesting(null, null))).containsExactly(".fact.somethingRecorded");
    }

    @Test
    void aDangerousVenomNeedsAdvice_theOthersDoNot() {
        assertThat(violations(venom(VenomStatus.DANGEROUS, "Back away slowly."))).isEmpty();
        assertThat(violations(venom(VenomStatus.DANGEROUS, null))).containsExactly(".fact.adviceWhenDangerous");
        assertThat(violations(venom(VenomStatus.DANGEROUS, " "))).containsExactly(".fact.adviceWhenDangerous");
        assertThat(violations(venom(VenomStatus.MILD, null))).isEmpty();
        assertThat(violations(venom(VenomStatus.NOT_VENOMOUS, null))).isEmpty();
        assertThat(violations(venom(null, null))).containsExactly(".fact.status");
    }

    @Test
    void aFactSurvivesJson_withItsSubjectAsAPlainSlugBesideItsRank() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        ReptileVenom venom = venom(VenomStatus.DANGEROUS, "Back away slowly.");

        String json = mapper.writeValueAsString(venom);

        assertThat(json).contains("\"subject\":\"viperidae\"", "\"subjectRank\":\"FAMILY\"");
        assertThat(mapper.readValue(json, ReptileVenom.class)).isEqualTo(venom);
    }

    @Test
    void factsSayWhichWereRecordedForARankAbove() {
        ReptileVenom venom = venom(VenomStatus.DANGEROUS, "Back away slowly.");
        ReptileBirth birth = new ReptileBirth(ReptileBirthId.create(), VertebrateSpeciesName.of("crotalus-oreganus"),
                BirthMode.LIVE_YOUNG);
        VertebrateFacts facts = new VertebrateFacts(birth.subject(), VertebrateGroup.REPTILE, null, null, null, venom,
                birth);

        assertThat(facts.inherited(venom)).isTrue();
        assertThat(facts.inherited(birth)).isFalse();
    }

    private static VertebrateDiet diet(Set<VertebrateFood> foods) {
        return new VertebrateDiet(VertebrateDietId.create(), KILLDEER, foods);
    }

    private static BirdNesting nesting(NestType nest, ChickDevelopment chicks) {
        return new BirdNesting(BirdNestingId.create(), KILLDEER, nest, chicks);
    }

    private static ReptileVenom venom(VenomStatus status, String advice) {
        return new ReptileVenom(ReptileVenomId.create(), VIPERS, status, advice);
    }

    private static List<String> violations(VertebrateFact<?> fact) {
        MethodObserver methodObserver = observer.forMethod("violations");
        InvariantObservation result = methodObserver.namedEntity(fact, "fact");
        return List.copyOf(result.violationNamesRemovingPrefix(methodObserver.observationPoint()));
    }
}
