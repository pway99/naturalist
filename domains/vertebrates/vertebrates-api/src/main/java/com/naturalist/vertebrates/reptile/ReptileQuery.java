package com.naturalist.vertebrates.reptile;

import com.naturalist.data.EntityQuery;
import com.naturalist.vertebrates.ReptileBirthId;
import com.naturalist.vertebrates.ReptileVenomId;
import com.naturalist.vertebrates.VertebrateRankName;
import com.naturalist.vertebrates.reptile.ReptileEntityCollections.BirthCollection;
import com.naturalist.vertebrates.reptile.ReptileEntityCollections.VenomCollection;

import java.util.Set;

/** Reads the facts only reptiles have: venom, and eggs or live young. */
public interface ReptileQuery {

    VenomQuery venoms();

    BirthQuery births();

    interface VenomQuery extends EntityQuery<ReptileVenomId, ReptileVenom, VenomCollection> {

        /** The facts recorded for each of {@code subjects} itself, never for a rank above, in one read. */
        VenomCollection forSubjects(Set<VertebrateRankName> subjects);
    }

    interface BirthQuery extends EntityQuery<ReptileBirthId, ReptileBirth, BirthCollection> {

        /** The facts recorded for each of {@code subjects} itself, never for a rank above, in one read. */
        BirthCollection forSubjects(Set<VertebrateRankName> subjects);
    }
}
