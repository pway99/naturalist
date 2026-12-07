package com.naturalist.arachnids;

import com.naturalist.data.TestEntitySourceTest;
import com.naturalist.observation.OrganismObservation;

class ArachnidObservationTestEntitySourceTest
        extends TestEntitySourceTest<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>, ArachnidObservationTestEntitySource> {

    /**
     * The one exception to the floor of four: observations and photos are the naturalist's own
     * sightings, and the seed holds one. They cannot be gathered from references, and inventing them
     * would put a fake sighting on the public site. Raise this as real sightings are added.
     */
    @Override
    protected int minimumEntities() {
        return 1;
    }
}
