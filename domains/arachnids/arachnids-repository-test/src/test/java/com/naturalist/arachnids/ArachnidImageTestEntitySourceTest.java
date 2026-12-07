package com.naturalist.arachnids;

import com.naturalist.data.TestEntitySourceTest;
import com.naturalist.observation.OrganismImage;

class ArachnidImageTestEntitySourceTest
        extends TestEntitySourceTest<ArachnidImageId, OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>, ArachnidImageTestEntitySource> {

    /**
     * The seed holds one real record for this rank; padding it to the default four would invent data.
     */
    @Override
    protected int minimumEntities() {
        return 1;
    }
}
