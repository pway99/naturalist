package com.naturalist.chemistry.reaction;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ValueObject;
import com.naturalist.measurements.TemperatureCelsius;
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
 * accelerates above 25 °C, requires moist aerobic soil
 * - Gypsum dissolution: moisture required, temperature-moderate effect,
 * no biological catalyst needed
 * - Formic acid fumigation: temperature-driven vapor pressure,
 * dangerous above 29.4 °C
 */
public record ReactionConditions(
        @Nullable TemperatureCelsius minTempC,
        @Nullable TemperatureCelsius maxTempC,
        @Nullable TemperatureCelsius optimalTempC,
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
        return minTempC != null || maxTempC != null || optimalTempC != null;
    }

    /**
     * Is the reaction likely occurring at the given temperature?
     * Returns false if temperature is outside the defined range.
     */
    public boolean isActiveAt(TemperatureCelsius temp) {
        observer.arguments("isActiveAt", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        if (minTempC != null && temp.isBelow(minTempC)) return false;
        if (maxTempC != null && temp.isAbove(maxTempC)) return false;
        return true;
    }

    /**
     * Relative reaction rate at the given temperature.
     * {@code BigDecimal.ZERO} = not occurring. {@code BigDecimal.ONE} = optimal rate.
     * Linear approximation between min, optimal, and max.
     */
    public BigDecimal relativeRateAt(TemperatureCelsius temp) {
        observer.arguments("relativeRateAt", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        if (!isActiveAt(temp)) return BigDecimal.ZERO;
        if (optimalTempC == null) return BigDecimal.ONE;
        BigDecimal t = NamedValues.value(temp);
        BigDecimal opt = NamedValues.value(optimalTempC);
        int cmp = t.compareTo(opt);
        if (cmp == 0) return BigDecimal.ONE;
        if (cmp < 0 && minTempC != null) {
            BigDecimal numerator = t.subtract(NamedValues.value(minTempC));
            BigDecimal denominator = opt.subtract(NamedValues.value(minTempC));
            return numerator.divide(denominator, RATE_PRECISION);
        }
        if (cmp > 0 && maxTempC != null) {
            BigDecimal numerator = NamedValues.value(maxTempC).subtract(t);
            BigDecimal denominator = NamedValues.value(maxTempC).subtract(opt);
            return numerator.divide(denominator, RATE_PRECISION);
        }
        return new BigDecimal("0.5");
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValueOrNull(minTempC, "minTempC")
                .namedValueOrNull(maxTempC, "maxTempC")
                .namedValueOrNull(optimalTempC, "optimalTempC")
                .isTrue(notAbove(minTempC, optimalTempC), "minNotAboveOptimal")
                .isTrue(notAbove(optimalTempC, maxTempC), "optimalNotAboveMax")
                .isTrue(notAbove(minTempC, maxTempC), "minNotAboveMax")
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
    private static boolean notAbove(@Nullable TemperatureCelsius lower, @Nullable TemperatureCelsius upper) {
        if (lower == null || upper == null || !lower.isValid() || !upper.isValid()) {
            return true;
        }
        return NamedValues.value(lower).compareTo(NamedValues.value(upper)) <= 0;
    }
}
