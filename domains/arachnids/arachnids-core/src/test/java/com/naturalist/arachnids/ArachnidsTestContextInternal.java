package com.naturalist.arachnids;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.arachnids}. Nothing here needs a hand-built provision: the
 * graph builds the package's {@code @DomainService} implementations and {@code @MockDomainService}
 * repository mocks by reflection.
 */
public class ArachnidsTestContextInternal extends TestContext {
    public ArachnidsTestContextInternal() {
    }
}
