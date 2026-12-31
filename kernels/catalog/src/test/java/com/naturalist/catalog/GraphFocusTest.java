package com.naturalist.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class GraphFocusTest {

    @Test
    void names_aDomainAndASlug() {
        GraphFocus focus = GraphFocus.of("garden-programs/pollinator-pathway");

        assertThat(focus.isValid()).isTrue();
        assertThat(focus.domain()).isEqualTo("garden-programs");
        assertThat(focus.slug()).isEqualTo("pollinator-pathway");
        assertThat(focus).hasToString("garden-programs/pollinator-pathway");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "insects", "insects/", "/battus-philenor", "insects/battus-philenor/x",
            "Insects/battus-philenor", "insects/<script>", "insects/battus philenor", "insects/battus-philenor\n"})
    void anyOtherShape_isNotValid(String value) {
        assertThat(GraphFocus.of(value).isNotValid()).isTrue();
    }

    @Test
    void tooLong_isNotValid() {
        String longest = "insects/" + "a".repeat(GraphFocus.MAX_LENGTH - "insects/".length());

        assertThat(GraphFocus.of(longest).isValid()).isTrue();
        assertThat(GraphFocus.of(longest + "a").isNotValid()).isTrue();
    }

    @Test
    void theDefault_isValid() {
        assertThat(GraphFocus.DEFAULT.isValid()).isTrue();
    }
}
