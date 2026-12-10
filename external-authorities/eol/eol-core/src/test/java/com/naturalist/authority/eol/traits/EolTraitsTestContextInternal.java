package com.naturalist.authority.eol.traits;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.authority.eol.traits}. The graph builds the package's
 * {@code @DomainService} query implementations and {@code @MockDomainService} repository mocks by reflection;
 * production takes nothing from outside the package, so this context provides nothing.
 */
public class EolTraitsTestContextInternal extends TestContext {
    public EolTraitsTestContextInternal() {
    }
}
