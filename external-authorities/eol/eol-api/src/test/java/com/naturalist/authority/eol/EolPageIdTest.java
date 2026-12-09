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

    /** A page id is stored in a long: 18 digits always fit, 19 digits over Long.MAX_VALUE and longer never do. */
    @Test
    void valueBeyondALongIsNotValid() {
        assertThat(EolPageId.of("999999999999999999").isValid()).isTrue();
        assertThat(EolPageId.of("9223372036854775808").isValid()).isFalse();
        assertThat(EolPageId.of("99999999999999999999").isValid()).isFalse();
    }
}
