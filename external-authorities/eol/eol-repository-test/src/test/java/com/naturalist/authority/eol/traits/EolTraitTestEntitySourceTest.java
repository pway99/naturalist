package com.naturalist.authority.eol.traits;

import com.naturalist.data.TestEntitySourceTest;

class EolTraitTestEntitySourceTest extends TestEntitySourceTest<EolTraitName, EolTrait, EolTraitTestEntitySource> {

    /** The seed's 48 trait records. */
    @Override
    protected int minimumEntities() {
        return 48;
    }
}
