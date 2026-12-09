package com.naturalist.clades;

import com.naturalist.ddd.NamedValues;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A clade slug as a typed name: held as given, and valid only in kebab case. */
class CladeNameTest {

    @Test
    void holdsTheSlugAsGiven() {
        assertThat(NamedValues.value(CladeName.of("Not_A_Slug"))).isEqualTo("Not_A_Slug");
        assertThat(CladeName.of("Not_A_Slug").isValid()).isFalse();
        assertThat(CladeName.of("drosophila-sensu-stricto").isValid()).isTrue();
    }

    @Test
    void readsThroughTheNamedValueStrategy() {
        assertThat(NamedValues.read(CladeName.class, "holometabola")).isEqualTo(CladeName.of("holometabola"));
    }
}
