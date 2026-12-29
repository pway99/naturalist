package com.naturalist.measurements;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.NumericNamedValue;
import com.naturalist.observability.Observer;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A temperature in degrees Fahrenheit, for a port that reads or shows it. A temperature is recorded as
 * {@link TemperatureCelsius}.
 * <p>
 * Whole degrees, because a Celsius temperature with one decimal place says no more: 29.4 °C is 85 °F, not 84.9 °F.
 * Nothing is colder than absolute zero, -459.67 °F.
 * <p>
 * Scale: 0 decimal places. Rounding: {@link RoundingMode#HALF_UP}.
 */
public record TemperatureFahrenheit(BigDecimal value) implements NumericNamedValue {

    private static final Observer observer = Observer.forClass(TemperatureFahrenheit.class);

    private static final BigDecimal ABSOLUTE_ZERO = new BigDecimal("-459.67");
    private static final BigDecimal DEGREES_PER_CELSIUS = new BigDecimal("1.8");
    private static final BigDecimal FREEZING = new BigDecimal("32");

    public static TemperatureFahrenheit of(BigDecimal value) {
        return new TemperatureFahrenheit(value);
    }

    /** The same temperature in Fahrenheit, to the whole degree. */
    public static TemperatureFahrenheit from(TemperatureCelsius celsius) {
        observer.arguments("from", i -> i
                .namedValue(celsius, "celsius"))
                .throwWhenInvalid();
        return of(of(NamedValues.value(celsius).multiply(DEGREES_PER_CELSIUS).add(FREEZING)).normalized());
    }

    /** The temperature as a page shows it, without trailing zeros: {@code 85 °F}. */
    public String withUnit() {
        return normalized().stripTrailingZeros().toPlainString() + " °F";
    }

    @Override
    public int scale() {
        return 0;
    }

    @Override
    public RoundingMode roundingMode() {
        return RoundingMode.HALF_UP;
    }

    @Override
    public boolean isValid() {
        return value != null && value.compareTo(ABSOLUTE_ZERO) >= 0;
    }
}
