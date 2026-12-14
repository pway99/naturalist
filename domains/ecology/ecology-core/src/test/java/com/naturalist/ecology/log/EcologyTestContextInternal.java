package com.naturalist.ecology.log;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.ecology.log}. It declares no provisions: the graph builds
 * {@link EcologyLogQueryImpl} and the four {@code Ecology*QueryImpl} (all {@code @DomainService}, as production
 * wires them) and the four {@code Ecology*RepositoryMock} by reflection.
 */
public class EcologyTestContextInternal extends TestContext {
    public EcologyTestContextInternal() {
    }
}
