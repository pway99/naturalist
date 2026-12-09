package com.naturalist.authority.eol.hierarchy;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.authority.eol.hierarchy}. Nothing here needs a hand-built provision:
 * the graph builds the package's {@code @DomainService} implementations and {@code @MockDomainService}
 * repository mocks by reflection.
 */
public class EolHierarchyTestContextInternal extends TestContext {
    public EolHierarchyTestContextInternal() {
    }
}
