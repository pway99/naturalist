package com.naturalist.observability.constraints;

import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.constraints.NamedValueConstraints.NamedValueCollectionConstraint;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NamedValueCollectionConstraintTest {

    private static final WebAddress VALID = WebAddress.of("https://eol.org/pages/344");
    private static final WebAddress INVALID = WebAddress.of("not an address");

    @Test
    void validValues_andNoValues_areValid() {
        assertThat(isValid(List.of(VALID))).isTrue();
        assertThat(isValid(List.of())).isTrue();
    }

    @Test
    void aMissingCollection_isInvalid() {
        assertThat(isValid(null)).isFalse();
    }

    @Test
    void aMissingValue_isInvalid() {
        assertThat(isValid(Arrays.asList(VALID, null))).isFalse();
    }

    @Test
    void oneInvalidValue_isInvalid() {
        assertThat(isValid(List.of(VALID, INVALID))).isFalse();
    }

    private static boolean isValid(Collection<WebAddress> addresses) {
        return new NamedValueCollectionConstraint<>(addresses, "addresses").isValid();
    }
}
