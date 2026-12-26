package com.naturalist.plants;

import com.naturalist.fieldnotes.CommonName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** What is stored flows out as it is: a missing collection reads as empty, and a bad element is the consumer's to judge. */
class DboCollectionsTest {

    @Test
    void missingCommonNames_areReadAsEmpty() {
        assertThat(new PlantOrderDbo().toEntity(null).commonNames()).isEmpty();
        assertThat(new PlantFamilyDbo().toEntity(null).commonNames()).isEmpty();
        assertThat(new PlantGenusDbo().toEntity(null).commonNames()).isEmpty();
    }

    @Test
    void missingSpeciesCollections_areReadAsEmpty() {
        PlantSpecies species = new PlantSpeciesDbo().toEntity(null, null);

        assertThat(species.nativeBioregions()).isEmpty();
        assertThat(species.commonNames()).isEmpty();
    }

    @Test
    void missingRoles_areReadAsEmpty() {
        assertThat(new PlantEcologicalRoleDbo().toEntity(null).roles()).isEmpty();
    }

    @Test
    void missingAlternatives_areReadAsEmpty() {
        PlantObservationDbo row = new PlantObservationDbo();
        row.identificationConfidence = 0.5;
        row.identificationEvidence = "eight legs";

        assertThat(row.toEntity(null).identification().alternatives()).isEmpty();
    }

    @Test
    void aBadElement_isKept() {
        Set<CommonName> stored = new HashSet<>();
        stored.add(null);

        assertThat(new PlantOrderDbo().toEntity(stored).commonNames()).containsExactly((CommonName) null);
    }
}
