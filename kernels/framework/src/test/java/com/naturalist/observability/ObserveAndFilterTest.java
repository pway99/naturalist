package com.naturalist.observability;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.ddd.ValueObject;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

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

    @Test
    void validArguments_ofACollection_keepsTheValidElementsAndCountsTheOthers() {
        MethodObserver methodObserver = observer.forMethod("validArguments_ofACollection_keepsTheValidElementsAndCountsTheOthers");

        List<String> valid = methodObserver.validArguments(Arrays.asList("kept", null, " "), "values", Level.WARN,
                (i, value) -> i.notBlank(value, "value")).toList();

        String scope = "ObserveAndFilterTest.validArguments_ofACollection_keepsTheValidElementsAndCountsTheOthers.";
        assertThat(valid).containsExactly("kept");
        assertThat(count(scope + "value", "argument", "warn")).isEqualTo(2);
        assertThat(count(scope + "values", "argument", "warn")).isZero();
    }

    @Test
    void validArguments_ofANullCollection_isEmptyAndCountedOnceUnderItsOwnLabel() {
        MethodObserver methodObserver = observer.forMethod("validArguments_ofANullCollection_isEmptyAndCountedOnceUnderItsOwnLabel");
        Collection<String> missing = null;

        List<String> valid = methodObserver.validArguments(missing, "values", Level.INFO,
                (i, value) -> i.notBlank(value, "value")).toList();

        String scope = "ObserveAndFilterTest.validArguments_ofANullCollection_isEmptyAndCountedOnceUnderItsOwnLabel.";
        assertThat(valid).isEmpty();
        assertThat(count(scope + "values", "argument", "info")).isEqualTo(1);
        assertThat(count(scope + "value", "argument", "info")).isZero();
    }

    @Test
    void validState_ofABehavioralCollection_keepsTheValidElementsAndCountsUnderTheStateKind() {
        MethodObserver methodObserver = observer.forMethod("validState_ofABehavioralCollection_keepsTheValidElementsAndCountsUnderTheStateKind");
        Tags missing = null;

        List<Tag> valid = methodObserver.validState(new Tags(List.of(new Tag("kept"), new Tag(" "))), "tags", Level.WARN,
                (s, tag) -> s.valueObject(tag, "tag")).toList();
        List<Tag> none = methodObserver.validState(missing, "missingTags", Level.WARN,
                (s, tag) -> s.valueObject(tag, "tag")).toList();

        String scope = "ObserveAndFilterTest.validState_ofABehavioralCollection_keepsTheValidElementsAndCountsUnderTheStateKind.";
        assertThat(valid).containsExactly(new Tag("kept"));
        assertThat(none).isEmpty();
        assertThat(count(scope + "tag.text", "state", "warn")).isEqualTo(1);
        assertThat(count(scope + "missingTags", "state", "warn")).isEqualTo(1);
    }

    @Test
    void observerOverloadsOfACollection_scopeTheCountsToTheNamedMethod() {
        Tags missing = null;

        Stream<String> state = observer.validState("observerOverloadsOfACollection_scopeTheCountsToTheNamedMethod",
                Arrays.asList("kept", null), "values", Level.WARN, (s, value) -> s.notNull(value, "value"));
        Stream<Tag> arguments = observer.validArguments("observerOverloadsOfACollection_scopeTheCountsToTheNamedMethod",
                missing, "tags", Level.WARN, (i, tag) -> i.valueObject(tag, "tag"));

        String scope = "ObserveAndFilterTest.observerOverloadsOfACollection_scopeTheCountsToTheNamedMethod.";
        assertThat(state).containsExactly("kept");
        assertThat(arguments).isEmpty();
        assertThat(count(scope + "value", "state", "warn")).isEqualTo(1);
        assertThat(count(scope + "tags", "argument", "warn")).isEqualTo(1);
    }

    private record Tag(String text) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.notBlank(text, "text");
        }
    }

    private static final class Tags extends BehavioralCollection<Tag> {

        private Tags(Collection<Tag> tags) {
            super(tags);
        }
    }
}
