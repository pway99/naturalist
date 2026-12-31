package com.naturalist.authority.eol.traits;

import com.naturalist.data.TestEntitySourceTest;

class EolTraitResourceTestEntitySourceTest extends TestEntitySourceTest<EolResourceName, EolResource, EolTraitResourceTestEntitySource> {

    /** The seed's 20 resources, one with an unknown licence and only ten hand-checked records. */
    @Override
    protected int minimumEntities() {
        return 20;
    }
}
