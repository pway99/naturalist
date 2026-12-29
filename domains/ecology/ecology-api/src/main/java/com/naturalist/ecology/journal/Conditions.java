package com.naturalist.ecology.journal;

import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.ValueObject;
import com.naturalist.measurements.DepthInches;
import com.naturalist.measurements.TemperatureCelsius;
import com.naturalist.observability.Constraints;
import com.naturalist.sensors.SensorName;
import com.naturalist.soil.SoilProfileName;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Consumer;

/**
 * The soil an entry was recorded in, and how warm that soil was. Looked up when the entry is read and never
 * stored on it, so data recorded later still counts.
 *
 * @param soilProfile     the soil profile of the entry's place, or null when the place has none
 * @param soilTemperature the soil-temperature reading nearest the entry, or null when none was close enough
 */
public record Conditions(
        @Nullable SoilProfileName soilProfile,
        @Nullable SoilReading soilTemperature
) implements ReadModel {

    /** How far from an entry's time a reading may be and still count, inclusive. */
    public static final Duration READING_WINDOW = Duration.ofHours(2);

    /** The conditions of an entry nothing is known about. */
    public static Conditions none() {
        return new Conditions(null, null);
    }

    /** Whether either part is known. */
    public boolean recorded() {
        return soilProfile != null || soilTemperature != null;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityNameOrNull(soilProfile, "soilProfile")
                .valueObjectOrNull(soilTemperature, "soilTemperature");
    }

    /**
     * One soil-temperature reading: how warm, how deep, when, and which sensor took it.
     *
     * @param celsius    the soil temperature in degrees Celsius
     * @param depth      the depth of the sensor that took it
     * @param recordedAt when the sensor took it
     * @param sensor     the sensor that took it
     */
    public record SoilReading(
            TemperatureCelsius celsius,
            DepthInches depth,
            Instant recordedAt,
            SensorName sensor
    ) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .namedValue(celsius, "celsius")
                    .namedValue(depth, "depth")
                    .notNull(recordedAt, "recordedAt")
                    .entityName(sensor, "sensor");
        }
    }
}
