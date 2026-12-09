package com.naturalist.library;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.library}. It declares no provisions: every library class has
 * one constructor, so the graph builds them all by reflection over the {@code @DomainService}
 * implementations and the {@code @MockDomainService} repository mocks. {@code TreeOfLifeQuery}'s
 * implementation is clades-core's, in this package; the graph finds it only where clades-core is on the
 * class path ({@code clades-test-context}).
 */
public class LibraryTestContextInternal extends TestContext {
    public LibraryTestContextInternal() {
    }
}
