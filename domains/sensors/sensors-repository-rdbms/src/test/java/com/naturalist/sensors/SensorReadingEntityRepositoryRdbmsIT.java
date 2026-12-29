package com.naturalist.sensors;

import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.measurements.ElectricalConductivity;
import com.naturalist.measurements.MoisturePercent;
import com.naturalist.measurements.TemperatureCelsius;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The {@link SensorReadingEntityRepositoryTest} behavioral contract re-run against real Postgres: the sensor
 * foreign key, the soft zone references, the nullable measurements and the one-select
 * {@code getByZonesBetween}. Requires the seeded standing DB; each test rolls back.
 */
class SensorReadingEntityRepositoryRdbmsIT implements SensorReadingEntityRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public SensorsRepository.ReadingRepository repository() {
        return new SensorReadingEntityRepositoryRdbms(rdbms.mapper(SensorReadingMapper.class));
    }

    /** The sensor is resolved to its id in SQL; an absent sensor writes no row and is reported as not found. */
    @Test
    void insert_unknownSensor_isNotFound() {
        SensorReading orphan = new SensorReading(SensorReadingId.create(),
                TestSensorsIdentifiers.Sensors.NotFound.name, BACKYARD, null, Instant.parse("2026-04-20T12:00:00Z"),
                250, MoisturePercent.of(new BigDecimal("53.2")), null, null, null);

        assertThatThrownBy(() -> repository().insert(orphan)).isInstanceOf(EntityNotFoundException.class);
    }

    /** A reading with every optional measurement present survives the round trip unchanged. */
    @Test
    void optionalMeasurements_roundTrip() {
        SensorReading full = new SensorReading(SensorReadingId.create(),
                TestSensorsIdentifiers.Sensors.BackyardEc.name, BACKYARD, null, Instant.parse("2026-04-20T12:00:00Z"),
                250, MoisturePercent.of(new BigDecimal("53.2")),
                ElectricalConductivity.of(new BigDecimal("0.85")),
                TemperatureCelsius.of(new BigDecimal("17.4")), "sunny");

        repository().insert(full);

        assertThat(repository().getByName(full.id())).contains(full);
    }
}
