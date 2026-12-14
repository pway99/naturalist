package com.naturalist.ecology.log;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.ecology.log}. It declares no provisions: the graph builds
 * {@link EcologyLogQueryImpl}, the {@code Ecology*QueryImpl} and {@code Ecology*CommandImpl} classes (all
 * {@code @DomainService}, as production wires them) and the four {@code Ecology*RepositoryMock} by reflection.
 */
public class EcologyTestContextInternal extends TestContext {
    public EcologyTestContextInternal() {
    }
}
