package com.naturalist.garden;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PlantedZoneTest {

    private static final Observer observer = Observer.forClass(PlantedZoneTest.class);

    private static final ZoneName BACKYARD = ZoneName.of("backyard");
    private static final SubZoneName SOUTH_ROW = SubZoneName.of("backyard-south");

    private static Planting planting(ZoneName zone, SubZoneName subZone) {
        return new Planting(PlantingId.create(), PlantSpeciesName.of("solanum-lycopersicum"), null,
                zone, subZone, null, LocalDate.of(2026, 4, 6), null, null);
    }

    private static InvariantObservation observe(PlantedZone plantedZone) {
        return observer.forMethod("observe").observable(plantedZone, "plantedZone");
    }

    @Test
    void aZoneOfItsOwnPlantingsHasNoViolations() {
        PlantedZone zone = new PlantedZone(BACKYARD, null,
                PlantingCollection.of(List.of(planting(BACKYARD, SOUTH_ROW), planting(BACKYARD, null))));

        assertThat(observe(zone).violations()).isEmpty();
    }

    @Test
    void aPlantingFromAnotherZone_violatesPlantingsInZone() {
        PlantedZone zone = new PlantedZone(BACKYARD, null,
                PlantingCollection.of(List.of(planting(ZoneName.of("front-garden"), null))));

        assertThat(observe(zone).violationNames()).anyMatch(n -> n.endsWith("plantingsInZone"));
    }

    @Test
    void aPlantingFromAnotherRow_violatesPlantingsInSubZone() {
        PlantedZone row = new PlantedZone(BACKYARD, SOUTH_ROW,
                PlantingCollection.of(List.of(planting(BACKYARD, SubZoneName.of("backyard-north")))));

        assertThat(observe(row).violationNames()).anyMatch(n -> n.endsWith("plantingsInSubZone"));
    }
}
