package com.naturalist.authority.eol.traits;

import com.naturalist.data.TestEntitySourceTest;

class EolTermTestEntitySourceTest extends TestEntitySourceTest<EolTermName, EolTerm, EolTermTestEntitySource> {

    /** The seed's 71 terms: every URI the sample uses. */
    @Override
    protected int minimumEntities() {
        return 71;
    }
}
