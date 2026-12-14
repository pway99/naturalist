package com.naturalist.ecology.log;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ecology.WatchId;

/**
 * Test data source for {@link Watch}: three of Patrick's watches (a borage watch with honey bees, an empty
 * pipevine watch, a pipevine watch with a swallowtail laying eggs) and one of Delia's. Backing catalog:
 * {@code ecology/log/watches.json}.
 */
public class EcologyWatchTestEntitySource extends TestEntitySource<WatchId, Watch> {

    public EcologyWatchTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("ecology/log/watches.json");
    }

    @Override
    protected ObjectMapper mapper() {
        return EcologyEntityRefJson.mapper();
    }
}
