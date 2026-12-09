package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.NamedValues;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class EolLandmarkTest {

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void levelsOneToThreeAreValid(int level) {
        assertThat(EolLandmark.of(level).isValid()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 4, -1})
    void otherLevelsAreNotValid(int level) {
        assertThat(EolLandmark.of(level).isValid()).isFalse();
    }

    @Test
    void nullIsNotValid() {
        assertThat(EolLandmark.of((Integer) null).isValid()).isFalse();
    }

    @Test
    void readsFromText() {
        assertThat(NamedValues.value(EolLandmark.of("2"))).isEqualTo(2);
        assertThat(EolLandmark.of("two").isValid()).isFalse();
    }
}
