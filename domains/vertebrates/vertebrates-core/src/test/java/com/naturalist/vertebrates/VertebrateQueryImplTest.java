package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import com.naturalist.vertebrates.bird.BirdNestingQuery;
import com.naturalist.vertebrates.reptile.ReptileQuery;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VertebrateQueryImplTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    VertebrateQuery query;
    @Wired
    BirdNestingQuery nestingQuery;
    @Wired
    ReptileQuery reptileQuery;

    @Test
    void ordersAreListedByGroup() {
        assertThat(query.orders().forGroup(VertebrateGroup.REPTILE).stream().map(VertebrateOrder::name))
                .containsExactlyInAnyOrder(VertebrateOrderName.of("squamata"), VertebrateOrderName.of("testudines"));
        assertThat(query.orders().forGroup(VertebrateGroup.BIRD).stream())
                .allSatisfy(order -> assertThat(order.group()).isEqualTo(VertebrateGroup.BIRD));
    }

    @Test
    void eachRankIsFoundUnderItsParent() {
        assertThat(query.families().forOrderName(VertebrateOrderName.of("testudines")).stream()
                .map(VertebrateFamily::name)).containsExactly(VertebrateFamilyName.of("emydidae"));
        assertThat(query.genera().forFamilyName(VertebrateFamilyName.of("viperidae")).stream()
                .map(VertebrateGenus::name)).containsExactly(VertebrateGenusName.of("crotalus"));
        assertThat(query.species().forGenusName(VertebrateGenusName.of("crotalus")).stream()
                .map(VertebrateSpecies::name)).containsExactly(VertebrateSpeciesName.of("crotalus-oreganus"));
    }

    @Test
    void theBatchedReadsAnswerForEveryParentAsked() {
        assertThat(query.families().forOrderNames(Set.of(
                VertebrateOrderName.of("testudines"), VertebrateOrderName.of("strigiformes"))).stream()
                .map(VertebrateFamily::name))
                .containsExactlyInAnyOrder(VertebrateFamilyName.of("emydidae"), VertebrateFamilyName.of("strigidae"));
    }

    @Test
    void factsAreReadForTheSubjectsAskedAndNoOthers() {
        Set<VertebrateRankName> both = Set.of(
                VertebrateSpeciesName.of("calypte-anna"), VertebrateSpeciesName.of("crotalus-oreganus"));

        assertThat(query.diets().forSubjects(both).stream()).hasSize(2);
        assertThat(query.activities().forSubjects(both).stream()).hasSize(2);
        assertThat(nestingQuery.forSubjects(both).stream()).hasSize(1);
        assertThat(reptileQuery.venoms().forSubjects(both).stream()).hasSize(1);
        assertThat(reptileQuery.births().forSubjects(both).stream()).hasSize(1);
    }

    @Test
    void aNullArgumentIsRefused() {
        assertThatThrownBy(() -> query.orders().forGroup(null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> query.diets().forSubjects(null)).isInstanceOf(InvariantViolationException.class);
    }
}
