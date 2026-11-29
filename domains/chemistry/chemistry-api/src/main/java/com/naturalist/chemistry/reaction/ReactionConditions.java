package com.naturalist.chemistry.reaction;

import com.naturalist.chemistry.TemperatureFahrenheit;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The conditions under which a reaction occurs.
 * Temperature range, pH range, moisture requirement, biological catalyst.
 * <p>
 * Agnostic to specific reaction — values from reactions.json.
 * <p>
 * Examples from garden context:
 * - Sulfur oxidation: requires Thiobacillus bacteria (biological catalyst),
 * accelerates above 77°F, requires moist aerobic soil
 * - Gypsum dissolution: moisture required, temperature-moderate effect,
 * no biological catalyst needed
 * - Formic acid fumigation: temperature-driven vapor pressure,
 * dangerous above 85°F
 */
public record ReactionConditions(
        @Nullable TemperatureFahrenheit minTempF,
        @Nullable TemperatureFahrenheit maxTempF,
        @Nullable TemperatureFahrenheit optimalTempF,
        Boolean requiresMoisture,
        Boolean requiresAerobicConditions,
        Boolean requiresBiologicalCatalyst,
        @Nullable String biologicalCatalyst,
        @Nullable BigDecimal minPh,
        @Nullable BigDecimal maxPh
) implements ValueObject {

    private static final MathContext RATE_PRECISION = new MathContext(4, RoundingMode.HALF_UP);

    private static final BigDecimal PH_MAX = BigDecimal.valueOf(14);

    private static final Observer observer = Observer.forClass(ReactionConditions.class);

    /**
     * The biological catalyst as an Optional — empty if no biological catalyst is required.
     */
    public Optional<String> biologicalCatalystOptional() {
        return Optional.ofNullable(biologicalCatalyst);
    }

    public boolean isTemperatureDependent() {
        return minTempF != null || maxTempF != null || optimalTempF != null;
    }

    /**
     * Is the reaction likely occurring at the given temperature?
     * Returns false if temperature is outside the defined range.
     */
    public boolean isActiveAt(TemperatureFahrenheit temp) {
        observer.arguments("isActiveAt", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        if (minTempF != null && temp.isBelow(minTempF)) return false;
        if (maxTempF != null && temp.isAbove(maxTempF)) return false;
        return true;
    }

    /**
     * Relative reaction rate at the given temperature.
     * {@code BigDecimal.ZERO} = not occurring. {@code BigDecimal.ONE} = optimal rate.
     * Linear approximation between min, optimal, and max.
     */
    public BigDecimal relativeRateAt(TemperatureFahrenheit temp) {
        observer.arguments("relativeRateAt", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        if (!isActiveAt(temp)) return BigDecimal.ZERO;
        if (optimalTempF == null) return BigDecimal.ONE;
        BigDecimal t = NamedValues.value(temp);
        BigDecimal opt = NamedValues.value(optimalTempF);
        int cmp = t.compareTo(opt);
        if (cmp == 0) return BigDecimal.ONE;
        if (cmp < 0 && minTempF != null) {
            BigDecimal numerator = t.subtract(NamedValues.value(minTempF));
            BigDecimal denominator = opt.subtract(NamedValues.value(minTempF));
            return numerator.divide(denominator, RATE_PRECISION);
        }
        if (cmp > 0 && maxTempF != null) {
            BigDecimal numerator = NamedValues.value(maxTempF).subtract(t);
            BigDecimal denominator = NamedValues.value(maxTempF).subtract(opt);
            return numerator.divide(denominator, RATE_PRECISION);
        }
        return new BigDecimal("0.5");
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValueOrNull(minTempF, "minTempF")
                .namedValueOrNull(maxTempF, "maxTempF")
                .namedValueOrNull(optimalTempF, "optimalTempF")
                .isTrue(notAbove(minTempF, optimalTempF), "minNotAboveOptimal")
                .isTrue(notAbove(optimalTempF, maxTempF), "optimalNotAboveMax")
                .isTrue(notAbove(minTempF, maxTempF), "minNotAboveMax")
                .notNull(requiresMoisture, "requiresMoisture")
                .notNull(requiresAerobicConditions, "requiresAerobicConditions")
                .notNull(requiresBiologicalCatalyst, "requiresBiologicalCatalyst")
                .isTrue(!Boolean.TRUE.equals(requiresBiologicalCatalyst) || biologicalCatalyst != null,
                        "catalystNamedWhenRequired")
                .inRangeOrNull(minPh, BigDecimal.ZERO, PH_MAX, "minPh")
                .inRangeOrNull(maxPh, BigDecimal.ZERO, PH_MAX, "maxPh")
                .isTrue(minPh == null || maxPh == null || minPh.compareTo(maxPh) <= 0, "minPhNotAboveMaxPh");
    }

    /** True unless both temperatures are present, valid, and {@code lower} lies above {@code upper}. */
    private static boolean notAbove(@Nullable TemperatureFahrenheit lower, @Nullable TemperatureFahrenheit upper) {
        if (lower == null || upper == null || !lower.isValid() || !upper.isValid()) {
            return true;
        }
        return NamedValues.value(lower).compareTo(NamedValues.value(upper)) <= 0;
    }
}
