package com.naturalist.arachnids;

import com.naturalist.fieldnotes.CommonName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** What is stored flows out as it is: a missing collection reads as empty, and a bad element is the consumer's to judge. */
class DboCollectionsTest {

    @Test
    void missingCommonNames_areReadAsEmpty() {
        assertThat(new ArachnidOrderDbo().toEntity(null).commonNames()).isEmpty();
        assertThat(new ArachnidFamilyDbo().toEntity(null).commonNames()).isEmpty();
        assertThat(new ArachnidGenusDbo().toEntity(null).commonNames()).isEmpty();
        assertThat(new ArachnidSpeciesDbo().toEntity(null).commonNames()).isEmpty();
    }

    @Test
    void missingAlternatives_areReadAsEmpty() {
        ArachnidObservationDbo row = new ArachnidObservationDbo();
        row.identificationConfidence = 0.5;
        row.identificationEvidence = "eight legs";

        assertThat(row.toEntity(null).identification().alternatives()).isEmpty();
    }

    @Test
    void aBadElement_isKept() {
        Set<CommonName> stored = new HashSet<>();
        stored.add(null);

        assertThat(new ArachnidOrderDbo().toEntity(stored).commonNames()).containsExactly((CommonName) null);
    }
}
