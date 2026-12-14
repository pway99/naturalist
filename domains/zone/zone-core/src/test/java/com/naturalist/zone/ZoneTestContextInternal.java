package com.naturalist.zone;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.zone}. It declares no provisions: the graph builds
 * {@link ZoneQueryImpl}, {@link ZoneInfoQueryImpl} and {@link SubZoneQueryImpl} (all {@code @DomainService},
 * as production wires them) and the {@code ZoneInfoRepositoryMock} and {@code SubZoneRepositoryMock} by
 * reflection.
 */
public class ZoneTestContextInternal extends TestContext {
    public ZoneTestContextInternal() {
    }
}
