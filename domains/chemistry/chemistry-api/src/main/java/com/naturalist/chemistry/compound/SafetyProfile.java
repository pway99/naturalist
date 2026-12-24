package com.naturalist.chemistry.compound;

import com.naturalist.chemistry.TemperatureFahrenheit;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ValueObject;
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
        @Nullable TemperatureFahrenheit minApplicationTempF,
        @Nullable TemperatureFahrenheit maxApplicationTempF,
        Boolean requiresProtectiveEquipment,
        Boolean hazardousToBeesWhenWet,
        Boolean requiresEveningApplication,
        String applicationConstraints
) implements ValueObject {

    private static final Observer observer = Observer.forClass(SafetyProfile.class);

    public boolean isWithinTemperatureWindow(TemperatureFahrenheit temp) {
        observer.arguments("isWithinTemperatureWindow", i -> i
                .namedValue(temp, "temp"))
                .throwWhenInvalid();
        boolean aboveMin = minApplicationTempF == null || !temp.isBelow(minApplicationTempF);
        boolean belowMax = maxApplicationTempF == null || !temp.isAbove(maxApplicationTempF);
        return aboveMin && belowMax;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(hazardLevel, "hazardLevel")
                .atLeast(maxSafeConcentrationPpm, BigDecimal.ZERO, "maxSafeConcentrationPpm")
                .namedValueOrNull(minApplicationTempF, "minApplicationTempF")
                .namedValueOrNull(maxApplicationTempF, "maxApplicationTempF")
                .isTrue(minTempNotAboveMax(), "minTempNotAboveMax")
                .notNull(requiresProtectiveEquipment, "requiresProtectiveEquipment")
                .notNull(hazardousToBeesWhenWet, "hazardousToBeesWhenWet")
                .notNull(requiresEveningApplication, "requiresEveningApplication")
                .notNull(applicationConstraints, "applicationConstraints");
    }

    /** True unless both window ends are present, valid, and the minimum lies above the maximum. */
    private boolean minTempNotAboveMax() {
        if (minApplicationTempF == null || maxApplicationTempF == null
                || !minApplicationTempF.isValid() || !maxApplicationTempF.isValid()) {
            return true;
        }
        return NamedValues.value(minApplicationTempF).compareTo(NamedValues.value(maxApplicationTempF)) <= 0;
    }

    public enum HazardLevel {
        NONE,      // gypsum, Epsom salt — completely safe
        LOW,       // neem oil, insecticidal soap — mild irritant
        MODERATE,  // oxalic acid — irritant, harmful if ingested
        HIGH,      // formic acid — corrosive, dangerous vapor
        EXTREME    // not currently in the catalog
    }
}
