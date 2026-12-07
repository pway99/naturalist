package com.naturalist.arachnids;

import com.naturalist.data.TestEntitySourceTest;

class ArachnidGenusTestEntitySourceTest
        extends TestEntitySourceTest<ArachnidGenusName, ArachnidGenus, ArachnidGenusTestEntitySource> {

    /**
     * The seed holds one real record for this rank; padding it to the default four would invent data.
     */
    @Override
    protected int minimumEntities() {
        return 1;
    }
}
