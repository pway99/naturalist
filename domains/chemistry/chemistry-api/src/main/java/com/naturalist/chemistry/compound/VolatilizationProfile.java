package com.naturalist.chemistry.compound;

import com.naturalist.chemistry.TemperatureFahrenheit;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;

import java.math.BigDecimal;
import java.util.function.Consumer;

/**
 * Temperature-dependent volatilization behaviour of a compound.
 * <p>
 * Owned inline by {@link CompoundClassification} as a nullable value object — only volatile
 * compounds (formic acid, thymol, oxalic acid) carry this profile. Non-volatile
 * compounds carry {@code null}.
 */
public record VolatilizationProfile(
        TemperatureFahrenheit minEffectiveTempF,
        TemperatureFahrenheit maxSafeTempF,
        TemperatureFahrenheit optimalTempF,
        BigDecimal vaporPressureAt20C,
        String efficacyNotes,
        String safetyNotes
) implements ValueObject {

    private static final BigDecimal OPTIMAL_WINDOW_DEGREES = BigDecimal.TEN;

    private static final Observer observer = Observer.forClass(VolatilizationProfile.class);

    public boolean isEffectiveAt(TemperatureFahrenheit temp) {
        observer.arguments("isEffectiveAt", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        return !temp.isBelow(minEffectiveTempF) && !temp.isAbove(maxSafeTempF);
    }

    public boolean isOptimalAt(TemperatureFahrenheit temp) {
        observer.arguments("isOptimalAt", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        return temp.isWithin(OPTIMAL_WINDOW_DEGREES, optimalTempF);
    }

    public boolean isSafeAt(TemperatureFahrenheit temp) {
        observer.arguments("isSafeAt", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        return !temp.isAbove(maxSafeTempF);
    }

    public TemperatureAssessment assess(TemperatureFahrenheit temp) {
        observer.arguments("assess", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        if (temp.isBelow(minEffectiveTempF)) return TemperatureAssessment.TOO_COLD_INEFFECTIVE;
        if (temp.isAbove(maxSafeTempF)) return TemperatureAssessment.TOO_HOT_DANGEROUS;
        if (isOptimalAt(temp)) return TemperatureAssessment.OPTIMAL;
        return TemperatureAssessment.ACCEPTABLE;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValue(minEffectiveTempF, "minEffectiveTempF")
                .namedValue(maxSafeTempF, "maxSafeTempF")
                .namedValue(optimalTempF, "optimalTempF")
                .isTrue(notAbove(minEffectiveTempF, optimalTempF), "minNotAboveOptimal")
                .isTrue(notAbove(optimalTempF, maxSafeTempF), "optimalNotAboveMaxSafe")
                .notNull(vaporPressureAt20C, "vaporPressureAt20C")
                .notNull(efficacyNotes, "efficacyNotes")
                .notNull(safetyNotes, "safetyNotes");
    }

    /** True unless both temperatures are present, valid, and {@code lower} lies above {@code upper}. */
    private static boolean notAbove(TemperatureFahrenheit lower, TemperatureFahrenheit upper) {
        if (lower == null || upper == null || !lower.isValid() || !upper.isValid()) {
            return true;
        }
        return NamedValues.value(lower).compareTo(NamedValues.value(upper)) <= 0;
    }

    public enum TemperatureAssessment {
        TOO_COLD_INEFFECTIVE,
        ACCEPTABLE,
        OPTIMAL,
        TOO_HOT_DANGEROUS
    }
}
