package com.naturalist.sensors;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.zone.ZoneName;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * In-memory {@link SensorsRepository.ReadingRepository} backed by {@link SensorReadingTestEntitySource}.
 */
@MockDomainService
class SensorReadingRepositoryMock
        extends AbstractTestEntityRepository<SensorReadingId, SensorReading, SensorReadingTestEntitySource>
        implements SensorsRepository.ReadingRepository {

    SensorReadingRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<SensorReading> getByZoneNamesBetween(Set<ZoneName> zoneNames, Instant from, Instant to) {
        observer().arguments("getByZoneNamesBetween", i -> i
                .entityNameCollection(zoneNames, "zoneNames")
                .notNull(from, "from")
                .notNull(to, "to")
                .isTrue(from == null || to == null || !from.isAfter(to), "fromNotAfterTo"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(reading -> zoneNames.contains(reading.zoneName()))
                .filter(reading -> !reading.recordedAt().isBefore(from) && !reading.recordedAt().isAfter(to))
                .toList();
    }
}
