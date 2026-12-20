package com.naturalist.observability;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The terminal steps a method branches on: {@link InvariantObservation#whenValid} / {@code otherwise} puts the valid
 * answer first, {@link InvariantObservation#whenNotValid} / {@code otherwise} the refusal, and
 * {@link InvariantObservation#isNotValid} is the plain guard.
 */
class ConditionalObservationTest {

    private static final MethodObserver methodObserver =
            Observer.forClass(ConditionalObservationTest.class).forMethod("observe");

    @Test
    void whenValid_noViolation_answersIt_only() {
        AtomicInteger notValidRan = new AtomicInteger();

        String answer = methodObserver.state(i -> i.isTrue(true, "held"))
                .whenValid(() -> "page")
                .otherwise(() -> {
                    notValidRan.incrementAndGet();
                    return "refused";
                });

        assertThat(answer).isEqualTo("page");
        assertThat(notValidRan).hasValue(0);
    }

    @Test
    void whenValid_violation_answersOtherwise_only() {
        AtomicInteger validRan = new AtomicInteger();

        String answer = methodObserver.refused("violated")
                .whenValid(() -> {
                    validRan.incrementAndGet();
                    return "page";
                })
                .otherwise(() -> "refused");

        assertThat(answer).isEqualTo("refused");
        assertThat(validRan).hasValue(0);
    }

    @Test
    void isNotValid_answersWhetherAnyConstraintWasViolated() {
        assertThat(methodObserver.arguments(i -> i.isTrue(true, "held")).isNotValid()).isFalse();
        assertThat(methodObserver.arguments(i -> i.isTrue(true, "held").isTrue(false, "violated")).isNotValid()).isTrue();
    }

    @Test
    void whenNotValid_violation_answersTheRefusal_only() {
        AtomicInteger validRan = new AtomicInteger();

        String answer = methodObserver.refused("violated")
                .whenNotValid(() -> "refused")
                .otherwise(() -> {
                    validRan.incrementAndGet();
                    return "page";
                });

        assertThat(answer).isEqualTo("refused");
        assertThat(validRan).hasValue(0);
    }

    @Test
    void whenNotValid_noViolation_answersOtherwise_only() {
        AtomicInteger notValidRan = new AtomicInteger();

        String answer = methodObserver.state(i -> i.isTrue(true, "held"))
                .whenNotValid(() -> {
                    notValidRan.incrementAndGet();
                    return "refused";
                })
                .otherwise(() -> "page");

        assertThat(answer).isEqualTo("page");
        assertThat(notValidRan).hasValue(0);
    }

    @Test
    void isTrueByFunction_nullParent_passes_andThePredicateNeverRuns() {
        AtomicInteger ran = new AtomicInteger();

        InvariantObservation observation = methodObserver.state(i -> i
                .notNull(null, "parent")
                .isTrue((String) null, value -> ran.incrementAndGet() > 0, "predicate"));

        assertThat(observation.violationNames()).containsExactly("ConditionalObservationTest.observe.parent");
        assertThat(ran).hasValue(0);
    }

    @Test
    void isTrueByFunction_failingPredicate_isViolated() {
        InvariantObservation observation = methodObserver.state(i -> i
                .isTrue("", String::isEmpty, "isEmpty")
                .isTrue("", value -> !value.isEmpty(), "notEmpty"));

        assertThat(observation.violationNames()).containsExactly("ConditionalObservationTest.observe.notEmpty");
    }
}
