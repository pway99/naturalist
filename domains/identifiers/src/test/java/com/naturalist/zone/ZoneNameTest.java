package com.naturalist.zone;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.ddd.NamedValues;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ZoneNameTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void surroundingWhitespaceIsStripped() {
        ZoneName name = ZoneName.of("  Front Yard Meadow ");
        assertThat(NamedValues.value(name)).isEqualTo("Front Yard Meadow");
        assertThat(name.isValid()).isTrue();
    }

    @Test
    void emptyBlankAndNullAreNotValid() {
        assertThat(ZoneName.of("").isValid()).isFalse();
        assertThat(ZoneName.of("   ").isValid()).isFalse();
        assertThat(ZoneName.of(null).isValid()).isFalse();
    }

    @Test
    void sixtyFiveCharactersAreNotValidAndSixtyFourAre() {
        assertThat(ZoneName.of("a".repeat(65)).isValid()).isFalse();
        assertThat(ZoneName.of("a".repeat(64)).isValid()).isTrue();
    }

    @Test
    void spacesAndCapitalsAreAllowed() {
        assertThat(ZoneName.of("Box 1").isValid()).isTrue();
    }

    @Test
    void jsonWritesAPlainStringAndReadsItBack() throws Exception {
        String json = mapper.writeValueAsString(ZoneName.of("Front Yard Meadow"));
        assertThat(json).isEqualTo("\"Front Yard Meadow\"");
        assertThat(mapper.readValue(json, ZoneName.class)).isEqualTo(ZoneName.of("Front Yard Meadow"));
    }
}
