package com.naturalist.insects;

import com.naturalist.fieldnotes.CommonName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** What is stored flows out as it is: a missing collection reads as empty, and a bad element is the consumer's to judge. */
class DboCollectionsTest {

    @Test
    void missingCommonNames_areReadAsEmpty() {
        assertThat(new InsectOrderDbo().toEntity(null).commonNames()).isEmpty();
        assertThat(new InsectFamilyDbo().toEntity(null).commonNames()).isEmpty();
        assertThat(new InsectGenusDbo().toEntity(null).commonNames()).isEmpty();
    }

    @Test
    void missingSpeciesCollections_areReadAsEmpty() {
        InsectSpeciesInfo species = new InsectSpeciesDbo().toEntity(null, null, null, null, null);

        assertThat(species.commonNames()).isEmpty();
        assertThat(species.habitatProfile()).isNull();
        assertThat(species.gardenConnections()).isNull();
    }

    @Test
    void missingGuilds_areReadAsEmpty() {
        assertThat(new InsectFunctionalRoleDbo().toEntity(null).guilds()).isEmpty();
    }

    @Test
    void missingAlternatives_areReadAsEmpty() {
        InsectObservationDbo row = new InsectObservationDbo();
        row.identificationConfidence = 0.5;
        row.identificationEvidence = "eight legs";

        assertThat(row.toEntity(null).identification().alternatives()).isEmpty();
    }

    @Test
    void aBadElement_isKept() {
        Set<CommonName> stored = new HashSet<>();
        stored.add(null);

        assertThat(new InsectOrderDbo().toEntity(stored).commonNames()).containsExactly((CommonName) null);
    }
}
