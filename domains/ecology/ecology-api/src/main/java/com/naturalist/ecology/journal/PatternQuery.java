package com.naturalist.ecology.journal;

import com.naturalist.naturalist.NaturalistName;

/**
 * Read port for {@link Pattern}s: counts over one naturalist's own journal. Nothing here reads another
 * naturalist's entries.
 */
public interface PatternQuery {

    /**
     * The pattern of the subject in the naturalist's own sightings and stakeouts, from one read of each and one
     * lookup of their conditions. A subject with no entries has an empty pattern. The pattern carries the
     * entries behind its counts, newest first, so a caller lists and labels them without reading them again.
     */
    Pattern forNaturalist(NaturalistName naturalist, PatternSubject subject);
}
