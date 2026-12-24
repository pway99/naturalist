package com.naturalist.chemistry.compound;

import com.naturalist.chemistry.TemperatureFahrenheit;
import com.naturalist.chemistry.compound.role.FunctionalRole;
import com.naturalist.chemistry.compound.structure.StructuralType;
import com.naturalist.ddd.AggregateRoot;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.UniqueValue;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * A chemical compound — the aggregate root for compound data.
 * <p>
 * {@code Compound} carries stable slug identity via {@link CompoundName} and is the
 * consistency boundary. It owns {@link CompoundClassification} (chemical classification), all
 * profile value objects, and {@code properties}.
 * <p>
 * {@link CompoundClassification} groups the physical-chemical classification fields.
 * Profiles ({@link SolubilityProfile}, {@link BioavailabilityProfile}, etc.) and
 * {@code properties} have no independent lifecycle — they exist only as attributes of
 * their parent compound.
 * <p>
 * {@code Compound} instances are assembled from {@code compounds.json} at startup.
 * The Java model is agnostic to specific compounds — the catalog is data, not code.
 * Domain modules reference compounds by {@link CompoundName} slug.
 */
@AggregateRoot
public record Compound(
        CompoundName name,
        @UniqueValue String commonName,
        CompoundClassification classification,
        SolubilityProfile solubility,
        BioavailabilityProfile bioavailability,
        @Nullable VolatilizationProfile volatilization,
        @Nullable SafetyProfile safety,
        boolean omriListed,      // a missing catalog value reads as false (chemistry CLAUDE.md)
        boolean cdfaRegistered,  // a missing catalog value reads as false (chemistry CLAUDE.md)
        Map<String, String> properties
) implements NamedEntity<CompoundName> {

    /** The longest common name the store holds (the {@code compound.common_name} column). */
    public static final Integer MAX_COMMON_NAME_LENGTH = 128;

    /** The longest property key the store holds (the {@code compound_property.property_key} column). */
    public static final Integer MAX_PROPERTY_KEY_LENGTH = 64;

    private static final Observer observer = Observer.forClass(Compound.class);

    public Compound withSafety(@Nullable SafetyProfile safety) {
        return new Compound(name, commonName, classification, solubility, bioavailability,
                volatilization, safety, omriListed, cdfaRegistered, properties);
    }

    // ── Chemical classification delegations ──────────────────────────────────

    public String formula() {
        return classification.formula();
    }

    public @Nullable MolecularWeight molecularWeight() {
        return classification.molecularWeight();
    }

    public PhCharacter phCharacter() {
        return classification.phCharacter();
    }

    public boolean isPHNeutral() {
        return classification.isPHNeutral();
    }

    public boolean isAcidic() {
        return classification.isAcidic();
    }

    public StructuralType structuralType() {
        return classification.structuralType();
    }

    /**
     * The {@link CompoundCategory} bucket this compound rolls up into along the
     * structural-classification axis. Delegates to the structural type itself —
     * each {@link StructuralType} permit decides its own category answer.
     * <p>
     * Consumers expecting to dispatch over more than a handful of cases should
     * {@code switch} on this value. The boolean predicates below
     * ({@link #isAlkaloid()} etc.) are sugar for the common single-bucket and
     * family-rollup cases.
     */
    public CompoundCategory category() {
        return classification.structuralType().category();
    }

    // ── Structural-family predicates ─────────────────────────────────────────
    //
    // One-liner rollups over CompoundCategory. Family predicates that span
    // more than one category (isPhenolic, isGlycoside) keep the rollup logic
    // co-located with the predicate so a consumer never has to know which
    // categories make up "the phenolic family" or "the glycoside family".

    /**
     * Whether this compound is in the alkaloid structural family.
     */
    public boolean isAlkaloid() {
        return category() == CompoundCategory.ALKALOID;
    }

    /**
     * Whether this compound is in the terpenoid (isoprenoid) structural family.
     */
    public boolean isTerpenoid() {
        return category() == CompoundCategory.TERPENOID;
    }

    /**
     * Whether this compound is in the phenolic family — covers simple phenolics,
     * flavonoids (including anthocyanins), and tannins.
     */
    public boolean isPhenolic() {
        CompoundCategory c = category();
        return c == CompoundCategory.PHENOLIC
                || c == CompoundCategory.FLAVONOID
                || c == CompoundCategory.TANNIN;
    }

    /**
     * Whether this compound is a glycoside (sugar-linked) — covers the generic
     * GLYCOSIDE bucket and saponins (which are glycosylated triterpenes/steroids).
     */
    public boolean isGlycoside() {
        CompoundCategory c = category();
        return c == CompoundCategory.GLYCOSIDE || c == CompoundCategory.SAPONIN;
    }

    /**
     * Whether this compound is a glucosinolate (sulfur-containing brassica metabolite).
     */
    public boolean isGlucosinolate() {
        return category() == CompoundCategory.GLUCOSINOLATE;
    }

    // ── Profile accessors ────────────────────────────────────────────────────

    public Optional<VolatilizationProfile> volatilizationOptional() {
        return Optional.ofNullable(volatilization);
    }

    public Optional<SafetyProfile> safetyOptional() {
        return Optional.ofNullable(safety);
    }

    // ── Properties ───────────────────────────────────────────────────────────

    public Optional<String> property(String key) {
        observer.arguments("property", i -> i
                .notBlank(key, "key"))
                .throwWhenInvalid();
        return Optional.ofNullable(properties.get(key));
    }

    // ── Behavioral queries — agnostic to specific compound ───────────────────

    public boolean isHighlySoluble() {
        return solubility.isHighlySoluble();
    }

    /**
     * EC contribution per gram dissolved in one liter.
     * All soluble salts increase EC. Computed from molecular weight
     * and ion count — agnostic to specific compound.
     */
    public BigDecimal ecContributionPerGramPerLiter() {
        return solubility.ecContributionFactor();
    }

    public boolean isSafe() {
        return safety == null || safety.hazardLevel() == SafetyProfile.HazardLevel.NONE;
    }

    public boolean isVolatile() {
        return volatilization != null;
    }

    public boolean isFumigant() {
        return volatilization != null;
    }

    public boolean isHazardous() {
        return safety != null;
    }

    public boolean isChelated() {
        // reads one part of bioavailability: refuse only what would break here; its full rules are in invariants()
        MethodObserver methodObserver = observer.forMethod("isChelated");
        methodObserver.state(s -> s
                .notNull(bioavailability, "bioavailability"))
                .throwWhenInvalid();
        methodObserver.state(s -> s
                .notNull(bioavailability, BioavailabilityProfile::isChelateEnhanced, "isChelateEnhanced"))
                .throwWhenInvalid();
        return bioavailability.isChelateEnhanced();
    }

    public boolean playsRole(FunctionalRole role) {
        observer.arguments("playsRole", i -> i
                .valueObject(role, "role"))
                .throwWhenInvalid();
        return classification.functionalRoles().contains(role);
    }

    /**
     * Is this compound safe to apply at the given temperature?
     * Delegates to SafetyProfile if present.
     * If no safety profile defined, compound is considered safe.
     */
    public boolean isSafeAtTemperature(TemperatureFahrenheit temperature) {
        observer.arguments("isSafeAtTemperature", i -> i
                .namedValue(temperature, "temperature"))
                .throwWhenInvalid();
        return safety == null || safety.isWithinTemperatureWindow(temperature);
    }

    /**
     * Is this compound effective at the given temperature?
     * Relevant for fumigants (thymol, formic acid).
     * Non-fumigants are always effective (temperature-independent).
     */
    public boolean isEffectiveAtTemperature(TemperatureFahrenheit temperature) {
        observer.arguments("isEffectiveAtTemperature", i -> i
                .namedValue(temperature, "temperature"))
                .throwWhenInvalid();
        if (volatilization == null) return true;
        return volatilization.isEffectiveAt(temperature);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .notBlank(commonName, "commonName")
                .maxLength(commonName, MAX_COMMON_NAME_LENGTH, "commonName")
                .valueObject(classification, "classification")
                .valueObject(solubility, "solubility")
                .valueObject(bioavailability, "bioavailability")
                .valueObjectOrNull(volatilization, "volatilization")
                .valueObjectOrNull(safety, "safety")
                .notNull(properties, "properties")
                .isTrue(propertyKeysWithinMaxLength(), "propertyKeysWithinMaxLength");
    }

    /** Every property key fits {@link #MAX_PROPERTY_KEY_LENGTH}; a missing map fails in {@code notNull} instead. */
    private boolean propertyKeysWithinMaxLength() {
        return properties == null
                || properties.keySet().stream().allMatch(key -> key == null || key.length() <= MAX_PROPERTY_KEY_LENGTH);
    }
}
