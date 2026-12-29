package com.naturalist.chemistry.compound;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ValueObject;
import com.naturalist.measurements.TemperatureCelsius;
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
        TemperatureCelsius minEffectiveTempC,
        TemperatureCelsius maxSafeTempC,
        TemperatureCelsius optimalTempC,
        BigDecimal vaporPressureAt20C,
        String efficacyNotes,
        String safetyNotes
) implements ValueObject {

    /** 10 °F. A difference converts without the 32; it is 5.56 °C, rounded up as the temperatures are. */
    private static final BigDecimal OPTIMAL_WINDOW_DEGREES = new BigDecimal("5.6");

    private static final Observer observer = Observer.forClass(VolatilizationProfile.class);

    public boolean isEffectiveAt(TemperatureCelsius temp) {
        observer.arguments("isEffectiveAt", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        return !temp.isBelow(minEffectiveTempC) && !temp.isAbove(maxSafeTempC);
    }

    public boolean isOptimalAt(TemperatureCelsius temp) {
        observer.arguments("isOptimalAt", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        return temp.isWithin(OPTIMAL_WINDOW_DEGREES, optimalTempC);
    }

    public boolean isSafeAt(TemperatureCelsius temp) {
        observer.arguments("isSafeAt", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        return !temp.isAbove(maxSafeTempC);
    }

    public TemperatureAssessment assess(TemperatureCelsius temp) {
        observer.arguments("assess", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        if (temp.isBelow(minEffectiveTempC)) return TemperatureAssessment.TOO_COLD_INEFFECTIVE;
        if (temp.isAbove(maxSafeTempC)) return TemperatureAssessment.TOO_HOT_DANGEROUS;
        if (isOptimalAt(temp)) return TemperatureAssessment.OPTIMAL;
        return TemperatureAssessment.ACCEPTABLE;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValue(minEffectiveTempC, "minEffectiveTempC")
                .namedValue(maxSafeTempC, "maxSafeTempC")
                .namedValue(optimalTempC, "optimalTempC")
                .isTrue(notAbove(minEffectiveTempC, optimalTempC), "minNotAboveOptimal")
                .isTrue(notAbove(optimalTempC, maxSafeTempC), "optimalNotAboveMaxSafe")
                .notNull(vaporPressureAt20C, "vaporPressureAt20C")
                .notNull(efficacyNotes, "efficacyNotes")
                .notNull(safetyNotes, "safetyNotes");
    }

    /** True unless both temperatures are present, valid, and {@code lower} lies above {@code upper}. */
    private static boolean notAbove(TemperatureCelsius lower, TemperatureCelsius upper) {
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
