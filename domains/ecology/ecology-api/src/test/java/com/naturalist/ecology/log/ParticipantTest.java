package com.naturalist.ecology.log;

import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import static com.naturalist.ecology.log.LogFixtures.BEE;
import static org.assertj.core.api.Assertions.assertThat;

class ParticipantTest {

    private static final Observer observer = Observer.forClass(ParticipantTest.class);

    @Test
    void stage_isCappedAtFortyCharacters() {
        assertThat(LogFixtures.violations(observer, "stage_41", new Participant(BEE, null, "s".repeat(41))))
                .containsExactly(".subject.stage");
        assertThat(LogFixtures.violations(observer, "stage_40", new Participant(BEE, null, "s".repeat(40))))
                .isEmpty();
    }
}
