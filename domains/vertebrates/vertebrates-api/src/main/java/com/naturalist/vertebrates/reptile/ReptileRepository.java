package com.naturalist.vertebrates.reptile;

import com.naturalist.data.EntityRepository;
import com.naturalist.vertebrates.ReptileBirthId;
import com.naturalist.vertebrates.ReptileVenomId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.List;
import java.util.Set;

class ReptileRepository {

    protected interface VenomRepository extends EntityRepository<ReptileVenomId, ReptileVenom> {

        /** The facts recorded for each of {@code subjects} itself, in one read; a rank with none is skipped. */
        List<ReptileVenom> getBySubjects(Set<VertebrateRankName> subjects);
    }

    protected interface BirthRepository extends EntityRepository<ReptileBirthId, ReptileBirth> {

        /** The facts recorded for each of {@code subjects} itself, in one read; a rank with none is skipped. */
        List<ReptileBirth> getBySubjects(Set<VertebrateRankName> subjects);
    }
}
