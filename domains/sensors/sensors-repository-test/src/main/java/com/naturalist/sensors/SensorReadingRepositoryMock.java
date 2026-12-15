package com.naturalist.sensors;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.zone.ZoneId;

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
    public List<SensorReading> getByZoneNamesBetween(Set<ZoneId> zones, Instant from, Instant to) {
        observer().arguments("getByZoneNamesBetween", i -> i
                .identifierSet(zones, "zones")
                .notNull(from, "from")
                .notNull(to, "to")
                .isTrue(from == null || to == null || !from.isAfter(to), "fromNotAfterTo"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(reading -> zones.contains(reading.zone()))
                .filter(reading -> !reading.recordedAt().isBefore(from) && !reading.recordedAt().isAfter(to))
                .toList();
    }
}
