package com.naturalist.arachnids.catalog;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.arachnids.catalog}. It declares no provisions: the graph builds
 * {@link ArachnidsCatalogContribution} by reflection over its one constructor, whose arachnid queries come from
 * {@link com.naturalist.arachnids.ArachnidsTestContextInternal}.
 */
public class ArachnidsCatalogTestContextInternal extends TestContext {
    public ArachnidsCatalogTestContextInternal() {
    }
}
