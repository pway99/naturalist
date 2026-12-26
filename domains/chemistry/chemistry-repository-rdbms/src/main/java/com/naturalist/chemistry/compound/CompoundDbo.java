package com.naturalist.chemistry.compound;

import com.naturalist.chemistry.TemperatureFahrenheit;
import com.naturalist.chemistry.compound.role.FunctionalRole;
import com.naturalist.chemistry.compound.structure.StructuralType;
import com.naturalist.chemistry.element.PeriodicElement;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of the fully-normalized {@link Compound} aggregate. The 1:1 owned value
 * objects — {@link CompoundClassification}'s scalars plus the four profiles — flatten onto columns
 * here; the multi-valued members become child tables ({@link CompoundFunctionalRoleDbo},
 * {@link CompoundConstituentElementDbo}, {@link CompoundPropertyDbo}). Because the whole
 * aggregate spans several tables, this DBO does not carry a bare {@code toEntity()}: the
 * adapter loads the child rows and passes them to {@link #toEntity(Set, Set, Map)}.
 *
 * <p>Fields are camelCase; MyBatis translates the snake_case columns across on read
 * ({@code common_name} -> {@code commonName}). The two {@code @Nullable} profiles
 * ({@code volatilization}, {@code safety}) map to nullable column groups — every column in
 * the group is null exactly when the profile is absent, so a single required field of each
 * group serves as its presence flag.
 */
@DboSchema(table = "compound", primaryKey = "id", unique = {"name", "common_name"}, entity = Compound.class)
final class CompoundDbo implements Dbo {
    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    // Durable FK target for compound_depiction, mirroring naturalist.id.
    String name;
    String commonName;
    boolean omriListed;
    boolean cdfaRegistered;

    // ── CompoundClassification scalars ─────────────────────────────────────────────────
    String formula;
    BigDecimal molecularWeight;           // nullable
    String phCharacter;
    String chemicalNature;
    String physicalForm;
    String structuralType;                // StructuralType "kind" discriminator

    // ── SolubilityProfile ────────────────────────────────────────────────────
    BigDecimal solubilityGramsPerLiterAt20c;
    String solubilityCategory;
    BigDecimal solubilityEcContributionFactor;
    String solubilityNotes;

    // ── BioavailabilityProfile ───────────────────────────────────────────────
    String bioavailabilityPrimaryPathway;
    BigDecimal bioavailabilityRelativeAbsorptionRate;
    Boolean bioavailabilityCuticular;
    Boolean bioavailabilityStomatal;
    Boolean bioavailabilityChelateEnhanced;
    String bioavailabilityMechanism;

    // ── VolatilizationProfile (nullable group) ───────────────────────────────
    BigDecimal volatilizationMinEffectiveTempF;
    BigDecimal volatilizationMaxSafeTempF;
    BigDecimal volatilizationOptimalTempF;
    BigDecimal volatilizationVaporPressureAt20c;
    String volatilizationEfficacyNotes;
    String volatilizationSafetyNotes;

    // ── SafetyProfile (nullable group) ───────────────────────────────────────
    String safetyHazardLevel;
    BigDecimal safetyMaxSafeConcentrationPpm;
    BigDecimal safetyMinApplicationTempF;   // nullable within the group
    BigDecimal safetyMaxApplicationTempF;   // nullable within the group
    Boolean safetyRequiresProtectiveEquipment;
    Boolean safetyHazardousToBeesWhenWet;
    Boolean safetyRequiresEveningApplication;
    String safetyApplicationConstraints;

    private static final Observer observer = Observer.forClass(CompoundDbo.class);

    static CompoundDbo from(Compound c) {
        observer.arguments("from", i -> i
                .namedEntity(c, "c"))
                .throwWhenInvalid();
        CompoundDbo d = new CompoundDbo();
        d.name = NamedValues.value(c.name());
        d.commonName = c.commonName();
        d.omriListed = c.omriListed();
        d.cdfaRegistered = c.cdfaRegistered();

        CompoundClassification classification = c.classification();
        d.formula = classification.formula();
        d.molecularWeight = classification.molecularWeight() == null ? null : NamedValues.value(classification.molecularWeight());
        d.phCharacter = classification.phCharacter().name();
        d.chemicalNature = classification.chemicalNature().name();
        d.physicalForm = classification.physicalForm().name();
        d.structuralType = classification.structuralType().kind();

        SolubilityProfile sol = c.solubility();
        d.solubilityGramsPerLiterAt20c = NamedValues.value(sol.gramsPerLiterAt20C());
        d.solubilityCategory = sol.category().name();
        d.solubilityEcContributionFactor = sol.ecContributionFactor();
        d.solubilityNotes = sol.notes();

        BioavailabilityProfile bio = c.bioavailability();
        d.bioavailabilityPrimaryPathway = bio.primaryPathway().name();
        d.bioavailabilityRelativeAbsorptionRate = bio.relativeAbsorptionRate();
        d.bioavailabilityCuticular = bio.cuticular();
        d.bioavailabilityStomatal = bio.stomatal();
        d.bioavailabilityChelateEnhanced = bio.isChelateEnhanced();
        d.bioavailabilityMechanism = bio.mechanism();

        VolatilizationProfile vol = c.volatilization();
        if (vol != null) {
            d.volatilizationMinEffectiveTempF = NamedValues.value(vol.minEffectiveTempF());
            d.volatilizationMaxSafeTempF = NamedValues.value(vol.maxSafeTempF());
            d.volatilizationOptimalTempF = NamedValues.value(vol.optimalTempF());
            d.volatilizationVaporPressureAt20c = vol.vaporPressureAt20C();
            d.volatilizationEfficacyNotes = vol.efficacyNotes();
            d.volatilizationSafetyNotes = vol.safetyNotes();
        }

        SafetyProfile safety = c.safety();
        if (safety != null) {
            d.safetyHazardLevel = safety.hazardLevel().name();
            d.safetyMaxSafeConcentrationPpm = safety.maxSafeConcentrationPpm();
            d.safetyMinApplicationTempF =
                    safety.minApplicationTempF() == null ? null : NamedValues.value(safety.minApplicationTempF());
            d.safetyMaxApplicationTempF =
                    safety.maxApplicationTempF() == null ? null : NamedValues.value(safety.maxApplicationTempF());
            d.safetyRequiresProtectiveEquipment = safety.requiresProtectiveEquipment();
            d.safetyHazardousToBeesWhenWet = safety.hazardousToBeesWhenWet();
            d.safetyRequiresEveningApplication = safety.requiresEveningApplication();
            d.safetyApplicationConstraints = safety.applicationConstraints();
        }

        return d;
    }

    /**
     * Reassembles the aggregate from this parent row plus its child-table members.
     * The adapter supplies the {@code functionalRoles}, {@code constituentElements}, and
     * {@code properties} it loaded from the child tables.
     */
    Compound toEntity(Set<FunctionalRole> functionalRoles,
                      Set<PeriodicElement> constituentElements,
                      Map<String, String> properties) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        Set<FunctionalRole> functionalRolesOrNone = methodObserver.arguments(i -> i
                .notNull(functionalRoles, "functionalRoles"))
                .observe(Level.WARN)
                .whenValid(() -> functionalRoles)
                .otherwise(Set::of);
        Set<PeriodicElement> constituentElementsOrNone = methodObserver.arguments(i -> i
                .notNull(constituentElements, "constituentElements"))
                .observe(Level.WARN)
                .whenValid(() -> constituentElements)
                .otherwise(Set::of);
        Map<String, String> propertiesOrNone = methodObserver.arguments(i -> i
                .notNull(properties, "properties"))
                .observe(Level.WARN)
                .whenValid(() -> properties)
                .otherwise(Map::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        CompoundClassification classification = new CompoundClassification(
                formula,
                molecularWeight == null ? null : MolecularWeight.of(molecularWeight),
                Enums.named(PhCharacter.class, phCharacter),
                Enums.named(ChemicalNature.class, chemicalNature),
                Enums.named(PhysicalForm.class, physicalForm),
                StructuralType.ofKind(structuralType),
                functionalRolesOrNone,
                constituentElementsOrNone);

        SolubilityProfile solubility = new SolubilityProfile(
                Solubility.of(solubilityGramsPerLiterAt20c),
                Enums.named(SolubilityProfile.SolubilityCategory.class, solubilityCategory),
                solubilityEcContributionFactor,
                solubilityNotes);

        BioavailabilityProfile bioavailability = new BioavailabilityProfile(
                Enums.named(BioavailabilityProfile.AbsorptionPathway.class, bioavailabilityPrimaryPathway),
                bioavailabilityRelativeAbsorptionRate,
                bioavailabilityCuticular,
                bioavailabilityStomatal,
                bioavailabilityChelateEnhanced,
                bioavailabilityMechanism);

        VolatilizationProfile volatilization = volatilizationMinEffectiveTempF == null ? null
                : new VolatilizationProfile(
                TemperatureFahrenheit.of(volatilizationMinEffectiveTempF),
                TemperatureFahrenheit.of(volatilizationMaxSafeTempF),
                TemperatureFahrenheit.of(volatilizationOptimalTempF),
                volatilizationVaporPressureAt20c,
                volatilizationEfficacyNotes,
                volatilizationSafetyNotes);

        SafetyProfile safety = safetyHazardLevel == null ? null
                : new SafetyProfile(
                Enums.named(SafetyProfile.HazardLevel.class, safetyHazardLevel),
                safetyMaxSafeConcentrationPpm,
                safetyMinApplicationTempF == null ? null : TemperatureFahrenheit.of(safetyMinApplicationTempF),
                safetyMaxApplicationTempF == null ? null : TemperatureFahrenheit.of(safetyMaxApplicationTempF),
                safetyRequiresProtectiveEquipment,
                safetyHazardousToBeesWhenWet,
                safetyRequiresEveningApplication,
                safetyApplicationConstraints);

        return new Compound(
                CompoundName.of(name),
                commonName,
                classification,
                solubility,
                bioavailability,
                volatilization,
                safety,
                omriListed,
                cdfaRegistered,
                propertiesOrNone);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, CompoundName.MAX_LENGTH, "name")
                .notBlank(commonName, "commonName")
                .maxLength(commonName, Compound.MAX_COMMON_NAME_LENGTH, "commonName")
                .notBlank(formula, "formula")
                .maxLength(formula, CompoundClassification.MAX_FORMULA_LENGTH, "formula")
                .notBlank(phCharacter, "phCharacter")
                .enumValue(phCharacter, PhCharacter.class, "phCharacter")
                .notBlank(chemicalNature, "chemicalNature")
                .enumValue(chemicalNature, ChemicalNature.class, "chemicalNature")
                .notBlank(physicalForm, "physicalForm")
                .enumValue(physicalForm, PhysicalForm.class, "physicalForm")
                .notBlank(structuralType, "structuralType")
                .isTrue(StructuralType.ofKind(structuralType) != null, "isStructuralKind")
                .notNull(solubilityGramsPerLiterAt20c, "solubilityGramsPerLiterAt20c")
                .notBlank(solubilityCategory, "solubilityCategory")
                .enumValue(solubilityCategory, SolubilityProfile.SolubilityCategory.class, "solubilityCategory")
                .notNull(solubilityEcContributionFactor, "solubilityEcContributionFactor")
                .notBlank(bioavailabilityPrimaryPathway, "bioavailabilityPrimaryPathway")
                .enumValue(bioavailabilityPrimaryPathway, BioavailabilityProfile.AbsorptionPathway.class,
                        "bioavailabilityPrimaryPathway")
                .notNull(bioavailabilityRelativeAbsorptionRate, "bioavailabilityRelativeAbsorptionRate")
                .notNull(bioavailabilityCuticular, "bioavailabilityCuticular")
                .notNull(bioavailabilityStomatal, "bioavailabilityStomatal")
                .notNull(bioavailabilityChelateEnhanced, "bioavailabilityChelateEnhanced")
                .notBlank(bioavailabilityMechanism, "bioavailabilityMechanism")
                .whenNotNull(safetyHazardLevel, s -> s
                        .enumValue(safetyHazardLevel, SafetyProfile.HazardLevel.class, "safetyHazardLevel"));
    }
}
