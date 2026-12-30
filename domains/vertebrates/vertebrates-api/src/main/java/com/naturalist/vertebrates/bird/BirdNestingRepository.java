package com.naturalist.vertebrates.bird;

import com.naturalist.data.EntityRepository;
import com.naturalist.vertebrates.BirdNestingId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.List;
import java.util.Set;

interface BirdNestingRepository extends EntityRepository<BirdNestingId, BirdNesting> {

    /** The facts recorded for each of {@code subjects} itself, in one read; a rank with none is skipped. */
    List<BirdNesting> getBySubjects(Set<VertebrateRankName> subjects);
}
