package com.naturalist.ecology.journal;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.ecology.journal}. It declares no provisions: the graph builds
 * {@link EcologyJournalQueryImpl}, the {@code Ecology*QueryImpl} and {@code Ecology*CommandImpl} classes (all
 * {@code @DomainService}, as production wires them) and the four {@code Ecology*RepositoryMock} by reflection.
 */
public class EcologyTestContextInternal extends TestContext {
    public EcologyTestContextInternal() {
    }
}
