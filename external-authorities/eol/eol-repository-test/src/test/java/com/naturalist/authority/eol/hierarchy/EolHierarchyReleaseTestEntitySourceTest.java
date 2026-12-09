package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.TestEntitySourceTest;

class EolHierarchyReleaseTestEntitySourceTest
        extends TestEntitySourceTest<EolReleaseName, EolHierarchyRelease, EolHierarchyReleaseTestEntitySource> {

    /** One release is live: the seed holds the one real row. */
    @Override
    protected int minimumEntities() {
        return 1;
    }
}
