package com.naturalist.sensors;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

/**
 * Test data source for {@link SensorReading}: synthetic 4-hourly readings of both sensors from 2026-04-02 to
 * 2026-04-10, with the {@code backyard} 2026-04-06T20:00Z (13:00 PDT) peak of 29.3 C (84.8 F), on a 4-hourly UTC grid containing 20:00Z. Every note reads
 * "synthetic test data", so none can pass for a measurement. Backing catalog:
 * {@code sensors/sensor-readings.json}.
 */
public class SensorReadingTestEntitySource extends TestEntitySource<SensorReadingId, SensorReading> {

    public SensorReadingTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("sensors/sensor-readings.json");
    }

    @Override
    protected List<ForeignKeyConstraint<SensorReading, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "sensorName",
                SensorReading::sensorName,
                SensorTestEntitySource.class));
    }
}
