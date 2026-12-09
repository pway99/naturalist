package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EolTraitNamesTest {

    private static final String HEX_PK = "0123456789abcdef0123456789abcdef";

    @Test
    void fromTraitPk_lowercases() {
        EolTraitName name = EolTraitName.fromTraitPk("R573-PK211621440");

        assertThat(NamedValues.value(name)).isEqualTo("r573-pk211621440");
        assertThat(name.isValid()).isTrue();
    }

    @Test
    void traitPk_givesEolsFormBack() {
        assertThat(EolTraitName.fromTraitPk("R573-PK211621440").traitPk()).isEqualTo("R573-PK211621440");
        assertThat(EolTraitName.fromTraitPk(HEX_PK).traitPk()).isEqualTo(HEX_PK);
        assertThat(EolTraitName.fromTraitPk(HEX_PK).isValid()).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"R573PK1", "pk-1", "0123456789ABCDEF0123456789ABCDEF0"})
    void fromTraitPk_refusesOtherShapes(String pk) {
        assertThatThrownBy(() -> EolTraitName.fromTraitPk(pk))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("traitPk");
    }

    @Test
    void metadataName_fromMetadataPk_lowercases() {
        EolMetadataName name = EolMetadataName.fromMetadataPk("Reference-145775814");

        assertThat(NamedValues.value(name)).isEqualTo("reference-145775814");
        assertThat(name.isValid()).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"reference145775814", "reference-", "-1"})
    void metadataName_refusesOtherShapes(String pk) {
        assertThatThrownBy(() -> EolMetadataName.fromMetadataPk(pk))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("metadataPk");
    }

    @Test
    void termName_isStableForAUri() {
        EolTermUri uri = EolTermUri.of("http://purl.obolibrary.org/obo/ENVO_00000446");
        EolTermName first = EolTermName.forUri(uri);

        assertThat(first).isEqualTo(EolTermName.forUri(uri));
        assertThat(NamedValues.value(first)).startsWith("t-").hasSize(22);
        assertThat(first.isValid()).isTrue();
    }

    @Test
    void termName_refusesAnInvalidUri() {
        assertThatThrownBy(() -> EolTermName.forUri(EolTermUri.of("urn:x")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("uri");
    }

    @Test
    void resourceName_roundTrips() {
        EolResourceName name = EolResourceName.forResourceId(499);

        assertThat(NamedValues.value(name)).isEqualTo("resource-499");
        assertThat(name.resourceId()).isEqualTo(499);
        assertThat(name.isValid()).isTrue();
    }

    @Test
    void resourceName_refusesZeroAndNull() {
        assertThatThrownBy(() -> EolResourceName.forResourceId(0))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("resourceId");
        assertThatThrownBy(() -> EolResourceName.forResourceId(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("resourceId");
    }

    @Test
    void inheritedName_joinsPageAndTrait() {
        EolInheritedTraitName name = EolInheritedTraitName.of(EolPageId.of("1045608"), EolTraitName.of("r573-pk1"));

        assertThat(NamedValues.value(name)).isEqualTo("1045608-r573-pk1");
        assertThat(name.isValid()).isTrue();
    }

    @Test
    void releaseName_forSnapshot() {
        EolTraitReleaseName name = EolTraitReleaseName.forSnapshot(LocalDate.of(2026, 6, 26));

        assertThat(NamedValues.value(name)).isEqualTo("traits-2026-06-26");
        assertThat(name.isValid()).isTrue();
    }

    @Test
    void releaseName_refusesNull() {
        assertThatThrownBy(() -> EolTraitReleaseName.forSnapshot(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("snapshot");
    }

    @Test
    void termUri_refusesNonHttp() {
        assertThat(EolTermUri.of("urn:x").isValid()).isFalse();
        assertThat(EolTermUri.of(" ").isValid()).isFalse();
        assertThat(EolTermUri.of("https://orcid.org/0000-0002-1825-0097").isValid()).isTrue();
        assertThat(EolTermUri.of("http://eol.org/schema/terms/" + "x".repeat(512)).isValid()).isFalse();
    }

    @Test
    void licence_constantsAreValid() {
        assertThat(EolLicence.CC0_1_0.isValid()).isTrue();
        assertThat(EolLicence.CC_BY_4_0.isValid()).isTrue();
        assertThat(EolLicence.UNKNOWN.isValid()).isTrue();
        assertThat(NamedValues.value(EolLicence.CC_BY_4_0)).isEqualTo("cc-by-4.0");
        assertThat(EolLicence.of("CC BY").isValid()).isFalse();
    }

    @Test
    void traitPk_ofANullName_isRefused() {
        assertThatThrownBy(() -> EolTraitName.of(null).traitPk())
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("value");
    }

    @Test
    void resourceId_ofANameNotBuiltFromAnId_isRefused() {
        assertThat(EolResourceName.forResourceId(452).resourceId()).isEqualTo(452);
        assertThatThrownBy(() -> EolResourceName.of("resource-abc").resourceId())
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("resourceIdForm");
        assertThatThrownBy(() -> EolResourceName.of("resource-9999999999").resourceId())
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("resourceIdForm");
    }

    /** A resource name is valid only as resource- and an id that fits an int, so a record naming another is refused. */
    @ParameterizedTest
    @ValueSource(strings = {"resource-abc", "resource-0", "resource-9999999999", "resources-499", "499"})
    void resourceName_notInTheResourceIdForm_isInvalid(String slug) {
        assertThat(EolResourceName.of(slug).isValid()).isFalse();
        assertThat(EolResourceName.of(slug).errorMessage()).isNotEmpty();
    }

    @Test
    void resourceName_inTheResourceIdForm_isValid() {
        assertThat(EolResourceName.of("resource-452").isValid()).isTrue();
        assertThat(EolResourceName.of("resource-" + Integer.MAX_VALUE).isValid()).isTrue();
    }
}
