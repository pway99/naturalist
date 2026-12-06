package com.naturalist.arachnids;

import com.naturalist.data.TestEntitySourceTest;

class ArachnidFamilyTestEntitySourceTest
        extends TestEntitySourceTest<ArachnidFamilyName, ArachnidFamily, ArachnidFamilyTestEntitySource> {

    /**
     * The arachnid catalog holds three real families so far; padding it to the default four would invent data.
     */
    @Override
    protected int minimumEntities() {
        return 3;
    }
}
