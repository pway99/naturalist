package com.naturalist.authority.eol.traits;

import com.naturalist.data.TestEntitySourceTest;

class EolInheritedTraitTestEntitySourceTest extends TestEntitySourceTest<EolInheritedTraitName, EolInheritedTrait, EolInheritedTraitTestEntitySource> {

    /** The seed's 12 inherited links. */
    @Override
    protected int minimumEntities() {
        return 12;
    }
}
