package com.naturalist.garden;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Exercises the assembled read path: {@link PlantedZoneQuery} → {@code PlantedZoneFactory} →
 * {@code PlantingQuery} → its repository mock, over the real 2026 garden beds.
 */
class PlantedZoneFactoryTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    PlantedZoneQuery query;

    private static final SubZoneName SOUTH_ROW = SubZoneName.of("backyard-south");

    @Test
    void getByZoneName_nullArgument_throws() {
        assertThatThrownBy(() -> query.getByZoneName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("zoneName");
    }

    /** Garden has no zone catalog, so an unplanted bed and a non-bed are the same answer. */
    @Test
    void getByZoneName_unknownPlace_returnsEmpty() {
        assertThat(query.getByZoneName(TestGardenIdentifiers.Zones.notFound)).isEmpty();
    }

    @Test
    void getByZoneName_backyard_assemblesTheWholeBed() {
        PlantedZone plan = query.getByZoneName(TestGardenIdentifiers.Zones.backyard).orElseThrow();

        assertThat(plan.coversWholeZone()).isTrue();
        assertThat(plan.plantings().size()).isEqualTo(4);
        assertThat(plan.plants()).containsExactlyInAnyOrder(
                TestGardenIdentifiers.Plants.tomato, TestGardenIdentifiers.Plants.eggplant);
        assertThat(plan.cultivars()).hasSize(4);
        assertThat(plan.plantCount()).isEqualTo(12 + 4 + 3 + 2);
    }

    /**
     * The reason a plan takes a sub-zone. A zone-level plan of the back yard lumps three rows
     * together; the front garden is five boxes in one zone, where the box is the useful unit.
     */
    @Test
    void getBySubZoneName_narrowsThePlanToOneRow() {
        PlantedZone wholeBed = query.getByZoneName(TestGardenIdentifiers.Zones.backyard).orElseThrow();
        PlantedZone southRow = query
                .getBySubZoneName(TestGardenIdentifiers.Zones.backyard, SOUTH_ROW).orElseThrow();

        assertThat(southRow.coversWholeZone()).isFalse();
        assertThat(southRow.subZoneName()).isEqualTo(SOUTH_ROW);
        assertThat(southRow.plantings().size()).isLessThan(wholeBed.plantings().size());
        // ...and the row is still mixed: tomatoes and an eggplant share it.
        assertThat(southRow.plants()).containsExactlyInAnyOrder(
                TestGardenIdentifiers.Plants.tomato, TestGardenIdentifiers.Plants.eggplant);
    }

    /** A row asked for under a zone it does not belong to is a miss, not a mislabelled record. */
    @Test
    void getBySubZoneName_rowOfAnotherZone_returnsEmpty() {
        assertThat(query.getBySubZoneName(ZoneName.of("front-garden"), SOUTH_ROW)).isEmpty();
    }

    @Test
    void getBySubZoneName_unplantedRow_returnsEmpty() {
        assertThat(query.getBySubZoneName(TestGardenIdentifiers.Zones.backyard,
                SubZoneName.of("unobtainium-row"))).isEmpty();
    }

    /** The 2026 tomatoes came out in August; the herbs and the eggplant are still in. */
    @Test
    void activeOn_distinguishesWhatIsGrowingFromWhatWasGrown() {
        PlantedZone box1 = query.getByZoneName(TestGardenIdentifiers.Zones.box1).orElseThrow();

        assertThat(box1.activeOn(LocalDate.of(2026, 6, 1)).size()).isEqualTo(5);
        assertThat(box1.activeOn(LocalDate.of(2026, 8, 14)).size()).isEqualTo(3);
    }

    /** A planting whose variety was never recorded still contributes its species to the plan. */
    @Test
    void aPlantingWithNoVarietyStillNamesItsPlant() {
        PlantedZone box1 = query.getByZoneName(TestGardenIdentifiers.Zones.box1).orElseThrow();

        assertThat(box1.plants()).contains(TestGardenIdentifiers.Plants.radish);
        assertThat(box1.cultivars()).hasSize(4);
    }
}
