package com.naturalist.garden;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;

import java.util.Objects;
import java.util.Optional;

/**
 * Place-keyed assembly of the {@link PlantedZone} read model from the {@link Planting}s of a bed,
 * at either grain: a whole zone, or one of its subdivisions.
 * <p>
 * Package-private concrete factory (no interface, no {@code Impl} suffix) per ADR-020, mirroring
 * {@code SoilProfileFactory}. Per the producer/consumer rule (ADR-017) it validates its own
 * arguments with {@code throwWhenInvalid()} but only observes the assembled record.
 */
@DomainService
class PlantedZoneFactory {

    private static final Observer observer = Observer.forClass(PlantedZoneFactory.class);
    private final PlantingQuery plantingQuery;

    PlantedZoneFactory(PlantingQuery plantingQuery) {
        Objects.requireNonNull(plantingQuery, "plantingQuery");
        this.plantingQuery = plantingQuery;
    }

    Optional<PlantedZone> buildByZoneName(ZoneName zoneName) {
        MethodObserver methodObserver = observer.forMethod("buildByZoneName");
        methodObserver.arguments(i -> i
                .entityName(zoneName, "zoneName"))
                .throwWhenInvalid();
        return assemble(methodObserver, zoneName, null, plantingQuery.forZoneName(zoneName));
    }

    Optional<PlantedZone> buildBySubZoneName(ZoneName zoneName, SubZoneName subZoneName) {
        MethodObserver methodObserver = observer.forMethod("buildBySubZoneName");
        methodObserver.arguments(i -> i
                .entityName(zoneName, "zoneName")
                .entityName(subZoneName, "subZoneName"))
                .throwWhenInvalid();
        // a row is read by its slug alone; the zone is matched here, so a row asked for under the wrong zone is a miss
        PlantingCollection inZone = PlantingCollection.of(plantingQuery.forSubZoneName(subZoneName).stream()
                .filter(planting -> zoneName.equals(planting.zoneName()))
                .toList());
        return assemble(methodObserver, zoneName, subZoneName, inZone);
    }

    /**
     * No plantings means garden has nothing to say about that place — not an empty record. The
     * assembled record is observed under the build that produced it.
     */
    private static Optional<PlantedZone> assemble(MethodObserver methodObserver, ZoneName zoneName,
                                                  SubZoneName subZoneName, PlantingCollection plantings) {
        if (plantings.isEmpty()) {
            return Optional.empty();
        }
        PlantedZone plantedZone = new PlantedZone(zoneName, subZoneName, plantings);
        methodObserver.state(s -> s
                .readModel(plantedZone, "plantedZone"))
                .observe(Level.WARN);
        return Optional.of(plantedZone);
    }
}
