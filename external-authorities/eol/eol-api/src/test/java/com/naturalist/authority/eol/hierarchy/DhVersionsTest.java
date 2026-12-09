package com.naturalist.authority.eol.hierarchy;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DhVersionsTest {

    @Test
    void versionIn_versionInTheTitle() {
        assertThat(DhVersions.versionIn("EOL Dynamic Hierarchy version 3.2")).isEqualTo("3.2");
    }

    @Test
    void versionIn_variantTitle_keepsTheVersionOnly() {
        assertThat(DhVersions.versionIn("EOL Dynamic Hierarchy version 3.1 with higher classification")).isEqualTo("3.1");
    }

    @Test
    void versionIn_titleWithoutVersion_isNull() {
        assertThat(DhVersions.versionIn("EOL Dynamic Hierarchy: DH223test.zip")).isNull();
    }

    @Test
    void versionIn_ignoresCase() {
        assertThat(DhVersions.versionIn("EOL Dynamic Hierarchy Version 2.2.6")).isEqualTo("2.2.6");
    }

    @Test
    void versionIn_null_isNull() {
        assertThat(DhVersions.versionIn(null)).isNull();
    }

    @Test
    void compare_isNumericPerSegment() {
        assertThat(DhVersions.compare("3.10", "3.2")).isPositive();
    }

    @Test
    void compare_sameVersion_isZero() {
        assertThat(DhVersions.compare("3.2", "3.2")).isZero();
    }

    @Test
    void compare_shorterVersion_padsWithZero() {
        assertThat(DhVersions.compare("2.2.6", "3")).isNegative();
        assertThat(DhVersions.compare("3", "3.0")).isZero();
    }

    @Test
    void isVersion_acceptsDottedNumbersOnly() {
        assertThat(DhVersions.isVersion("3.2")).isTrue();
        assertThat(DhVersions.isVersion("3.2a")).isFalse();
        assertThat(DhVersions.isVersion(null)).isFalse();
    }
}
