package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.AggregateRoot;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ValueObject;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.habitat.HabitatProfile;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.jspecify.annotations.Nullable;


import java.util.List;
import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import static com.naturalist.observability.Rules.only;

/**
 * A catalogued insect species (class Insecta) observed or documented in the garden.
 * <p>
 * Each species carries a typed upward FK to its parent {@link InsectGenusInfo},
 * its own species epithet (e.g. {@code "philenor"}), and a four-level {@link Description}
 * embodying Durrell's principle — the same ecological truth rendered at preschool,
 * elementary, secondary, and university resolution. Family and order are reached by
 * resolving the parent genus's family FK.
 * <p>
 * Functional ecology — which {@link FunctionalGuild} roles the species fills and
 * whether it is a beneficial in the garden-management sense — is held in
 * {@link InsectFunctionalRole}, not on this record. The role record attaches to the
 * species (or genus / family for under-identified organisms) via a separate cross-rank
 * entity, queried by {@code insectQuery.functionalRoles().getByParentName(species.name())}.
 * See PL-11 for the migration rationale.
 * <p>
 * {@code sightingNotes} captures field observations specific to the garden —
 * dates of first observation, confirmed breeding, microhabitat, or management
 * implications (e.g. "eggs confirmed on Pipevine April 2026 — never treat Pipevine").
 * <p>
 * {@code habitatProfile} carries the structured habitat classification from
 * {@code kernels/habitat}: the zones the species occupies, its moisture and light
 * regime preferences, and the vertical layers it operates in. This is the cross-domain
 * vocabulary — the same type plants, arachnids, and other organisms will carry when
 * the catalog grows. {@code habitatRequirements} is the complementary insect-specific
 * narrative: nectar sources, shelter substrate, prey density, and phototactic behaviour
 * expressed as ecological field notes rather than structured classification.
 * <p>
 * Per-stage data (egg, larva / nymph, pupa, adult) lives on the
 * {@link com.naturalist.insects.lifestage.LifeStage} records keyed by
 * {@code (name, stageKind)} and is queried via
 * {@link com.naturalist.insects.lifestage.InsectLifeStageQuery}. Each stage carries its
 * own composite-slug identity ({@code {species-slug}-{stage-kind-slug}}) and is
 * catalogued incrementally per species. Cross-stage invariants (e.g. chemistry-story
 * coherence across larva / pupa / adult) are enforced on the species aggregate rather
 * than on any single stage.
 * <p>
 * All nullable fields — {@link #chemicalDefense}, {@link #voltinism},
 * {@link #habitatProfile}, {@link #habitatRequirements},
 * {@link #gardenConnections}, {@link #beneficialProfile}, and
 * {@link #ecologicalSignificance} — are populated incrementally as the catalog
 * matures. {@code beneficialProfile} is additionally constrained by intent: it should
 * only be populated when the species's {@link InsectFunctionalRole#beneficial()} flag
 * is {@code true}. {@code chemicalDefense} is
 * populated only for species that sequester, synthesise, or otherwise deploy defensive
 * chemistry — <i>Battus philenor</i> (aristolochic acids from <i>Aristolochia
 * californica</i>), monarchs, pierids, and other aposematic taxa. Non-defended species
 * carry {@code null}. {@code voltinism} is populated when the species' number of
 * generations per year in the garden is known — including the deliberately
 * {@link Voltinism.VoltinismPattern#INDETERMINATE} case for species whose voltinism
 * varies within a site due to split diapause strategies.
 * <p>
 * The species's value-object graph — {@link ChemicalDefense}, {@link Voltinism},
 * {@link HabitatRequirements}, {@link GardenConnections}, {@link BeneficialProfile},
 * {@link EcologicalSignificance} — is nested here. Each value object is exclusively
 * owned by {@code InsectSpeciesInfo}; nesting expresses that ownership structurally and
 * collapses the consumer's import surface to this single type.
 * {@link LifeStageKind} — the shared vocabulary in
 * {@link com.naturalist.insects.lifestage} — is used by {@link ChemicalDefense} to
 * name one or more stages of the life cycle.
 */
@AggregateRoot
public record InsectSpeciesInfo(
        InsectSpeciesName name,
        InsectGenusName genusName,
        TaxonomicSpecies epithet,
        Description description,
        Set<CommonName> commonNames,
        @Nullable String sightingNotes,
        @Nullable CladeName placedIn,
        @Nullable ChemicalDefense chemicalDefense,
        @Nullable Voltinism voltinism,
        @Nullable HabitatProfile habitatProfile,
        @Nullable HabitatRequirements habitatRequirements,
        @Nullable GardenConnections gardenConnections,
        @Nullable BeneficialProfile beneficialProfile,
        @Nullable EcologicalSignificance ecologicalSignificance,
        @Nullable EolPageId eolPage
) implements NamedEntity<InsectSpeciesName> {

    private static final Observer observer = Observer.forClass(InsectSpeciesInfo.class);

    public InsectSpeciesInfo withDescription(Description value) {
        return new InsectSpeciesInfo(
                name, genusName, epithet, value, commonNames,
                sightingNotes,
                placedIn,
                chemicalDefense, voltinism, habitatProfile, habitatRequirements,
                gardenConnections, beneficialProfile, ecologicalSignificance, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public InsectSpeciesInfo withEolPage(@Nullable EolPageId value) {
        return new InsectSpeciesInfo(
                name, genusName, epithet, description, commonNames,
                sightingNotes,
                placedIn,
                chemicalDefense, voltinism, habitatProfile, habitatRequirements,
                gardenConnections, beneficialProfile, ecologicalSignificance, value);
    }

    public InsectSpeciesInfo withPlacedIn(@Nullable CladeName value) {
        return new InsectSpeciesInfo(
                name, genusName, epithet, description, commonNames,
                sightingNotes,
                value,
                chemicalDefense, voltinism, habitatProfile, habitatRequirements,
                gardenConnections, beneficialProfile, ecologicalSignificance, eolPage);
    }

    /** True iff this species's genus FK equals the given genus name. */
    public boolean belongsToGenus(InsectGenusName genusName) {
        return Objects.equals(this.genusName, genusName);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValueOrNull(eolPage, "eolPage")
                .entityNameOrNull(placedIn, "placedIn")
                .entityName(genusName, "genusName")
                .namedValue(epithet, "epithet")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames")
                .valueObjectOrNull(chemicalDefense, "chemicalDefense")
                .valueObjectOrNull(voltinism, "voltinism")
                .valueObjectOrNull(habitatProfile, "habitatProfile")
                .valueObjectOrNull(habitatRequirements, "habitatRequirements")
                .valueObjectOrNull(gardenConnections, "gardenConnections")
                .valueObjectOrNull(beneficialProfile, "beneficialProfile")
                .valueObjectOrNull(ecologicalSignificance, "ecologicalSignificance")
                .isTrue(nameIsGenusAndEpithet(), "nameIsGenusAndEpithet");
    }

    /**
     * Whether {@code name} is the genus slug, a dash, and the slug of the epithet ({@code "agraulis-vanillae"}),
     * the epithet slugged as {@code TaxonomicSlugs} slugs it: lowercased, each run of whitespace or underscores one
     * dash. True when any part is null, which their own checks count.
     */
    private boolean nameIsGenusAndEpithet() {
        if (name == null || genusName == null || NamedValues.value(genusName) == null || epithet == null
                || NamedValues.value(epithet) == null) {
            return true;
        }
        String epithetSlug = NamedValues.value(epithet).toLowerCase(Locale.ROOT).replaceAll("[\\s_]+", "-");
        return NamedValues.value(name).equals(NamedValues.value(genusName) + "-" + epithetSlug);
    }

    /**
     * Chemical defence as a species-level ecological trait — the mechanism by which
     * a species deters or incapacitates vertebrate or invertebrate predators through
     * sequestered, synthesised, or symbiont-derived chemistry, and the stages of the
     * life cycle over which that protection is expressed.
     * <p>
     * Populated only for defended species. Non-defended species carry a {@code null}
     * {@link InsectSpeciesInfo#chemicalDefense()}; an empty or default {@code ChemicalDefense}
     * is not a legal alternative encoding.
     * <p>
     * <b>Fields:</b>
     * <ul>
     *   <li>{@code mechanism} — the defence strategy in ecological vocabulary:
     *       sequestration from host plant, de novo synthesis, symbiont production,
     *       reflex bleeding, defensive secretion, stinging apparatus. Required.</li>
     *   <li>{@code sourceCompounds} — the chemical class or named compounds involved
     *       (e.g. aristolochic acids, cardenolides, cyanogenic glycosides, iridoid
     *       glycosides, alkaloids). Nullable when the chemistry is undocumented.</li>
     *   <li>{@code aposematicSignal} — the warning signal coupled to the defence:
     *       bright coloration, patterning, stridulation, odour release. Nullable
     *       for cryptically defended species (e.g. some stinging Hymenoptera
     *       whose adults are not strongly aposematic).</li>
     *   <li>{@code protectedStages} — the subset of {@link LifeStageKind} values
     *       over which the defence is active. <i>Battus philenor</i> protects all
     *       four stages: aristolochic acids are sequestered by the larva, retained
     *       through pupation, carried by the adult, and passed maternally to the
     *       conspicuous brick-red egg clusters. An empty set is invalid — a species
     *       with no protected stage should carry {@code null} at the parent field.
     *       This field is redundant with each stage's own
     *       {@link com.naturalist.insects.lifestage.StageChemistryRole} and is a
     *       candidate for removal once every stage carrying a chemistry role is
     *       populated in the catalog.</li>
     * </ul>
     */
    public record ChemicalDefense(
            String mechanism,
            @Nullable String sourceCompounds,
            @Nullable String aposematicSignal,
            Set<LifeStageKind> protectedStages
    ) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(mechanism, "mechanism")
                    .notEmpty(protectedStages, "protectedStages")
                    .noNullElements(protectedStages, "protectedStagesRecognised");
        }
    }

    /**
     * The number of generations a species completes per year in the garden.
     * <p>
     * A structured value rather than an integer because voltinism is not always a
     * determinate count. <i>Battus philenor</i> produces both direct-developing and
     * diapausing pupae from a single clutch, with some diapausers eclosing later
     * in the same year rather than overwintering — the resulting site-level voltinism
     * is genuinely indeterminate. {@link VoltinismPattern#INDETERMINATE} preserves
     * that fact rather than forcing it into a false integer.
     * <p>
     * {@code notes} is the narrative field where the reason for the pattern belongs —
     * split diapause strategy, climate-dependent generation counts, host-plant
     * availability driving additional broods, and so on. Strongly recommended when
     * {@code pattern} is {@link VoltinismPattern#INDETERMINATE}, where the label alone
     * is uninformative.
     */
    public record Voltinism(
            VoltinismPattern pattern,
            @Nullable String notes
    ) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.notNull(pattern, "pattern");
        }

        /**
         * The qualitative pattern of annual generation count.
         */
        public enum VoltinismPattern {
            /**
             * One generation per year.
             */
            UNIVOLTINE,
            /**
             * Two generations per year.
             */
            BIVOLTINE,
            /**
             * Three or more generations per year.
             */
            MULTIVOLTINE,
            /**
             * Generation count varies within a site and cannot be reduced to a
             * single integer — typically due to split diapause strategies or
             * climate-dependent extra broods. See {@link Voltinism#notes()}.
             */
            INDETERMINATE
        }
    }

    /**
     * The habitat conditions an insect species requires to persist in the garden.
     * <p>
     * These are the insect's requirements — what it needs from the environment —
     * not a description of the habitat itself. The habitat as a place belongs to
     * another domain; these fields describe the functional relationship between
     * the insect and its environment from the insect's perspective.
     * <p>
     * All fields are nullable: requirements are documented as they become known
     * and not every species will have all five axes characterised at catalog level.
     * <p>
     * <b>Fields:</b>
     * <ul>
     *   <li>{@code nectarSources} — floral resources required by adults; particularly
     *       relevant for parasitoids and pollinators whose adult longevity and
     *       fecundity depend on accessible nectar and pollen.</li>
     *   <li>{@code shelter} — daytime refuge, nesting substrate, or overwintering
     *       site. Examples: coarse mulch (ground beetles, field roaches), dead wood
     *       (carpenter bees), bare soil patches (Andrena, Halictus).</li>
     *   <li>{@code preyAvailability} — prey or host density threshold required to
     *       sustain a breeding population; relevant for predators and parasitoids.
     *       Guides decisions about maintaining aphid refugia on border plants.</li>
     *   <li>{@code lighting} — response to artificial light at night. Lacewings and
     *       crane flies are positively phototactic; this affects where adults
     *       aggregate and what microhabitats support dispersal.</li>
     *   <li>{@code elevationRange} — the elevational band over which the species
     *       persists as a breeding population, and how far it strays beyond that
     *       band. <i>Battus philenor</i>, for example, breeds in foothill canyons
     *       and on the Central Valley floor and strays to mid-elevation along
     *       river bottoms but is absent from the high country. Captured as
     *       narrative rather than a structured range because the breeding band
     *       and the straying band are ecologically distinct and rarely reducible
     *       to a single min/max pair.</li>
     * </ul>
     */
    public record HabitatRequirements(
            @Nullable String nectarSources,
            @Nullable String shelter,
            @Nullable String preyAvailability,
            @Nullable String lighting,
            @Nullable String elevationRange
    ) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> {
            };
        }
    }

    /**
     * The ecological relationships connecting an insect species to the broader garden
     * garden community.
     * <p>
     * {@code supportingPlants} lists the plant species that provide nectar, pollen,
     * nesting substrate, or prey resources that sustain this insect. These are currently
     * modelled as descriptive strings. Once the plants catalog is established they will
     * become typed cross-domain references — the string values here should be treated as
     * future {@code PlantSpeciesName} slugs pending that alignment.
     * <p>
     * {@code relationshipToOtherBeneficials} describes how this species interacts with
     * other beneficial insects in the garden — competitive overlap, complementary
     * microhabitat partitioning, or prey sharing. Predicts management tensions or
     * synergies (e.g. lacewing larvae and ladybug larvae share aphid colonies but occupy
     * different microhabitats).
     * <p>
     * {@code naturalEnemies} documents what preys on this species in the garden —
     * relevant to understanding why beneficial populations fluctuate and what habitat
     * structures support population persistence despite predation pressure.
     */
    public record GardenConnections(
            List<String> supportingPlants,
            @Nullable String relationshipToOtherBeneficials,
            @Nullable String naturalEnemies
    ) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.notNull(supportingPlants, "supportingPlants");
        }
    }

    /**
     * Structured pest-management and ecological significance data for species whose
     * {@link InsectFunctionalRole#beneficial()} flag is {@code true} (per PL-11,
     * functional ecology lives on the cross-rank role record, not on the species record).
     * <p>
     * This is a nullable field on {@link InsectSpeciesInfo} — it is only populated for
     * documented beneficial species. Future catalog entries for pest species or
     * ecologically neutral species will carry {@code null} here.
     * <p>
     * {@code significance} is the primary field — a concise statement of why this
     * species matters in the garden, oriented toward the naturalist rather than the
     * pest manager.
     * <p>
     * {@code pestManagementValue} describes the IPM role: whether the species is
     * commercially available for release, whether it arrived naturally, and the
     * practical pest suppression contribution at the garden scale.
     * <p>
     * {@code ipmNotes} captures management guidance specific to this species —
     * conditions for purchase and release, habitat setup required to support
     * establishment, or reasons why commercial release is or is not appropriate
     * (e.g. purchased overwintered ladybugs disperse immediately and provide no
     * pest control value; captive on-site rearing is the correct strategy).
     */
    public record BeneficialProfile(
            String significance,
            @Nullable String pestManagementValue,
            @Nullable String ipmNotes
    ) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.notBlank(significance, "significance");
        }
    }

    /**
     * The ecological significance of an insect species at the garden's garden and
     * broader Sacramento Valley scale.
     * <p>
     * All fields are nullable — significance is documented as it is understood, and
     * not every species will have all three axes characterised at catalog level.
     * <p>
     * <b>Fields:</b>
     * <ul>
     *   <li>{@code indicatorValue} — what the presence of this species signals about
     *       garden ecosystem health. Species that require specific habitat conditions
     *       to persist are reliable indicators that those conditions are met.
     *       Example: natural lacewing colonisation indicates a diverse flowering plant
     *       community providing adult nectar resources without augmentation.</li>
     *   <li>{@code foodWebPosition} — where this species sits in the garden's food web.
     *       Primary consumer, secondary predator, apex invertebrate predator, basal prey.
     *       Describes the trophic cascade effects of population change.</li>
     *   <li>{@code regionalContext} — landscape-scale or biogeographic context specific
     *       to the Sacramento Valley and the Central Valley: seasonal phenology, migration patterns,
     *       voltinism under the warm Mediterranean climate, regional population dynamics.</li>
     * </ul>
     */
    public record EcologicalSignificance(
            @Nullable String indicatorValue,
            @Nullable String foodWebPosition,
            @Nullable String regionalContext
    ) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> {
            };
        }
    }

    /** The alphabetically first common name (ties broken by natural order), else the scientific slug. */
    public String displayName() {
        return displayName(null);
    }

    /**
     * The alphabetically first common name (ties broken by natural order), else the binomial ({@link #binomial}). A
     * genus without a valid scientific name is counted at WARN and read as not known.
     */
    public String displayName(@Nullable InsectGenusInfo genus) {
        InsectGenusInfo known = observer.arguments("displayName", i -> i
                .namedEntityOrNull(genus, "genus", only(InsectGenusInfo::genus)))
                .observe(Level.WARN)
                .whenValid(() -> genus)
                .otherwise(() -> null);
        Set<CommonName> names = commonNames == null ? Set.of() : commonNames;
        return names.stream().map(CommonName::label).filter(Objects::nonNull)
                .min(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()))
                .orElseGet(() -> binomial(known));
    }

    /**
     * The genus's scientific name plus this species' epithet, or the slug when the genus is not known. A genus without a
     * valid scientific name is counted at WARN and read as not known.
     */
    public String binomial(@Nullable InsectGenusInfo genus) {
        if (observer.arguments("binomial", i -> i
                .namedEntityOrNull(genus, "genus", only(InsectGenusInfo::genus)))
                .observe(Level.WARN)
                .isNotValid() || genus == null || epithet == null) {
            return name == null ? "" : NamedValues.value(name);
        }
        return NamedValues.value(genus.genus()) + " " + NamedValues.value(epithet);
    }
}
