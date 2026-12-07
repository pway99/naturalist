package com.naturalist.arachnids;

import com.naturalist.data.TestEntitySourceTest;
import com.naturalist.observation.OrganismObservation;

class ArachnidObservationTestEntitySourceTest
        extends TestEntitySourceTest<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>, ArachnidObservationTestEntitySource> {

    /**
     * The seed holds one real record for this rank; padding it to the default four would invent data.
     */
    @Override
    protected int minimumEntities() {
        return 1;
    }
}
