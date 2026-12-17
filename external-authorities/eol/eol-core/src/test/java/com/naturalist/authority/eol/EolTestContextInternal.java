package com.naturalist.authority.eol;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.authority.eol}. The graph builds the package's {@code @DomainService}
 * implementations by reflection; production takes its queries from the hierarchy and traits packages, whose own
 * contexts build them, so this context provides nothing.
 */
public class EolTestContextInternal extends TestContext {
    public EolTestContextInternal() {
    }
}
