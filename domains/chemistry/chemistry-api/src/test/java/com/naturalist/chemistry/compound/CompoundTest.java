package com.naturalist.chemistry.compound;

import com.naturalist.RandomValue;
import com.naturalist.chemistry.TemperatureFahrenheit;
import com.naturalist.chemistry.compound.role.FunctionalRole;
import com.naturalist.chemistry.compound.structure.StructuralType;
import com.naturalist.chemistry.element.PeriodicElement;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CompoundTest {
    private static final Observer observer = Observer.forClass(CompoundTest.class);

    @Test
    void compoundIsValid() {
        MethodObserver methodObserver = observer.forMethod("compoundIsValid");
        Compound c = validCompound();

        InvariantObservation result = methodObserver.observable(c, "c");

        assertThat(result.violations())
                .isEmpty();
    }

    @Test
    void compoundIsNotValid() {
        MethodObserver methodObserver = observer.forMethod("compoundIsNotValid");
        Compound c = new Compound(null, null, null, null, null, null, null, false, false, null);

        InvariantObservation observation = methodObserver.namedEntity(c, "c");

        assertThat(observation.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".c.bioavailability",
                        ".c.commonName",
                        ".c.name",
                        ".c.properties",
                        ".c.classification",
                        ".c.solubility");
    }

    @Test
    void isFumigantTrueWhenVolatilizationPresent() {
        Compound c = validCompound();
        Compound fumigant = new Compound(
                c.name(), c.commonName(), c.classification(), c.solubility(), c.bioavailability(),
                volatilizationProfile(), c.safety(), c.omriListed(), c.cdfaRegistered(), c.properties());

        assertThat(fumigant.isFumigant()).isTrue();
    }

    @Test
    void isFumigantFalseWhenVolatilizationAbsent() {
        assertThat(validCompound().isFumigant()).isFalse();
    }

    @Test
    void isHazardousTrueWhenSafetyPresent() {
        Compound hazardous = validCompound().withSafety(safetyProfile());

        assertThat(hazardous.isHazardous()).isTrue();
    }

    @Test
    void isHazardousFalseWhenSafetyAbsent() {
        assertThat(validCompound().isHazardous()).isFalse();
    }

    @Test
    void isChelatedDelegatesToBioavailability() {
        assertThat(compoundWithBioavailability(bioavailability(true)).isChelated()).isTrue();
        assertThat(compoundWithBioavailability(bioavailability(false)).isChelated()).isFalse();
    }

    @Test
    void playsRoleReturnsTrueForPresentRoleAndFalseForAbsent() {
        Compound c = compoundWithRoles(Set.of(new FunctionalRole.Fumigant(), new FunctionalRole.Acaricide()));

        assertThat(c.playsRole(new FunctionalRole.Fumigant())).isTrue();
        assertThat(c.playsRole(new FunctionalRole.Acaricide())).isTrue();
        assertThat(c.playsRole(new FunctionalRole.Chelator())).isFalse();
    }

    static Compound validCompound() {
        return new Compound(
                CompoundName.of(RandomValue.string()),
                RandomValue.string(),
                new CompoundClassification(
                        RandomValue.string(),
                        null,
                        PhCharacter.STRONGLY_ACIDIC,
                        ChemicalNature.ORGANIC,
                        PhysicalForm.COMPLEX,
                        new StructuralType.OtherOrganic(),
                        Set.of(new FunctionalRole.Chelator()),
                        Set.of(PeriodicElement.P, PeriodicElement.Be)),
                new SolubilityProfile(Solubility.of(RandomValue.bigDecimal()),
                        SolubilityProfile.SolubilityCategory.INSOLUBLE,
                        RandomValue.bigDecimal(),
                        RandomValue.string()),
                bioavailability(true),
                null,
                null,
                false,
                false,
                Map.of()
        );
    }

    private static Compound compoundWithBioavailability(BioavailabilityProfile bioavailability) {
        Compound c = validCompound();
        return new Compound(c.name(), c.commonName(), c.classification(), c.solubility(),
                bioavailability, c.volatilization(), c.safety(),
                c.omriListed(), c.cdfaRegistered(), c.properties());
    }

    private static Compound compoundWithRoles(Set<FunctionalRole> roles) {
        Compound c = validCompound();
        CompoundClassification classification = c.classification();
        CompoundClassification updated = new CompoundClassification(
                classification.formula(), classification.molecularWeight(), classification.phCharacter(),
                classification.chemicalNature(), classification.physicalForm(), classification.structuralType(),
                roles, classification.constituentElements());
        return new Compound(c.name(), c.commonName(), updated, c.solubility(),
                c.bioavailability(), c.volatilization(), c.safety(),
                c.omriListed(), c.cdfaRegistered(), c.properties());
    }

    private static BioavailabilityProfile bioavailability(boolean chelateEnhanced) {
        return new BioavailabilityProfile(BioavailabilityProfile.AbsorptionPathway.FOLIAR_BOTH,
                RandomValue.bigDecimal(),
                true, true, chelateEnhanced, RandomValue.string());
    }

    private static VolatilizationProfile volatilizationProfile() {
        return new VolatilizationProfile(
                TemperatureFahrenheit.of(BigDecimal.valueOf(50)),
                TemperatureFahrenheit.of(BigDecimal.valueOf(85)),
                TemperatureFahrenheit.of(BigDecimal.valueOf(65)),
                RandomValue.bigDecimal(),
                RandomValue.string(),
                RandomValue.string());
    }

    private static SafetyProfile safetyProfile() {
        return new SafetyProfile(
                SafetyProfile.HazardLevel.MODERATE,
                RandomValue.bigDecimal(),
                null,
                null,
                false,
                false,
                false,
                RandomValue.string());
    }
}
