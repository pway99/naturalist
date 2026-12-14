package com.naturalist.ecology.log;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ecology.StakeoutId;

/**
 * Test data source for {@link StakeoutInfo}, the roots of the stakeouts: three of Patrick's (a borage stakeout with
 * honey bees, an empty pipevine stakeout, a pipevine stakeout with a swallowtail laying eggs) and one of Delia's.
 * Their finds are {@link EcologyStakeoutFindTestEntitySource}'s. Backing catalog: {@code ecology/log/stakeouts.json}.
 */
public class EcologyStakeoutInfoTestEntitySource extends TestEntitySource<StakeoutId, StakeoutInfo> {

    public EcologyStakeoutInfoTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("ecology/log/stakeouts.json");
    }

    @Override
    protected ObjectMapper mapper() {
        return EcologyEntityRefJson.mapper();
    }
}
