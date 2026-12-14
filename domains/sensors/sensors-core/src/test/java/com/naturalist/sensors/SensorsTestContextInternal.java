package com.naturalist.sensors;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.sensors}. It declares no provisions: the graph builds
 * {@link SensorsQueryImpl}, {@link SensorQueryImpl} and {@link SensorReadingQueryImpl} (all
 * {@code @DomainService}, as production wires them) and the {@code SensorRepositoryMock} and
 * {@code SensorReadingRepositoryMock} by reflection.
 */
public class SensorsTestContextInternal extends TestContext {
    public SensorsTestContextInternal() {
    }
}
