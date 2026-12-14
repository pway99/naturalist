package com.naturalist.ecology.journal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ecology.SightingId;

/**
 * Test data source for {@link Sighting}: four sightings from the garden, three of Patrick's (2026-04-04, -06 and
 * -09, so each lines up with the synthetic sensor readings of 2026-04-02..10) and one of Delia's. Participants
 * are real catalogue entries (the pipevine swallowtail and California pipevine, a honey bee and borage); the
 * notes say "Synthetic test entry" because the entries are composed for the tests. Zone and participant
 * references cross a domain boundary, so they declare no foreign key. Backing catalog:
 * {@code ecology/journal/sightings.json}.
 */
public class EcologySightingTestEntitySource extends TestEntitySource<SightingId, Sighting> {

    public EcologySightingTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("ecology/journal/sightings.json");
    }

    @Override
    protected ObjectMapper mapper() {
        return EcologyEntityRefJson.mapper();
    }
}
