package com.naturalist.vertebrates;

import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.vertebrates.VertebrateEntityCollections.DietCollection;
import com.naturalist.vertebrates.reptile.ReptileEntityCollections.VenomCollection;
import com.naturalist.vertebrates.reptile.ReptileVenom;
import com.naturalist.vertebrates.reptile.VenomStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class VertebrateFactCollectionTest {

    private static final VertebrateSpeciesName RATTLESNAKE = VertebrateSpeciesName.of("crotalus-oreganus");
    private static final VertebrateGenusName RATTLESNAKES = VertebrateGenusName.of("crotalus");
    private static final VertebrateFamilyName VIPERS = VertebrateFamilyName.of("viperidae");
    private static final List<VertebrateRankName> RANKS = List.of(RATTLESNAKE, RATTLESNAKES, VIPERS);

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void theNearestFactHolds_whateverOrderTheyWereReadIn() {
        VertebrateDiet far = diet(VIPERS);
        VertebrateDiet near = diet(RATTLESNAKES);

        assertThat(DietCollection.of(List.of(far, near)).factFor(RANKS)).contains(near);
        assertThat(DietCollection.of(List.of(far)).factFor(RANKS)).contains(far);
        assertThat(DietCollection.empty().factFor(RANKS)).isEmpty();
    }

    @Test
    void onlyDangerousVenomHoldsBelow_andARanksOwnRecordAlwaysWins() {
        ReptileVenom dangerousFamily = venom(VIPERS, VenomStatus.DANGEROUS);
        ReptileVenom harmlessGenus = venom(RATTLESNAKES, VenomStatus.NOT_VENOMOUS);
        ReptileVenom mildSpecies = venom(RATTLESNAKE, VenomStatus.MILD);

        assertThat(VenomCollection.of(List.of(harmlessGenus)).factFor(RANKS)).isEmpty();
        assertThat(VenomCollection.of(List.of(harmlessGenus, dangerousFamily)).factFor(RANKS)).contains(dangerousFamily);
        assertThat(VenomCollection.of(List.of(dangerousFamily, mildSpecies)).factFor(RANKS)).contains(mildSpecies);
    }

    @Test
    void aBrokenFactIsCounted_andTheNextAboveHolds() {
        VertebrateDiet broken = new VertebrateDiet(VertebrateDietId.create(), RATTLESNAKE, Set.of());
        VertebrateDiet sound = diet(VIPERS);

        assertThat(DietCollection.of(List.of(broken, sound)).factFor(RANKS)).contains(sound);
        assertThat(counts.violations()).isNotEmpty();
    }

    @Test
    void noRanksHaveNoFact_andAMissingListIsCounted() {
        DietCollection diets = DietCollection.of(List.of(diet(VIPERS)));

        assertThat(diets.factFor(List.of())).isEmpty();
        assertThat(counts.violations()).isEmpty();
        assertThat(diets.factFor(null)).isEmpty();
        assertThat(counts.violations()).isNotEmpty();
    }

    private static VertebrateDiet diet(VertebrateRankName subject) {
        return new VertebrateDiet(VertebrateDietId.create(), subject, Set.of(VertebrateFood.MAMMALS));
    }

    private static ReptileVenom venom(VertebrateRankName subject, VenomStatus status) {
        return new ReptileVenom(ReptileVenomId.create(), subject, status,
                status == VenomStatus.DANGEROUS ? "Keep away." : null);
    }
}
