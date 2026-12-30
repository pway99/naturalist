package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.vertebrates.bird.NestType;
import com.naturalist.vertebrates.reptile.BirthMode;
import com.naturalist.vertebrates.reptile.ReptileVenom;
import com.naturalist.vertebrates.reptile.ReptileVenomTestEntitySource;
import com.naturalist.vertebrates.reptile.VenomStatus;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VertebrateFactsFactoryTest {

    private static final VertebrateSpeciesName RATTLESNAKE = VertebrateSpeciesName.of("crotalus-oreganus");
    private static final VertebrateGenusName RATTLESNAKES = VertebrateGenusName.of("crotalus");
    private static final VertebrateFamilyName VIPERS = VertebrateFamilyName.of("viperidae");
    private static final VertebrateSpeciesName SHARP_TAILED = VertebrateSpeciesName.of("contia-tenuis");
    private static final VertebrateGenusName SHARP_TAILED_GENUS = VertebrateGenusName.of("contia");
    private static final VertebrateFamilyName COLUBRIDS = VertebrateFamilyName.of("colubridae");
    private static final VertebrateSpeciesName HUMMINGBIRD = VertebrateSpeciesName.of("calypte-anna");
    private static final String ADVICE = "Keep away.";

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Wired
    VertebrateQuery query;

    @Test
    void aBirdHasItsOwnFacts_andNoneOfAReptiles() {
        VertebrateFacts facts = query.factsOf(HUMMINGBIRD).orElseThrow();

        assertThat(facts.group()).isEqualTo(VertebrateGroup.BIRD);
        assertThat(facts.diet().foods()).containsExactlyInAnyOrder(VertebrateFood.NECTAR, VertebrateFood.INVERTEBRATES);
        assertThat(facts.activity().times()).containsExactly(ActivityTime.DAY);
        assertThat(facts.nesting().nest()).isEqualTo(NestType.CUP);
        assertThat(facts.venom()).isNull();
        assertThat(facts.birth()).isNull();
        assertThat(facts.inherited(facts.diet())).isFalse();
    }

    @Test
    void aReptileHasItsOwnFacts_andNoNest() {
        VertebrateFacts facts = query.factsOf(RATTLESNAKE).orElseThrow();

        assertThat(facts.group()).isEqualTo(VertebrateGroup.REPTILE);
        assertThat(facts.nesting()).isNull();
        assertThat(facts.birth().mode()).isEqualTo(BirthMode.LIVE_YOUNG);
        assertThat(facts.venom().subject()).isEqualTo(RATTLESNAKE);
    }

    @Test
    void aFactMissingFromARankComesFromTheNearestAboveIt() {
        nte.getNamed(VertebrateDietTestEntitySource.class).insert(new VertebrateDiet(
                VertebrateDietId.create(), VIPERS, Set.of(VertebrateFood.BIRDS)));
        assertThat(query.factsOf(RATTLESNAKES).orElseThrow().diet().subject()).isEqualTo(VIPERS);

        nte.getNamed(VertebrateDietTestEntitySource.class).insert(new VertebrateDiet(
                VertebrateDietId.create(), RATTLESNAKES, Set.of(VertebrateFood.MAMMALS)));
        VertebrateFacts genus = query.factsOf(RATTLESNAKES).orElseThrow();
        VertebrateFacts species = query.factsOf(RATTLESNAKE).orElseThrow();

        assertThat(genus.diet().subject()).isEqualTo(RATTLESNAKES);
        assertThat(species.diet().subject()).isEqualTo(RATTLESNAKE);
    }

    @Test
    void dangerousVenomReachesEveryRankBelow_andSaysWhereItIsFrom() {
        VertebrateFacts facts = query.factsOf(RATTLESNAKES).orElseThrow();

        assertThat(facts.venom().status()).isEqualTo(VenomStatus.DANGEROUS);
        assertThat(facts.venom().subject()).isEqualTo(VIPERS);
        assertThat(facts.inherited(facts.venom())).isTrue();
    }

    @Test
    void mildAndNotVenomousReachNoRankBelow() {
        record(COLUBRIDS, VenomStatus.NOT_VENOMOUS, null);
        record(SHARP_TAILED_GENUS, VenomStatus.MILD, null);

        assertThat(query.factsOf(SHARP_TAILED).orElseThrow().venom()).isNull();
        assertThat(query.factsOf(SHARP_TAILED_GENUS).orElseThrow().venom().status()).isEqualTo(VenomStatus.MILD);
        assertThat(query.factsOf(COLUBRIDS).orElseThrow().venom().status()).isEqualTo(VenomStatus.NOT_VENOMOUS);
    }

    @Test
    void aHarmlessRankBetween_doesNotHideADangerousOneAbove() {
        record(COLUBRIDS, VenomStatus.DANGEROUS, ADVICE);
        record(SHARP_TAILED_GENUS, VenomStatus.NOT_VENOMOUS, null);

        assertThat(query.factsOf(SHARP_TAILED).orElseThrow().venom().subject()).isEqualTo(COLUBRIDS);
    }

    @Test
    void aSpeciesOwnVenomRecordWinsOverADangerousFamily() {
        record(COLUBRIDS, VenomStatus.DANGEROUS, ADVICE);
        record(SHARP_TAILED, VenomStatus.NOT_VENOMOUS, null);

        assertThat(query.factsOf(SHARP_TAILED).orElseThrow().venom().status()).isEqualTo(VenomStatus.NOT_VENOMOUS);
    }

    @Test
    void anOrderHasFactsOfItsOwnGroup_evenWithNothingRecorded() {
        VertebrateFacts facts = query.factsOf(VertebrateOrderName.of("squamata")).orElseThrow();

        assertThat(facts.group()).isEqualTo(VertebrateGroup.REPTILE);
        assertThat(facts.venom()).isNull();
    }

    @Test
    void anUnknownRankIsEmpty_andNotCounted() {
        assertThat(query.factsOf(VertebrateSpeciesName.of("no-such-animal"))).isEmpty();
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void ranksReadAlready_giveTheSameFacts_andReadNoRankAgain() {
        VertebrateOrder order = query.orders().getByName(VertebrateOrderName.of("squamata")).orElseThrow();
        VertebrateFacts walked = query.factsOf(RATTLESNAKES).orElseThrow();

        assertThat(query.factsOf(order, List.of(RATTLESNAKES, VIPERS, order.name()))).isEqualTo(walked);
    }

    @Test
    void ranksThatDoNotEndInTheOrder_areRefused() {
        VertebrateOrder order = query.orders().getByName(VertebrateOrderName.of("squamata")).orElseThrow();

        assertThatThrownBy(() -> query.factsOf(order, List.of(RATTLESNAKES, VIPERS)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("ranksEndInTheOrder");
        assertThatThrownBy(() -> query.factsOf(order, List.of()))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void aNullRankIsRefused() {
        assertThatThrownBy(() -> query.factsOf(null))
                .isInstanceOf(InvariantViolationException.class);
    }

    private void record(VertebrateRankName subject, VenomStatus status, @Nullable String advice) {
        nte.getNamed(ReptileVenomTestEntitySource.class).insert(
                new ReptileVenom(ReptileVenomId.create(), subject, status, advice));
    }
}
