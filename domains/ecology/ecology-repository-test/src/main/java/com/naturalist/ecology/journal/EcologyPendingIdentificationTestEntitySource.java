package com.naturalist.ecology.journal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ecology.PendingIdentificationId;

/**
 * Test data source for {@link PendingIdentification}: three of Patrick's requests (one waiting and claimed by a worker,
 * one not kept, one failed) and one of Delia's, waiting and unclaimed. The zone and the participant reference cross a
 * domain boundary, and {@code correcting} is a soft reference to a sighting, so none declares a foreign key. Backing
 * catalog: {@code ecology/journal/pending-identifications.json}.
 */
public class EcologyPendingIdentificationTestEntitySource
        extends TestEntitySource<PendingIdentificationId, PendingIdentification> {

    public EcologyPendingIdentificationTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("ecology/journal/pending-identifications.json");
    }

    @Override
    protected ObjectMapper mapper() {
        return EcologyEntityRefJson.mapper();
    }
}
