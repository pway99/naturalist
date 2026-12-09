package com.naturalist.authority.eol.traits;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.function.Consumer;

/**
 * The value a trait record (or a metadata record) states: a term, a measurement, free text, or another EOL page
 * (an interaction partner).
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes({
        @JsonSubTypes.Type(value = EolTraitValue.TermValue.class, name = "term"),
        @JsonSubTypes.Type(value = EolTraitValue.Measurement.class, name = "measurement"),
        @JsonSubTypes.Type(value = EolTraitValue.Literal.class, name = "literal"),
        @JsonSubTypes.Type(value = EolTraitValue.PageValue.class, name = "page")
})
public sealed interface EolTraitValue extends ValueObject
        permits EolTraitValue.TermValue, EolTraitValue.Measurement, EolTraitValue.Literal, EolTraitValue.PageValue {

    /** A value that is itself a term, e.g. {@code forest} for a habitat. */
    record TermValue(EolTermUri term) implements EolTraitValue {

        public static TermValue of(EolTermUri term) {
            return new TermValue(term);
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .namedValue(term, "term");
        }
    }

    /**
     * A measurement: the source's value kept verbatim, in the source's {@code units}, and EOL's normalised value
     * parsed, in {@code normalUnits}.
     */
    record Measurement(
            String measurement,
            @Nullable EolTermUri units,
            @Nullable BigDecimal normal,
            @Nullable EolTermUri normalUnits
    ) implements EolTraitValue {

        public static Measurement of(String measurement, @Nullable EolTermUri units, @Nullable BigDecimal normal,
                                     @Nullable EolTermUri normalUnits) {
            return new Measurement(measurement, units, normal, normalUnits);
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(measurement, "measurement")
                    .namedValueOrNull(units, "units")
                    .namedValueOrNull(normalUnits, "normalUnits");
        }
    }

    /** Free text the source gave as the value. */
    record Literal(String text) implements EolTraitValue {

        public static Literal of(String text) {
            return new Literal(text);
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(text, "text");
        }
    }

    /** Another EOL page, e.g. the plant a bee visits. */
    record PageValue(EolPageId page) implements EolTraitValue {

        public static PageValue of(EolPageId page) {
            return new PageValue(page);
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .namedValue(page, "page");
        }
    }
}
