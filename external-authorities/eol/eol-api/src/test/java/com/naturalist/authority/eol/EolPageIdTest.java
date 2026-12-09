package com.naturalist.authority.eol;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class EolPageIdTest {

    @Test
    void nonBlankValueIsValid() {
        assertThat(EolPageId.of("1188585").isValid()).isTrue();
    }

    @Test
    void nullValueIsNotValid() {
        assertThat(new EolPageId(null).isValid()).isFalse();
    }

    @Test
    void blankValueIsNotValid() {
        assertThat(new EolPageId("  ").isValid()).isFalse();
    }

    @Test
    void positiveWholeNumberIsValid() {
        assertThat(EolPageId.of("1045608").isValid()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"new", "0", "-5", "12a", ""})
    void nonNumericOrNonPositiveValueIsNotValid(String value) {
        assertThat(EolPageId.of(value).isValid()).isFalse();
    }
}
