package com.naturalist.sensors;

import com.naturalist.data.EntityRepository;
import com.naturalist.zone.ZoneName;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Namespace for the sensors bounded context's repositories (ADR-020). A {@code class}, so the nested
 * contracts stay {@code protected}; cross-domain access goes through the public {@link SensorsQuery}.
 *
 * <ul>
 *   <li>{@link SensorRepository} — {@link Sensor} entities.</li>
 *   <li>{@link ReadingRepository} — {@link SensorReading} entities.</li>
 * </ul>
 */
class SensorsRepository {

    private SensorsRepository() {
    }

    protected interface SensorRepository extends EntityRepository<SensorName, Sensor> {

        /** The sensors installed in any of the given zones, in one read. */
        List<Sensor> getByZoneNames(Set<ZoneName> zoneNames);
    }

    protected interface ReadingRepository extends EntityRepository<SensorReadingId, SensorReading> {

        /**
         * The readings of any of the given zones recorded from {@code from} to {@code to}, both ends
         * inclusive, in one read. Input-bounded by the window.
         */
        List<SensorReading> getByZoneNamesBetween(Set<ZoneName> zoneNames, Instant from, Instant to);
    }
}
