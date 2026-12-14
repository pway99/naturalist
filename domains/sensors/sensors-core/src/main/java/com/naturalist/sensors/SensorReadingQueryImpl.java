package com.naturalist.sensors;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.sensors.SensorsEntityCollections.SensorReadingCollection;
import com.naturalist.zone.ZoneName;

import java.time.Instant;
import java.util.Set;

/**
 * Thin adapter for {@link SensorsQuery.ReadingQuery}: observe, dispatch, delegate (ADR-010).
 */
@DomainService
class SensorReadingQueryImpl
        extends AbstractEntityQuery<SensorReadingId, SensorReading, SensorReadingCollection, SensorsRepository.ReadingRepository>
        implements SensorsQuery.ReadingQuery {

    SensorReadingQueryImpl(SensorsRepository.ReadingRepository repository) {
        super(repository);
    }

    @Override
    public SensorReadingCollection findByNameSet(Set<SensorReadingId> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return SensorReadingCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public SensorReadingCollection forZonesBetween(Set<ZoneName> zones, Instant from, Instant to) {
        observer().arguments("forZonesBetween", i -> i
                .entityNameCollection(zones, "zones")
                .notNull(from, "from")
                .notNull(to, "to")
                .isTrue(from == null || to == null || !from.isAfter(to), "fromNotAfterTo"))
                .throwWhenInvalid();
        return SensorReadingCollection.of(repository().getByZoneNamesBetween(zones, from, to));
    }
}
