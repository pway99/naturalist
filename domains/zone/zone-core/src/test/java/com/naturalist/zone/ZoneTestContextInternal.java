package com.naturalist.zone;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.zone}. It declares no provisions: the graph builds
 * {@link ZoneQueryImpl}, {@link ZoneInfoQueryImpl}, {@link SubZoneQueryImpl}, {@link ZonePhotoQueryImpl},
 * {@link ZoneCommandImpl} and {@link ZonePhotoCommandImpl} (all {@code @DomainService}, as production wires them) and
 * the {@code ZoneInfoRepositoryMock}, {@code SubZoneRepositoryMock} and {@code ZonePhotoRepositoryMock} by
 * reflection. The one outside-world port, the {@code ImageStore}, is the caller's: a test hands one over as a fake,
 * and {@code ZoneTestContext.create} does so for its callers.
 */
public class ZoneTestContextInternal extends TestContext {
    public ZoneTestContextInternal() {
    }
}
