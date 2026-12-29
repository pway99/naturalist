package com.naturalist.chemistry.compound;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ValueObject;
import com.naturalist.measurements.TemperatureCelsius;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.function.Consumer;

/**
 * Safety thresholds and application constraints for a compound.
 * <p>
 * Not all compounds need a {@code SafetyProfile} — only those with meaningful
 * hazard. Gypsum, Epsom salt, insecticidal soap at label rates carry no
 * {@code SafetyProfile}. Formic acid, oxalic acid, and azadirachtin require one.
 * <p>
 * Owned inline by {@link CompoundClassification} as a nullable value object. There is no
 * independent repository — safety characteristics have no meaning outside the
 * compound they describe.
 */
public record SafetyProfile(
        HazardLevel hazardLevel,
        BigDecimal maxSafeConcentrationPpm,
        @Nullable TemperatureCelsius minApplicationTempC,
        @Nullable TemperatureCelsius maxApplicationTempC,
        Boolean requiresProtectiveEquipment,
        Boolean hazardousToBeesWhenWet,
        Boolean requiresEveningApplication,
        String applicationConstraints
) implements ValueObject {

    private static final Observer observer = Observer.forClass(SafetyProfile.class);

    public boolean isWithinTemperatureWindow(TemperatureCelsius temp) {
        observer.arguments("isWithinTemperatureWindow", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        boolean aboveMin = minApplicationTempC == null || !temp.isBelow(minApplicationTempC);
        boolean belowMax = maxApplicationTempC == null || !temp.isAbove(maxApplicationTempC);
        return aboveMin && belowMax;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(hazardLevel, "hazardLevel")
                .atLeast(maxSafeConcentrationPpm, BigDecimal.ZERO, "maxSafeConcentrationPpm")
                .namedValueOrNull(minApplicationTempC, "minApplicationTempC")
                .namedValueOrNull(maxApplicationTempC, "maxApplicationTempC")
                .isTrue(minTempNotAboveMax(), "minTempNotAboveMax")
                .notNull(requiresProtectiveEquipment, "requiresProtectiveEquipment")
                .notNull(hazardousToBeesWhenWet, "hazardousToBeesWhenWet")
                .notNull(requiresEveningApplication, "requiresEveningApplication")
                .notNull(applicationConstraints, "applicationConstraints");
    }

    /** True unless both window ends are present, valid, and the minimum lies above the maximum. */
    private boolean minTempNotAboveMax() {
        if (minApplicationTempC == null || maxApplicationTempC == null
                || !minApplicationTempC.isValid() || !maxApplicationTempC.isValid()) {
            return true;
        }
        return NamedValues.value(minApplicationTempC).compareTo(NamedValues.value(maxApplicationTempC)) <= 0;
    }

    public enum HazardLevel {
        NONE,      // gypsum, Epsom salt — completely safe
        LOW,       // neem oil, insecticidal soap — mild irritant
        MODERATE,  // oxalic acid — irritant, harmful if ingested
        HIGH,      // formic acid — corrosive, dangerous vapor
        EXTREME    // not currently in the catalog
    }
}
