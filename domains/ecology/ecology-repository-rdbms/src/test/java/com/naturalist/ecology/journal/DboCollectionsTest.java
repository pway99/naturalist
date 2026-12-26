package com.naturalist.ecology.journal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What is stored flows out as it is: a missing collection reads as empty, and a bad element is the consumer's to judge. */
class DboCollectionsTest {

    @Test
    void missingSightingCollections_areReadAsEmpty() {
        EcologySightingDbo row = new EcologySightingDbo();
        row.identificationConfidence = 0.5;
        Sighting sighting = row.toEntity(null, null, null);

        assertThat(sighting.participants()).isEmpty();
        assertThat(sighting.interactions()).isEmpty();
        assertThat(sighting.identification().alternatives()).isEmpty();
    }

    @Test
    void missingStoryCollections_areReadAsEmpty() {
        Story story = new EcologyStoryDbo().toEntity(null, null);

        assertThat(story.sightings()).isEmpty();
        assertThat(story.stakeouts()).isEmpty();
    }
}
