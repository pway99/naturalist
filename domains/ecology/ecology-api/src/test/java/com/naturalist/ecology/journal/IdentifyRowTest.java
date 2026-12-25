package com.naturalist.ecology.journal;

import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageUpload;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IdentifyRowTest {

    private static final Observer observer = Observer.forClass(IdentifyRowTest.class);

    @Test
    void location_upTo200CharactersAfterTrimming_isValid() {
        assertThat(violations("location_upTo200CharactersAfterTrimming_isValid", "  " + "x".repeat(200) + "  "))
                .doesNotContain(".subject.location");
        assertThat(violations("location_upTo200CharactersAfterTrimming_isValid", null))
                .doesNotContain(".subject.location");
    }

    @Test
    void location_over200Characters_isNot() {
        assertThat(violations("location_over200Characters_isNot", "x".repeat(201))).contains(".subject.location");
    }

    private static List<String> violations(String method, String location) {
        return JournalFixtures.violations(observer, method, new IdentifyRow(
                ImageUpload.of(new byte[]{1}), "the bee", null, null, location, null));
    }
}
