package com.naturalist.sensors;

import com.naturalist.data.TestEntitySourceTest;

class SensorTestEntitySourceTest
        extends TestEntitySourceTest<SensorName, Sensor, SensorTestEntitySource> {

    /** The garden has two probes in these fixtures; padding the catalog would invent hardware. */
    @Override
    protected int minimumEntities() {
        return 2;
    }
}
