package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EolTaxonNameTest {

    @Test
    void fromTaxonIdLowercasesAndTaxonIdRestoresTheCase() {
        EolTaxonName name = EolTaxonName.fromTaxonId("EOL-000001071526");

        assertThat(NamedValues.value(name)).isEqualTo("eol-000001071526");
        assertThat(name.taxonId()).isEqualTo("EOL-000001071526");
        assertThat(name.isValid()).isTrue();
    }

    @Test
    void fromTaxonIdRefusesAnIdWithTooFewDigits() {
        assertThatThrownBy(() -> EolTaxonName.fromTaxonId("EOL-1071526"))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("taxonId");
    }

    @Test
    void fromTaxonIdRefusesAnotherPrefix() {
        assertThatThrownBy(() -> EolTaxonName.fromTaxonId("SYN-000000000001"))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("taxonId");
    }

    @Test
    void fromTaxonIdRefusesNull() {
        assertThatThrownBy(() -> EolTaxonName.fromTaxonId(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("taxonId");
    }

    @Test
    void synonymNameFollowsTheSameShape() {
        EolSynonymName name = EolSynonymName.fromTaxonId("SYN-000000000001");

        assertThat(NamedValues.value(name)).isEqualTo("syn-000000000001");
        assertThat(name.taxonId()).isEqualTo("SYN-000000000001");
        assertThat(name.isValid()).isTrue();
    }

    @Test
    void synonymNameRefusesATooShortId() {
        assertThatThrownBy(() -> EolSynonymName.fromTaxonId("SYN-1"))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("taxonId");
    }

    @Test
    void synonymNameRefusesATaxonId() {
        assertThatThrownBy(() -> EolSynonymName.fromTaxonId("EOL-000001071526"))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("taxonId");
    }

    @Test
    void synonymNameRefusesNull() {
        assertThatThrownBy(() -> EolSynonymName.fromTaxonId(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("taxonId");
    }

    @Test
    void releaseNameForVersionReplacesDotsWithHyphens() {
        EolReleaseName name = EolReleaseName.forVersion("3.2");

        assertThat(NamedValues.value(name)).isEqualTo("dh-3-2");
        assertThat(name.isValid()).isTrue();
    }

    @Test
    void releaseNameForVersionRefusesNull() {
        assertThatThrownBy(() -> EolReleaseName.forVersion(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("version");
    }
}
