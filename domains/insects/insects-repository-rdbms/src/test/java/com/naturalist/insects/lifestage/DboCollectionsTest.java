package com.naturalist.insects.lifestage;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What is stored flows out as it is: a missing collection reads as empty, and a bad element is the consumer's to judge. */
class DboCollectionsTest {

    @Test
    void missingCollections_areReadAsEmpty() {
        LarvaStage larva = (LarvaStage) row("LARVA").toEntity(null, null, null, null, null, null, null);
        AdultStage adult = (AdultStage) row("ADULT").toEntity(null, null, null, null, null, null, null);

        assertThat(larva.phenology().windows()).isEmpty();
        assertThat(larva.hostPlants()).isEmpty();
        assertThat(larva.parasitoidHosts()).isEmpty();
        assertThat(adult.nectarSources()).isEmpty();
    }

    private static InsectLifeStageDbo row(String stageKind) {
        InsectLifeStageDbo row = new InsectLifeStageDbo();
        row.stageKind = stageKind;
        return row;
    }
}
