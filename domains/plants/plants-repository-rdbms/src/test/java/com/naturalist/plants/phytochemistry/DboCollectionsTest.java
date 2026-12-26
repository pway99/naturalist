package com.naturalist.plants.phytochemistry;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What is stored flows out as it is: a missing collection reads as empty, and a bad element is the consumer's to judge. */
class DboCollectionsTest {

    @Test
    void missingRolesAndTissues_areReadAsEmpty() {
        PhytochemicalConstituent constituent = new PhytochemicalConstituentDbo().toEntity(null, null);

        assertThat(constituent.roles()).isEmpty();
        assertThat(constituent.tissues()).isEmpty();
    }
}
