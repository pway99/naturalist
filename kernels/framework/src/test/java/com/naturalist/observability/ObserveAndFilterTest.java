package com.naturalist.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Observe-and-filter: {@code validState} / {@code validArguments} are predicates a stream filter keeps the valid
 * elements with, each failing element counted once under the caller's scope ({@code Class.method.label}) at the
 * level given, with the kind the predicate names.
 */
class ObserveAndFilterTest {

    private static final String CHECK = "naturalist.invariant.check";
    private static final Observer observer = Observer.forClass(ObserveAndFilterTest.class);

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    @BeforeEach
    void bindMeters() {
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void unbindMeters() {
        Metrics.removeRegistry(meters);
    }

    private double count(String name, String kind, String level) {
        Counter counter = meters.find(CHECK).tag("name", name).tag("kind", kind).tag("level", level)
                .tag("outcome", "violated").counter();
        return counter == null ? 0 : counter.count();
    }

    @Test
    void validState_keepsTheValidElementsAndCountsEachInvalidOneAtTheLevelGiven() {
        MethodObserver methodObserver = observer.forMethod("validState_keepsTheValidElementsAndCountsEachInvalidOneAtTheLevelGiven");
        List<String> values = Arrays.asList("kept", " ", null, "also-kept");

        List<String> valid = values.stream()
                .filter(methodObserver.validState(Level.WARN, (s, value) -> s.notBlank(value, "value")))
                .toList();

        assertThat(valid).containsExactly("kept", "also-kept");
        assertThat(count("ObserveAndFilterTest.validState_keepsTheValidElementsAndCountsEachInvalidOneAtTheLevelGiven.value",
                "state", "warn")).isEqualTo(2);
    }

    @Test
    void validArguments_countsUnderTheArgumentKind() {
        MethodObserver methodObserver = observer.forMethod("validArguments_countsUnderTheArgumentKind");

        List<String> valid = Arrays.asList("kept", null).stream()
                .filter(methodObserver.validArguments(Level.INFO, (s, value) -> s.notNull(value, "value")))
                .toList();

        assertThat(valid).containsExactly("kept");
        assertThat(count("ObserveAndFilterTest.validArguments_countsUnderTheArgumentKind.value", "argument", "info"))
                .isEqualTo(1);
        assertThat(count("ObserveAndFilterTest.validArguments_countsUnderTheArgumentKind.value", "state", "info"))
                .isZero();
    }

    @Test
    void observerOverloads_scopeTheCountToTheNamedMethod() {
        List<String> state = Arrays.asList("kept", null).stream()
                .filter(observer.validState("observerOverloads_scopeTheCountToTheNamedMethod", Level.WARN,
                        (s, value) -> s.notNull(value, "stateValue")))
                .toList();
        List<String> arguments = Arrays.asList(null, "kept").stream()
                .filter(observer.validArguments("observerOverloads_scopeTheCountToTheNamedMethod", Level.INFO,
                        (s, value) -> s.notNull(value, "argumentValue")))
                .toList();

        assertThat(state).containsExactly("kept");
        assertThat(arguments).containsExactly("kept");
        assertThat(count("ObserveAndFilterTest.observerOverloads_scopeTheCountToTheNamedMethod.stateValue", "state",
                "warn")).isEqualTo(1);
        assertThat(count("ObserveAndFilterTest.observerOverloads_scopeTheCountToTheNamedMethod.argumentValue",
                "argument", "info")).isEqualTo(1);
    }
}
