package com.naturalist.fieldnotes;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DescriptionTest {

    @Test
    void isPlaceholderText_thePlaceholder_isTrue() {
        assertThat(Description.PLACEHOLDER.isPlaceholderText()).isTrue();
    }

    @Test
    void isPlaceholderText_theEmDashSpellingStoredByOlderRows_isTrue() {
        String old = "Identified via vision \u2014 description pending.";
        assertThat(new Description(old, old, old, old).isPlaceholderText()).isTrue();
    }

    @Test
    void isPlaceholderText_realTextTheSameAtEveryLevel_isFalse() {
        assertThat(new Description("A wasp.", "A wasp.", "A wasp.", "A wasp.").isPlaceholderText()).isFalse();
    }

    @Test
    void isPlaceholderText_onlySomeLevelsWritten_isFalse() {
        String pending = Description.PLACEHOLDER.preschool();
        assertThat(new Description("A wasp.", pending, pending, pending).isPlaceholderText()).isFalse();
    }

    @Test
    void json_holdsTheFourLevelsAlone() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        Description wasp = new Description("p", "e", "s", "u");

        String json = mapper.writeValueAsString(wasp);

        assertThat(mapper.readTree(json).properties()).extracting(level -> level.getKey())
                .containsExactly("preschool", "elementary", "secondary", "university");
        assertThat(mapper.readValue(json, Description.class)).isEqualTo(wasp);
    }
}
