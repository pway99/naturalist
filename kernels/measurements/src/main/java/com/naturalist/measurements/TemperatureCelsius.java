package com.naturalist.measurements;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.NumericNamedValue;
import com.naturalist.observability.Observer;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A temperature in degrees Celsius, the unit every temperature is recorded in. A port that reads or shows
 * Fahrenheit converts there, with {@link TemperatureFahrenheit}.
 * <p>
 * Scale of 1 reflects sensor precision. Nothing is colder than absolute zero, -273.15 °C.
 * <p>
 * Scale: 1 decimal place. Rounding: {@link RoundingMode#HALF_UP}.
 */
public record TemperatureCelsius(BigDecimal value) implements NumericNamedValue {

    private static final Observer observer = Observer.forClass(TemperatureCelsius.class);

    private static final BigDecimal ABSOLUTE_ZERO = new BigDecimal("-273.15");
    private static final BigDecimal FREEZING_FAHRENHEIT = new BigDecimal("32");
    private static final int SCALE = 1;

    public static TemperatureCelsius of(BigDecimal value) {
        return new TemperatureCelsius(value);
    }

    /** The same temperature in Celsius, to one decimal place. */
    public static TemperatureCelsius from(TemperatureFahrenheit fahrenheit) {
        observer.arguments("from", i -> i
                .namedValue(fahrenheit, "fahrenheit"))
                .throwWhenInvalid();
        return of(NamedValues.value(fahrenheit).subtract(FREEZING_FAHRENHEIT).multiply(BigDecimal.valueOf(5))
                .divide(BigDecimal.valueOf(9), SCALE, RoundingMode.HALF_UP));
    }

    /** The temperature as a page shows it, without trailing zeros: {@code 29.4 °C}. */
    public String withUnit() {
        return normalized().stripTrailingZeros().toPlainString() + " °C";
    }

    @Override
    public int scale() {
        return SCALE;
    }

    @Override
    public RoundingMode roundingMode() {
        return RoundingMode.HALF_UP;
    }

    @Override
    public boolean isValid() {
        return value != null && value.compareTo(ABSOLUTE_ZERO) >= 0;
    }

    /** Whether this temperature is strictly below {@code other}. */
    public boolean isBelow(TemperatureCelsius other) {
        observer.arguments("isBelow", i -> i
                .namedValue(other, "other"))
                .throwWhenInvalid();
        return value.compareTo(other.value) < 0;
    }

    /** Whether this temperature is strictly above {@code other}. */
    public boolean isAbove(TemperatureCelsius other) {
        observer.arguments("isAbove", i -> i
                .namedValue(other, "other"))
                .throwWhenInvalid();
        return value.compareTo(other.value) > 0;
    }

    /** Whether this temperature is within {@code delta} Celsius degrees of {@code other}. */
    public boolean isWithin(BigDecimal delta, TemperatureCelsius other) {
        observer.arguments("isWithin", i -> i
                .atLeast(delta, BigDecimal.ZERO, "delta")
                .namedValue(other, "other"))
                .throwWhenInvalid();
        return value.subtract(other.value).abs().compareTo(delta) <= 0;
    }
}
