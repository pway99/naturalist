package com.naturalist.arachnids;

import com.naturalist.data.TestEntitySourceTest;

class ArachnidOrderTestEntitySourceTest
        extends TestEntitySourceTest<ArachnidOrderName, ArachnidOrder, ArachnidOrderTestEntitySource> {

    /**
     * The seed holds one real record for this rank; padding it to the default four would invent data.
     */
    @Override
    protected int minimumEntities() {
        return 1;
    }
}
