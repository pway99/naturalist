package com.naturalist.sensors;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

/**
 * Test data source for {@link Sensor}: a WH52 in {@code backyard} at 10 inches and a WH51 in {@code box-1}.
 * The data is synthetic (every note says so) until the Ecowitt client supplies real sensors. Backing
 * catalog: {@code sensors/sensors.json}.
 */
public class SensorTestEntitySource extends TestEntitySource<SensorName, Sensor> {

    public SensorTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("sensors/sensors.json");
    }
}
