package com.naturalist.sensors;

import com.naturalist.data.EntityQuery;
import com.naturalist.sensors.SensorsEntityCollections.SensorCollection;
import com.naturalist.sensors.SensorsEntityCollections.SensorReadingCollection;
import com.naturalist.zone.ZoneName;

import java.time.Instant;
import java.util.Set;

/**
 * Namespace query for the sensors bounded context — the single entry point for reading sensors and their
 * readings.
 *
 * <pre>{@code
 * sensorsQuery.sensors().forZones(Set.of(zone));
 * sensorsQuery.readings().forZonesBetween(Set.of(zone), from, to);
 * }</pre>
 */
public interface SensorsQuery {

    SensorQuery sensors();

    ReadingQuery readings();

    interface SensorQuery extends EntityQuery<SensorName, Sensor, SensorCollection> {

        /** The sensors installed in any of the given zones, in one repository read. */
        SensorCollection forZones(Set<ZoneName> zones);
    }

    interface ReadingQuery extends EntityQuery<SensorReadingId, SensorReading, SensorReadingCollection> {

        /**
         * The readings of any of the given zones recorded from {@code from} to {@code to}, both ends
         * inclusive, in one repository read. Input-bounded by the window; {@code from} must not be after
         * {@code to}.
         */
        SensorReadingCollection forZonesBetween(Set<ZoneName> zones, Instant from, Instant to);
    }
}
