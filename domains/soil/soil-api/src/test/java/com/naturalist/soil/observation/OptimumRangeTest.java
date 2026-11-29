package com.naturalist.soil.observation;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class OptimumRangeTest {

    private static final Observer observer = Observer.forClass(OptimumRangeTest.class);

    /** Nitrate-N on CH 2671853-001: {@code 5.3 - 7.2}. */
    @Test
    void closedRangeHasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("closedRangeHasNoViolations");
        OptimumRange.Closed range = new OptimumRange.Closed(new BigDecimal("5.3"), new BigDecimal("7.2"));

        InvariantObservation result = methodObserver.observable(range, "range");

        assertThat(result.violations()).isEmpty();
    }

    /** Soluble sodium on CH 2671853-001: {@code < 19}, with no floor invented for it. */
    @Test
    void upperBoundedRangeHasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("upperBoundedRangeHasNoViolations");
        OptimumRange.UpperBounded range = new OptimumRange.UpperBounded(new BigDecimal("19"));

        InvariantObservation result = methodObserver.observable(range, "range");

        assertThat(result.violations()).isEmpty();
    }

    /** {@code ---} on the report. No bounds, nothing to violate. */
    @Test
    void notApplicableHasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("notApplicableHasNoViolations");

        InvariantObservation result = methodObserver.observable(new OptimumRange.NotApplicable(), "range");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void invertedClosedRangeIsRejected() {
        MethodObserver methodObserver = observer.forMethod("invertedClosedRangeIsRejected");
        OptimumRange.Closed range = new OptimumRange.Closed(new BigDecimal("7.2"), new BigDecimal("5.3"));

        InvariantObservation result = methodObserver.observable(range, "range");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".range.minNotAboveMax");
    }

    @Test
    void closedRangeMissingBothBoundsProducesOneViolationPerField() {
        MethodObserver methodObserver = observer.forMethod("closedRangeMissingBothBoundsProducesOneViolationPerField");
        OptimumRange.Closed range = new OptimumRange.Closed(null, null);

        InvariantObservation result = methodObserver.observable(range, "range");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".range.min", ".range.max");
    }

    @Test
    void upperBoundedWithoutACeilingIsRejected() {
        MethodObserver methodObserver = observer.forMethod("upperBoundedWithoutACeilingIsRejected");

        InvariantObservation result =
                methodObserver.observable(new OptimumRange.UpperBounded(null), "range");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".range.max");
    }
}
