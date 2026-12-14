package com.naturalist.ecology.journal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ecology.StakeoutFindId;

import java.util.List;

/**
 * Test data source for {@link StakeoutFind}: the honey bees at Patrick's borage, the swallowtail laying eggs on his
 * pipevine, and the honey bees at Delia's borage. Each find keys to its stakeout's {@link StakeoutInfo}. Backing
 * catalog: {@code ecology/journal/stakeout-finds.json}.
 */
public class EcologyStakeoutFindTestEntitySource extends TestEntitySource<StakeoutFindId, StakeoutFind> {

    public EcologyStakeoutFindTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("ecology/journal/stakeout-finds.json");
    }

    @Override
    protected ObjectMapper mapper() {
        return EcologyEntityRefJson.mapper();
    }

    @Override
    protected List<ForeignKeyConstraint<StakeoutFind, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "stakeoutId",
                StakeoutFind::stakeoutId,
                EcologyStakeoutInfoTestEntitySource.class));
    }
}
