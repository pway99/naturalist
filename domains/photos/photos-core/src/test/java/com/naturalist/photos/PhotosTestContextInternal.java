package com.naturalist.photos;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.photos}. It declares no provisions: the graph builds {@link PhotoQueryImpl}
 * and {@link PhotoCommandImpl} (both {@code @DomainService}, as production wires them) and the
 * {@code PhotoRepositoryMock} by reflection. The one outside-world port, the {@code ImageStore}, is the caller's: a
 * test hands one over as a fake, and {@code PhotosTestContext.create} does so for its callers.
 */
public class PhotosTestContextInternal extends TestContext {
    public PhotosTestContextInternal() {
    }
}
