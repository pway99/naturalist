package com.naturalist.arachnids;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.arachnids}. The graph builds the package's {@code @DomainService}
 * implementations and {@code @MockDomainService} repository mocks by reflection, so this context provides
 * nothing. Library, the tree of life and the language model come from their own test contexts.
 */
public class ArachnidsTestContextInternal extends TestContext {

    public ArachnidsTestContextInternal() {
    }
}
