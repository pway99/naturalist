package com.naturalist.observability.constraints;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class NoNullElementsConstraintTest {

    private static NoNullElementsConstraint<Collection<String>, Collection<String>> c(Collection<String> v) {
        return new NoNullElementsConstraint<>(v, Function.identity(), "field");
    }

    @Test
    void nullCollection_isValid() {
        assertThat(c(null).isValid()).isTrue();
    }

    @Test
    void emptyCollection_isValid() {
        assertThat(c(List.of()).isValid()).isTrue();
    }

    @Test
    void immutableCollectionWithoutNulls_isValid() {
        assertThat(c(Set.of("a", "b")).isValid()).isTrue();
    }

    @Test
    void collectionWithNullElement_isInvalid() {
        List<String> withNull = new ArrayList<>();
        withNull.add("a");
        withNull.add(null);
        assertThat(c(withNull).isValid()).isFalse();
    }
}
