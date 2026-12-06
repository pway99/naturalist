package com.naturalist.arachnids;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

/**
 * The arachnid orders represented in the garden — the top of the rank chain, so this source
 * declares no foreign key of its own. Every other rank source points, directly or
 * transitively, at one of these records.
 */
public class ArachnidOrderTestEntitySource extends TestEntitySource<ArachnidOrderName, ArachnidOrder> {

    public ArachnidOrderTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("arachnids/arachnid-orders.json");
    }
}
