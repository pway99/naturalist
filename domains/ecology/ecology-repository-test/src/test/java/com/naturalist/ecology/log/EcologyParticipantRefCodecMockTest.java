package com.naturalist.ecology.log;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EcologyParticipantRefCodecMockTest {

    @Test
    void supports_nullRef_answersFalse() {
        assertThat(new EcologyParticipantRefCodecMock().supports(null)).isFalse();
    }
}
