package com.naturalist.sensors;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.sensors.SensorsEntityCollections.SensorCollection;
import com.naturalist.zone.ZoneName;

import java.util.Set;

/**
 * Thin adapter for {@link SensorsQuery.SensorQuery}: observe, dispatch, delegate (ADR-010).
 */
@DomainService
class SensorQueryImpl
        extends AbstractEntityQuery<SensorName, Sensor, SensorCollection, SensorsRepository.SensorRepository>
        implements SensorsQuery.SensorQuery {

    SensorQueryImpl(SensorsRepository.SensorRepository repository) {
        super(repository);
    }

    @Override
    public SensorCollection findByNameSet(Set<SensorName> names) {
        observer().arguments("findByNameSet", i -> i.entityNameCollection(names, "names"))
                .throwWhenInvalid();
        return SensorCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public SensorCollection forZones(Set<ZoneName> zones) {
        observer().arguments("forZones", i -> i.entityNameCollection(zones, "zones"))
                .throwWhenInvalid();
        return SensorCollection.of(repository().getByZoneNames(zones));
    }
}
