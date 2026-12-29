package com.naturalist.vertebrates.bird;

import com.naturalist.data.EntityQuery;
import com.naturalist.vertebrates.BirdNestingId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.Set;

/** Reads how birds nest. */
public interface BirdNestingQuery extends EntityQuery<BirdNestingId, BirdNesting, BirdNestingCollection> {

    /** The facts recorded for each of {@code subjects} itself, never for a rank above, in one read. */
    BirdNestingCollection forSubjects(Set<VertebrateRankName> subjects);
}
