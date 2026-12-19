package com.naturalist.identification;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.identification}. The graph builds the package's {@code @DomainService}
 * implementations by reflection, so this context provides nothing; the language model comes from its own test context.
 */
public class IdentificationTestContextInternal extends TestContext {

    public IdentificationTestContextInternal() {
    }
}
