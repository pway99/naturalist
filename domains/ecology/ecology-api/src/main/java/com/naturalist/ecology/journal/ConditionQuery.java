package com.naturalist.ecology.journal;

import java.util.Collection;

/**
 * Read port for the {@link Conditions} of journal entries: the soil profile and soil temperature of the place and
 * time each was recorded. A page of entries costs one read of each source however many entries or zones it spans.
 */
public interface ConditionQuery {

    /**
     * The conditions of every given entry, in one read of the zone's sub-zones, one of its sensors, one of the
     * readings in the entries' time span and one of the soil profiles. An entry with no zone has none.
     */
    JournalConditions forEntries(Collection<Sighting> sightings, Collection<Stakeout> stakeouts);
}
