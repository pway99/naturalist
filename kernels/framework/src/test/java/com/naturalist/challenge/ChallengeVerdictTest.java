package com.naturalist.challenge;

import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChallengeVerdictTest {

    @Test
    void refusesAMissingReason() {
        assertThatThrownBy(() -> ChallengeVerdict.failed("a", null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> ChallengeVerdict.unavailable((String[]) null))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void noReasonIsAllowed() {
        assertThat(ChallengeVerdict.failed().reasons()).isEmpty();
    }
}
