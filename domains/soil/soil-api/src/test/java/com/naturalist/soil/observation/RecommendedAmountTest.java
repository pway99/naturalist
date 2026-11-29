package com.naturalist.soil.observation;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class RecommendedAmountTest {

    private static final Observer observer = Observer.forClass(RecommendedAmountTest.class);

    /** Box 1's potassium row: {@code 11.2 Lbs/1000 SqFt}. */
    @Test
    void quantityHasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("quantityHasNoViolations");

        InvariantObservation result = methodObserver.observable(
                new RecommendedAmount.Quantity(new BigDecimal("11.2")), "amount");

        assertThat(result.violations()).isEmpty();
    }

    /** Box 1's Lime Requirement: {@code 0 Tons/AF}. A computed zero is a real answer. */
    @Test
    void quantityOfZeroHasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("quantityOfZeroHasNoViolations");

        InvariantObservation result =
                methodObserver.observable(new RecommendedAmount.Quantity(BigDecimal.ZERO), "amount");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void noneHasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("noneHasNoViolations");

        InvariantObservation result = methodObserver.observable(new RecommendedAmount.None(), "amount");

        assertThat(result.violations()).isEmpty();
    }

    /** Both reports' Gypsum Requirement: {@code < 0.50 Tons/AF}. */
    @Test
    void belowDetectionLimitHasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("belowDetectionLimitHasNoViolations");

        InvariantObservation result = methodObserver.observable(
                new RecommendedAmount.BelowDetectionLimit(new BigDecimal("0.50")), "amount");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void negativeQuantityIsRejected() {
        MethodObserver methodObserver = observer.forMethod("negativeQuantityIsRejected");

        InvariantObservation result = methodObserver.observable(
                new RecommendedAmount.Quantity(new BigDecimal("-1")), "amount");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".amount.value");
    }

    /**
     * {@code < 0} is not a statement about anything, and {@code < 0.00} would be a roundabout way
     * of saying zero. A censoring bound has to be positive to carry information.
     */
    @Test
    void nonPositiveDetectionLimitIsRejected() {
        MethodObserver methodObserver = observer.forMethod("nonPositiveDetectionLimitIsRejected");

        InvariantObservation result = methodObserver.observable(
                new RecommendedAmount.BelowDetectionLimit(BigDecimal.ZERO), "amount");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".amount.limit");
    }

    @Test
    void missingValuesProduceAViolation() {
        MethodObserver methodObserver = observer.forMethod("missingValuesProduceAViolation");

        assertThat(methodObserver.observable(new RecommendedAmount.Quantity(null), "amount")
                .violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".amount.value");
    }
}
