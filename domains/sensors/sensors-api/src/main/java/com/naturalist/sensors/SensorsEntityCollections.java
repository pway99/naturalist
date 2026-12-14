package com.naturalist.sensors;

import com.naturalist.ddd.BehavioralCollection;

import java.util.Collection;
import java.util.List;

/**
 * Namespace for the sensors bounded context's {@link BehavioralCollection} return types (ADR-011).
 *
 * <ul>
 *   <li>{@link SensorCollection} — multi-result return type for {@link Sensor}.</li>
 *   <li>{@link SensorReadingCollection} — multi-result return type for {@link SensorReading}.</li>
 * </ul>
 */
public interface SensorsEntityCollections {

    final class SensorCollection extends BehavioralCollection<Sensor> {

        SensorCollection(Collection<Sensor> sensors) {
            super(sensors);
        }

        public static SensorCollection of(Collection<Sensor> sensors) {
            return new SensorCollection(sensors);
        }

        public static SensorCollection empty() {
            return new SensorCollection(List.of());
        }
    }

    final class SensorReadingCollection extends BehavioralCollection<SensorReading> {

        SensorReadingCollection(Collection<SensorReading> readings) {
            super(readings);
        }

        public static SensorReadingCollection of(Collection<SensorReading> readings) {
            return new SensorReadingCollection(readings);
        }

        public static SensorReadingCollection empty() {
            return new SensorReadingCollection(List.of());
        }
    }
}
