package com.naturalist.resilience;

import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NoOpResilienceTest {

    private static final Supplier<String> NOTHING = null;

    private final Resilience resilience = Resilience.noOp();

    @Test
    void everyStrategyRunsWhatItIsGiven() {
        assertThat(resilience.retry("x").execute(() -> 1)).isEqualTo(1);
        assertThat(resilience.timeout("x").execute(() -> 2)).isEqualTo(2);
        assertThat(resilience.circuitBreaker("x").execute(() -> 3)).isEqualTo(3);
        assertThat(resilience.bulkhead("x").execute(() -> 4)).isEqualTo(4);
        assertThat(resilience.rateLimiter("x").forKey("y").execute(() -> 5)).isEqualTo(5);
    }

    @Test
    void refusesNothingToRun() {
        assertThatThrownBy(() -> resilience.retry("x").execute(NOTHING)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> resilience.retry("x").execute((Runnable) null))
                .isInstanceOf(InvariantViolationException.class);
    }
}
