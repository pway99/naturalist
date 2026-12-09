package com.naturalist.authority.eol.traits;

import com.naturalist.data.TestEntitySourceTest;

class EolTraitReleaseTestEntitySourceTest extends TestEntitySourceTest<EolTraitReleaseName, EolTraitRelease, EolTraitReleaseTestEntitySource> {

    /** One release is live: the seed holds the one real row. */
    @Override
    protected int minimumEntities() {
        return 1;
    }
}
