package com.naturalist.sensors;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.zone.ZoneId;

import java.util.List;
import java.util.Set;

/**
 * In-memory {@link SensorsRepository.SensorRepository} backed by {@link SensorTestEntitySource}.
 */
@MockDomainService
class SensorRepositoryMock
        extends AbstractTestEntityRepository<SensorName, Sensor, SensorTestEntitySource>
        implements SensorsRepository.SensorRepository {

    SensorRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<Sensor> getByZoneNames(Set<ZoneId> zoneNames) {
        observer().arguments("getByZoneNames", i -> i.entityNameCollection(zoneNames, "zoneNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(sensor -> zoneNames.contains(sensor.zone()))
                .toList();
    }
}
