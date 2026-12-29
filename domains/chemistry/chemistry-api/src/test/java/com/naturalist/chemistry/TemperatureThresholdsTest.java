package com.naturalist.chemistry;

import com.naturalist.chemistry.compound.SafetyProfile;
import com.naturalist.chemistry.compound.VolatilizationProfile;
import com.naturalist.chemistry.compound.VolatilizationProfile.TemperatureAssessment;
import com.naturalist.chemistry.reaction.ReactionConditions;
import com.naturalist.measurements.TemperatureCelsius;
import com.naturalist.measurements.TemperatureFahrenheit;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The thresholds were set in whole degrees Fahrenheit and are recorded in Celsius to one decimal place. At every whole
 * degree Fahrenheit the answer is the one the Fahrenheit numbers give.
 */
class TemperatureThresholdsTest {

    /** The minimum, optimal and maximum of every catalogued compound that volatilizes and every range of a reaction. */
    @ParameterizedTest
    @CsvSource({"50,65,85", "32,65,105", "59,80,105", "50,70,85", "50,75,105", "55,80,105", "50,86,105", "59,65,85"})
    void everyWholeDegree_answersAsInFahrenheit(int min, int optimal, int max) {
        VolatilizationProfile volatilization = new VolatilizationProfile(celsius(min), celsius(max), celsius(optimal),
                BigDecimal.ONE, "efficacy", "safety");
        SafetyProfile safety = new SafetyProfile(SafetyProfile.HazardLevel.HIGH, BigDecimal.ONE, celsius(min),
                celsius(max), true, false, false, "constraints");
        ReactionConditions reaction = new ReactionConditions(celsius(min), celsius(max), celsius(optimal), false, false,
                false, null, null, null);

        for (int f = 0; f <= 130; f++) {
            boolean inRange = f >= min && f <= max;
            assertThat(volatilization.assess(celsius(f))).as("assess at %d°F", f)
                    .isEqualTo(assessment(f, min, optimal, max));
            assertThat(volatilization.isOptimalAt(celsius(f))).as("optimal at %d°F", f)
                    .isEqualTo(Math.abs(f - optimal) <= 10);
            assertThat(volatilization.isEffectiveAt(celsius(f))).as("effective at %d°F", f).isEqualTo(inRange);
            assertThat(safety.isWithinTemperatureWindow(celsius(f))).as("safe at %d°F", f).isEqualTo(inRange);
            assertThat(reaction.isActiveAt(celsius(f))).as("active at %d°F", f).isEqualTo(inRange);
            assertThat(reaction.relativeRateAt(celsius(f)).doubleValue()).as("rate at %d°F", f)
                    .isCloseTo(rate(f, min, optimal, max), within(0.02));
        }
    }

    private static TemperatureAssessment assessment(int f, int min, int optimal, int max) {
        if (f < min) {
            return TemperatureAssessment.TOO_COLD_INEFFECTIVE;
        }
        if (f > max) {
            return TemperatureAssessment.TOO_HOT_DANGEROUS;
        }
        return Math.abs(f - optimal) <= 10 ? TemperatureAssessment.OPTIMAL : TemperatureAssessment.ACCEPTABLE;
    }

    private static double rate(int f, int min, int optimal, int max) {
        if (f < min || f > max) {
            return 0;
        }
        return f <= optimal ? (double) (f - min) / (optimal - min) : (double) (max - f) / (max - optimal);
    }

    private static TemperatureCelsius celsius(int fahrenheit) {
        return TemperatureCelsius.from(TemperatureFahrenheit.of(BigDecimal.valueOf(fahrenheit)));
    }
}
