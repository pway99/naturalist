package com.naturalist.measurements;

import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Each temperature converts to the other, and shows itself with its unit. */
class TemperatureTest {

    @Test
    void fahrenheit_convertsToCelsius_withOneDecimalPlace() {
        assertThat(TemperatureCelsius.from(fahrenheit("32"))).isEqualTo(celsius("0.0"));
        assertThat(TemperatureCelsius.from(fahrenheit("85"))).isEqualTo(celsius("29.4"));
        assertThat(TemperatureCelsius.from(fahrenheit("-40"))).isEqualTo(celsius("-40.0"));
    }

    @Test
    void celsius_convertsToWholeDegreesFahrenheit() {
        assertThat(TemperatureFahrenheit.from(celsius("0.0"))).isEqualTo(fahrenheit("32"));
        assertThat(TemperatureFahrenheit.from(celsius("29.4"))).isEqualTo(fahrenheit("85"));
        assertThat(TemperatureFahrenheit.from(celsius("-40.0"))).isEqualTo(fahrenheit("-40"));
    }

    @Test
    void everyWholeDegreeFahrenheit_readsBackUnchanged() {
        for (int degrees = -100; degrees <= 250; degrees++) {
            TemperatureFahrenheit fahrenheit = TemperatureFahrenheit.of(BigDecimal.valueOf(degrees));

            assertThat(TemperatureFahrenheit.from(TemperatureCelsius.from(fahrenheit))).isEqualTo(fahrenheit);
        }
    }

    @Test
    void withUnit_stripsTrailingZeros() {
        assertThat(celsius("29.4").withUnit()).isEqualTo("29.4 °C");
        assertThat(celsius("10.0").withUnit()).isEqualTo("10 °C");
        assertThat(celsius("0.0").withUnit()).isEqualTo("0 °C");
        assertThat(fahrenheit("100").withUnit()).isEqualTo("100 °F");
        assertThat(fahrenheit("85.0").withUnit()).isEqualTo("85 °F");
    }

    @Test
    void belowAbsoluteZero_isNotValid() {
        assertThat(celsius("-273.15").isValid()).isTrue();
        assertThat(celsius("-273.16").isValid()).isFalse();
        assertThat(fahrenheit("-459.67").isValid()).isTrue();
        assertThat(fahrenheit("-459.68").isValid()).isFalse();
    }

    @Test
    void nothingToConvert_isRefused() {
        assertThatThrownBy(() -> TemperatureCelsius.from(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("fahrenheit");
        assertThatThrownBy(() -> TemperatureFahrenheit.from(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("celsius");
    }

    private static TemperatureCelsius celsius(String degrees) {
        return TemperatureCelsius.of(new BigDecimal(degrees));
    }

    private static TemperatureFahrenheit fahrenheit(String degrees) {
        return TemperatureFahrenheit.of(new BigDecimal(degrees));
    }
}
