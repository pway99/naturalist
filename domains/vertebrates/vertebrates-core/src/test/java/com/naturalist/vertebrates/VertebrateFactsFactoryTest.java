package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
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
    private static final VertebrateOrderName SQUAMATES = VertebrateOrderName.of("squamata");
    /** Each species with the ranks above it, nearest first. */
    private static final List<List<VertebrateRankName>> LINEAGES = List.of(
            List.of(RATTLESNAKE, RATTLESNAKES, VIPERS, SQUAMATES),
            List.of(SHARP_TAILED, SHARP_TAILED_GENUS, COLUBRIDS, SQUAMATES),
            List.of(HUMMINGBIRD, VertebrateGenusName.of("calypte"), VertebrateFamilyName.of("trochilidae"),
                    VertebrateOrderName.of("apodiformes")));
    private static final String ADVICE = "Keep away.";

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    VertebrateQuery query;

    @Test
    void aBirdHasItsOwnFacts_andNoneOfAReptiles() {
        VertebrateFacts facts = factsOf(HUMMINGBIRD);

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
        VertebrateFacts facts = factsOf(RATTLESNAKE);

        assertThat(facts.group()).isEqualTo(VertebrateGroup.REPTILE);
        assertThat(facts.nesting()).isNull();
        assertThat(facts.birth().mode()).isEqualTo(BirthMode.LIVE_YOUNG);
        assertThat(facts.venom().subject()).isEqualTo(RATTLESNAKE);
    }

    @Test
    void aFactMissingFromARankComesFromTheNearestAboveIt() {
        nte.getNamed(VertebrateDietTestEntitySource.class).insert(new VertebrateDiet(
                VertebrateDietId.create(), VIPERS, Set.of(VertebrateFood.BIRDS)));
        assertThat(factsOf(RATTLESNAKES).diet().subject()).isEqualTo(VIPERS);

        nte.getNamed(VertebrateDietTestEntitySource.class).insert(new VertebrateDiet(
                VertebrateDietId.create(), RATTLESNAKES, Set.of(VertebrateFood.MAMMALS)));
        VertebrateFacts genus = factsOf(RATTLESNAKES);
        VertebrateFacts species = factsOf(RATTLESNAKE);

        assertThat(genus.diet().subject()).isEqualTo(RATTLESNAKES);
        assertThat(species.diet().subject()).isEqualTo(RATTLESNAKE);
    }

    @Test
    void dangerousVenomReachesEveryRankBelow_andSaysWhereItIsFrom() {
        VertebrateFacts facts = factsOf(RATTLESNAKES);

        assertThat(facts.venom().status()).isEqualTo(VenomStatus.DANGEROUS);
        assertThat(facts.venom().subject()).isEqualTo(VIPERS);
        assertThat(facts.inherited(facts.venom())).isTrue();
    }

    @Test
    void mildAndNotVenomousReachNoRankBelow() {
        record(COLUBRIDS, VenomStatus.NOT_VENOMOUS, null);
        record(SHARP_TAILED_GENUS, VenomStatus.MILD, null);

        assertThat(factsOf(SHARP_TAILED).venom()).isNull();
        assertThat(factsOf(SHARP_TAILED_GENUS).venom().status()).isEqualTo(VenomStatus.MILD);
        assertThat(factsOf(COLUBRIDS).venom().status()).isEqualTo(VenomStatus.NOT_VENOMOUS);
    }

    @Test
    void aHarmlessRankBetween_doesNotHideADangerousOneAbove() {
        record(COLUBRIDS, VenomStatus.DANGEROUS, ADVICE);
        record(SHARP_TAILED_GENUS, VenomStatus.NOT_VENOMOUS, null);

        assertThat(factsOf(SHARP_TAILED).venom().subject()).isEqualTo(COLUBRIDS);
    }

    @Test
    void aSpeciesOwnVenomRecordWinsOverADangerousFamily() {
        record(COLUBRIDS, VenomStatus.DANGEROUS, ADVICE);
        record(SHARP_TAILED, VenomStatus.NOT_VENOMOUS, null);

        assertThat(factsOf(SHARP_TAILED).venom().status()).isEqualTo(VenomStatus.NOT_VENOMOUS);
    }

    @Test
    void anOrderHasFactsOfItsOwnGroup_evenWithNothingRecorded() {
        VertebrateFacts facts = factsOf(SQUAMATES);

        assertThat(facts.group()).isEqualTo(VertebrateGroup.REPTILE);
        assertThat(facts.venom()).isNull();
    }

    @Test
    void ranksThatDoNotEndInTheOrder_areRefused() {
        VertebrateOrder order = query.orders().getByName(SQUAMATES).orElseThrow();

        assertThatThrownBy(() -> query.factsOf(order, List.of(RATTLESNAKES, VIPERS)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("ranksEndInTheOrder");
        assertThatThrownBy(() -> query.factsOf(order, List.of()))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void aNullOrderOrNullRanks_areRefused() {
        VertebrateOrder order = query.orders().getByName(SQUAMATES).orElseThrow();

        assertThatThrownBy(() -> query.factsOf(null, List.of(SQUAMATES)))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> query.factsOf(order, null))
                .isInstanceOf(InvariantViolationException.class);
    }

    /** The facts of {@code rank}, asked as a rank page does: with the ranks from it up to its order. */
    private VertebrateFacts factsOf(VertebrateRankName rank) {
        List<VertebrateRankName> lineage = LINEAGES.stream()
                .filter(ranks -> ranks.contains(rank))
                .findFirst().orElseThrow();
        VertebrateOrder order = query.orders().getByName((VertebrateOrderName) lineage.getLast()).orElseThrow();
        return query.factsOf(order, lineage.subList(lineage.indexOf(rank), lineage.size()));
    }

    private void record(VertebrateRankName subject, VenomStatus status, @Nullable String advice) {
        nte.getNamed(ReptileVenomTestEntitySource.class).insert(
                new ReptileVenom(ReptileVenomId.create(), subject, status, advice));
    }
}
