package com.naturalist.ecology.journal;

import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.observability.Observer;
import com.naturalist.soil.SoilProfileName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JournalConditionsTest {

    private static final Observer observer = Observer.forClass(JournalConditionsTest.class);

    /** A version 4 UUID, which no id of ours has. */
    private static final UUID NOT_VERSION_7 = UUID.fromString("f47ac10b-58cc-4372-a567-0e02b2c3d479");

    private static final Conditions MALFORMED = new Conditions(SoilProfileName.of("Not A Slug"), null);

    @Test
    void conditionsOfValidEntries_areValid() {
        assertThat(JournalFixtures.violations(observer, "conditionsOfValidEntries_areValid", new JournalConditions(
                Map.of(SightingId.create(), Conditions.none()), Map.of(StakeoutId.create(), Conditions.none()))))
                .isEmpty();
    }

    @Test
    void anInvalidId_isAViolation() {
        assertThat(JournalFixtures.violations(observer, "anInvalidId_isAViolation", new JournalConditions(
                Map.of(SightingId.of(NOT_VERSION_7), Conditions.none()),
                Map.of(StakeoutId.of(NOT_VERSION_7), Conditions.none()))))
                .containsExactlyInAnyOrder(".subject.sightings.sighting", ".subject.stakeouts.stakeout");
    }

    @Test
    void invalidConditions_areAViolation() {
        assertThat(JournalFixtures.violations(observer, "invalidConditions_areAViolation", new JournalConditions(
                Map.of(SightingId.create(), MALFORMED), Map.of(StakeoutId.create(), MALFORMED))))
                .containsExactlyInAnyOrder(
                        ".subject.sightings.conditions.soilProfile", ".subject.stakeouts.conditions.soilProfile");
    }

    @Test
    void missingMaps_areAViolation() {
        assertThat(JournalFixtures.violations(observer, "missingMaps_areAViolation", new JournalConditions(null, null)))
                .containsExactlyInAnyOrder(".subject.sightings", ".subject.stakeouts");
    }
}
