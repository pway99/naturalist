package com.naturalist.vertebrates.catalog;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.vertebrates.catalog}. It declares no provisions: the graph builds
 * {@link VertebratesCatalogContribution} by reflection over its one constructor, whose vertebrate queries come from
 * {@link com.naturalist.vertebrates.VertebratesTestContextInternal}.
 */
public class VertebratesCatalogTestContextInternal extends TestContext {
    public VertebratesCatalogTestContextInternal() {
    }
}
