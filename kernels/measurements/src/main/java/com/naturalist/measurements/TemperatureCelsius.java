package com.naturalist.measurements;

import com.naturalist.ddd.NumericNamedValue;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A temperature in degrees Celsius, the unit every temperature is recorded in. A port that reads or shows
 * Fahrenheit converts there.
 * <p>
 * Scale of 1 reflects sensor precision. Nothing is colder than absolute zero, -273.15 °C.
 * <p>
 * Scale: 1 decimal place. Rounding: {@link RoundingMode#HALF_UP}.
 */
public record TemperatureCelsius(BigDecimal value) implements NumericNamedValue {

    private static final BigDecimal ABSOLUTE_ZERO = new BigDecimal("-273.15");

    public static TemperatureCelsius of(BigDecimal value) {
        return new TemperatureCelsius(value);
    }

    @Override
    public int scale() {
        return 1;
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
