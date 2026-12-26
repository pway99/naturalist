package com.naturalist.chemistry.compound;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What is stored flows out as it is: a missing collection reads as empty, and a bad element is the consumer's to judge. */
class DboCollectionsTest {

    @Test
    void missingCollections_areReadAsEmpty() {
        Compound compound = new CompoundDbo().toEntity(null, null, null);

        assertThat(compound.classification().functionalRoles()).isEmpty();
        assertThat(compound.classification().constituentElements()).isEmpty();
        assertThat(compound.properties()).isEmpty();
    }
}
