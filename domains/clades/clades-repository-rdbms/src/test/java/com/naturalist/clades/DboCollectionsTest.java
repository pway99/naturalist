package com.naturalist.clades;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What is stored flows out as it is: a missing collection reads as empty, and a bad element is the consumer's to judge. */
class DboCollectionsTest {

    @Test
    void aMissingLowerSet_isReadAsEmpty() {
        CladeInfoDbo row = new CladeInfoDbo();
        row.placementKind = "BETWEEN_RUNGS";

        assertThat(((CladeInfo.BetweenRungs) row.toEntity(null).placement()).lower()).isEmpty();
    }
}
