package com.naturalist.garden;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.cultivar.CultivarName;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class PlantingTest {

    private static final Observer observer = Observer.forClass(PlantingTest.class);

    private static final ZoneId BACKYARD = ZoneId.create();
    private static final ZoneId BOX_1 = ZoneId.create();
    private static final LocalDate PLANTED = LocalDate.of(2026, 4, 6);
    private static final LocalDate PULLED = LocalDate.of(2026, 8, 10);

    private static Planting tomato(LocalDate removed, SubZoneName subZone, Integer count) {
        return new Planting(PlantingId.create(), PlantSpeciesName.of("solanum-lycopersicum"),
                CultivarName.of("amish-paste"), BACKYARD, subZone, count,
                PLANTED, removed, null);
    }

    @Test
    void aFinishedPlantingHasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("aFinishedPlantingHasNoViolations");

        InvariantObservation result = methodObserver.observable(
                tomato(PULLED, SubZoneName.of("backyard-south"), 12), "planting");

        assertThat(result.violations()).isEmpty();
    }

    /** Still growing, whole bed, uncounted — every nullable at once. */
    @Test
    void aBareActivePlantingHasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("aBareActivePlantingHasNoViolations");

        InvariantObservation result = methodObserver.observable(tomato(null, null, null), "planting");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void isActiveSpansThePlantedToRemovedWindowInclusively() {
        Planting finished = tomato(PULLED, null, 12);

        assertThat(finished.isActive(LocalDate.of(2026, 4, 5))).isFalse();  // day before planting
        assertThat(finished.isActive(PLANTED)).isTrue();
        assertThat(finished.isActive(LocalDate.of(2026, 6, 1))).isTrue();
        assertThat(finished.isActive(PULLED)).isTrue();                     // pulled that day
        assertThat(finished.isActive(LocalDate.of(2026, 8, 11))).isFalse();
    }

    @Test
    void aPlantingWithNoRemovedDateIsStillGrowing() {
        Planting active = tomato(null, null, 6);

        assertThat(active.isActive(LocalDate.of(2027, 1, 1))).isTrue();
    }

    /** A bed-wide planting names no sub-zone; a row-scoped one does. */
    @Test
    void zoneScopingMirrorsSoilProfileNullability() {
        assertThat(tomato(null, null, 1).isZoneScoped()).isTrue();
        assertThat(tomato(null, SubZoneName.of("backyard-north"), 1).isZoneScoped()).isFalse();
    }

    @Test
    void aPlantingRemovedBeforeItWasPlantedIsRejected() {
        MethodObserver methodObserver = observer.forMethod("aPlantingRemovedBeforeItWasPlantedIsRejected");
        Planting backwards = new Planting(PlantingId.create(), PlantSpeciesName.of("solanum-lycopersicum"),
                null, BACKYARD, null, null, PULLED, PLANTED, null);

        InvariantObservation result = methodObserver.observable(backwards, "planting");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".planting.removedNotBeforePlanted");
    }

    @Test
    void aPlantingOfNoPlantsIsRejected() {
        MethodObserver methodObserver = observer.forMethod("aPlantingOfNoPlantsIsRejected");

        InvariantObservation result = methodObserver.observable(tomato(null, null, 0), "planting");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".planting.plantCount");
    }

    /** Sown from a mixed packet: the species is known and the variety never was. */
    @Test
    void anUnrecordedVarietyIsValidButKnowable() {
        Planting anonymous = new Planting(PlantingId.create(), PlantSpeciesName.of("raphanus-sativus"),
                null, BOX_1, null, null, PLANTED, null, null);

        assertThat(anonymous.isVarietyKnown()).isFalse();
        assertThat(tomato(null, null, 1).isVarietyKnown()).isTrue();
    }

    /**
     * A planting naming neither a plant nor a variety records only that something was put
     * somewhere, which no consumer can use.
     */
    @Test
    void aPlantingNamingNeitherPlantNorVarietyIsRejected() {
        MethodObserver methodObserver = observer.forMethod("aPlantingNamingNeitherPlantNorVarietyIsRejected");
        Planting nothing = new Planting(PlantingId.create(), null, null, BOX_1,
                null, null, PLANTED, null, null);

        InvariantObservation result = methodObserver.observable(nothing, "planting");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".planting.plantOrCultivarKnown");
    }

    /** Knowing only the variety is enough — plants can resolve its species. */
    @Test
    void aPlantingNamingOnlyTheVarietyIsValid() {
        MethodObserver methodObserver = observer.forMethod("aPlantingNamingOnlyTheVarietyIsValid");
        Planting varietyOnly = new Planting(PlantingId.create(), null,
                CultivarName.of("amish-paste"), BACKYARD, null, null,
                PLANTED, null, null);

        assertThat(methodObserver.observable(varietyOnly, "planting").violations()).isEmpty();
    }
}
