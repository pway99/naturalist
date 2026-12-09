package com.naturalist.console.eol;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EolReleaseFeedPropertiesTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void missingReleaseFeed_isRefused_namingTheProperty(String bad) {
        assertThatThrownBy(() -> new EolReleaseFeedProperties(bad))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("naturalist.eol.release-feed")
                .hasMessageContaining("zenodo")
                .hasMessageContaining("fixture");
    }

    @Test
    void unknownReleaseFeed_isRefusedNamingTheAllowedValues() {
        assertThatThrownBy(() -> new EolReleaseFeedProperties("other"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("other")
                .hasMessageContaining("zenodo")
                .hasMessageContaining("fixture");
    }

    @Test
    void releaseFeed_isTrimmedAndCaseInsensitive() {
        assertThat(new EolReleaseFeedProperties(" Zenodo ").releaseFeed()).isEqualTo("zenodo");
        assertThat(new EolReleaseFeedProperties("FIXTURE").releaseFeed()).isEqualTo("fixture");
    }
}
