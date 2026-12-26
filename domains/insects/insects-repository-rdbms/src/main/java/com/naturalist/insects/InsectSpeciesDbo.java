package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.habitat.HabitatProfile;
import com.naturalist.habitat.HabitatZone;
import com.naturalist.habitat.LightRegime;
import com.naturalist.habitat.MoistureRegime;
import com.naturalist.habitat.VerticalLayer;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.taxonomy.TaxonomicSpecies;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of the {@link InsectSpeciesInfo} aggregate — the bottom of the insect Linnaean chain. The
 * upward reference to the parent {@link InsectGenusInfo} is stored as {@code genus_id} (FK-enforced); the
 * DBO carries the genus's {@code name} in {@link #genusName} for the mapper's JOIN projection (read)
 * and nested-select (write).
 *
 * <p>The seven owned {@code @Nullable} value objects flatten onto null-group columns here — each
 * group is present exactly when its presence column (or, for the two child-backed groups, its child
 * rows) is non-null, so a single required field per group serves as its presence flag:
 * <ul>
 *   <li>{@code ChemicalDefense} — present iff {@code chem_mechanism} non-null; {@code protectedStages}
 *       in {@link InsectSpeciesProtectedStageDbo}.</li>
 *   <li>{@code Voltinism} — present iff {@code voltinism_pattern} non-null.</li>
 *   <li>{@code HabitatProfile} — present iff a {@link InsectSpeciesHabitatZoneDbo} row exists (zones is
 *       required non-empty); layers in {@link InsectSpeciesHabitatLayerDbo}.</li>
 *   <li>{@code HabitatRequirements} — present iff any {@code req_*} column non-null.</li>
 *   <li>{@code GardenConnections} — present iff a {@link InsectSpeciesSupportingPlantDbo} row exists
 *       OR either garden text column non-null; {@code supportingPlants} is an ordered child list.</li>
 *   <li>{@code BeneficialProfile} — present iff {@code beneficial_significance} non-null.</li>
 *   <li>{@code EcologicalSignificance} — present iff any {@code eco_*} column non-null.</li>
 * </ul>
 *
 * <p>Because the aggregate spans several tables, this DBO carries no bare {@code toEntity()}: the
 * adapter loads the five child collections and passes them to
 * {@link #toEntity(Set, Set, Set, Set, List)}.
 */
@DboSchema(table = "insect_species", primaryKey = "id", unique = {"name"},
        foreignKeys = @Fk(columns = "genus_id", references = "insect_genus(id)"),
        entity = InsectSpeciesInfo.class)
final class InsectSpeciesDbo implements Dbo {
    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String genusName;     // JOIN projection (read) / nested-select key (write); stored as genus_id
    String epithet;
    String placedIn;      // clade name, nullable (no FK)
    String sightingNotes; // nullable

    // ── ChemicalDefense (null group: present iff chemMechanism non-null) ──────
    String chemMechanism;
    String chemSourceCompounds;
    String chemAposematicSignal;

    // ── Voltinism (null group: present iff voltinismPattern non-null) ─────────
    String voltinismPattern;
    String voltinismNotes;

    // ── HabitatProfile (null group: present iff a habitat_zone child row exists) ──
    String habitatMoisture;
    String habitatLight;

    // ── HabitatRequirements (null group: present iff any req_* non-null) ──────
    String reqNectarSources;
    String reqShelter;
    String reqPreyAvailability;
    String reqLighting;
    String reqElevationRange;

    // ── GardenConnections (null group: present iff a supporting_plant child row exists OR either text non-null) ──
    String gardenRelationshipToOtherBeneficials;
    String gardenNaturalEnemies;

    // ── BeneficialProfile (null group: present iff beneficialSignificance non-null) ──
    String beneficialSignificance;
    String beneficialPestManagementValue;
    String beneficialIpmNotes;

    // ── EcologicalSignificance (null group: present iff any eco_* non-null) ───
    String ecoIndicatorValue;
    String ecoFoodWebPosition;
    String ecoRegionalContext;

    String descriptionPreschool;
    String descriptionElementary;
    String descriptionSecondary;
    String descriptionUniversity;
    String eolPageId;     // EOL page id, nullable (no FK)

    private static final Observer observer = Observer.forClass(InsectSpeciesDbo.class);

    static InsectSpeciesDbo from(InsectSpeciesInfo species) {
        observer.arguments("from", i -> i
                .namedEntity(species, "species"))
                .throwWhenInvalid();
        InsectSpeciesDbo d = new InsectSpeciesDbo();
        d.name = NamedValues.value(species.name());
        d.genusName = NamedValues.value(species.genusName());
        d.epithet = NamedValues.value(species.epithet());
        d.placedIn = species.placedIn() == null ? null : NamedValues.value(species.placedIn());
        d.sightingNotes = species.sightingNotes();

        Description desc = species.description();
        d.descriptionPreschool = desc.preschool();
        d.descriptionElementary = desc.elementary();
        d.descriptionSecondary = desc.secondary();
        d.descriptionUniversity = desc.university();
        d.eolPageId = species.eolPage() == null ? null : NamedValues.value(species.eolPage());

        InsectSpeciesInfo.ChemicalDefense chem = species.chemicalDefense();
        if (chem != null) {
            d.chemMechanism = chem.mechanism();
            d.chemSourceCompounds = chem.sourceCompounds();
            d.chemAposematicSignal = chem.aposematicSignal();
        }

        InsectSpeciesInfo.Voltinism voltinism = species.voltinism();
        if (voltinism != null) {
            d.voltinismPattern = voltinism.pattern().name();
            d.voltinismNotes = voltinism.notes();
        }

        HabitatProfile habitat = species.habitatProfile();
        if (habitat != null) {
            d.habitatMoisture = habitat.moisture() == null ? null : habitat.moisture().name();
            d.habitatLight = habitat.light() == null ? null : habitat.light().name();
        }

        InsectSpeciesInfo.HabitatRequirements req = species.habitatRequirements();
        if (req != null) {
            d.reqNectarSources = req.nectarSources();
            d.reqShelter = req.shelter();
            d.reqPreyAvailability = req.preyAvailability();
            d.reqLighting = req.lighting();
            d.reqElevationRange = req.elevationRange();
        }

        InsectSpeciesInfo.GardenConnections garden = species.gardenConnections();
        if (garden != null) {
            d.gardenRelationshipToOtherBeneficials = garden.relationshipToOtherBeneficials();
            d.gardenNaturalEnemies = garden.naturalEnemies();
        }

        InsectSpeciesInfo.BeneficialProfile beneficial = species.beneficialProfile();
        if (beneficial != null) {
            d.beneficialSignificance = beneficial.significance();
            d.beneficialPestManagementValue = beneficial.pestManagementValue();
            d.beneficialIpmNotes = beneficial.ipmNotes();
        }

        InsectSpeciesInfo.EcologicalSignificance eco = species.ecologicalSignificance();
        if (eco != null) {
            d.ecoIndicatorValue = eco.indicatorValue();
            d.ecoFoodWebPosition = eco.foodWebPosition();
            d.ecoRegionalContext = eco.regionalContext();
        }

        return d;
    }

    /**
     * Reassembles the aggregate from this parent row plus its child-table members. The adapter
     * supplies the {@code commonNames}, {@code protectedStages}, {@code zones}, {@code layers}, and
     * ordered {@code supportingPlants} it loaded from the child tables. Each nullable value object is
     * reconstructed only when its null-group presence condition holds, so an all-null species
     * round-trips as absent (null) on every owned VO.
     */
    InsectSpeciesInfo toEntity(Set<CommonName> commonNames,
                               Set<LifeStageKind> protectedStages,
                               Set<HabitatZone> zones,
                               Set<VerticalLayer> layers,
                               List<String> supportingPlants) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        Set<CommonName> commonNamesOrNone = methodObserver.arguments(i -> i
                .notNull(commonNames, "commonNames"))
                .observe(Level.WARN)
                .whenValid(() -> commonNames)
                .otherwise(Set::of);
        Set<LifeStageKind> protectedStagesOrNone = methodObserver.arguments(i -> i
                .notNull(protectedStages, "protectedStages"))
                .observe(Level.WARN)
                .whenValid(() -> protectedStages)
                .otherwise(Set::of);
        Set<HabitatZone> zonesOrNone = methodObserver.arguments(i -> i
                .notNull(zones, "zones"))
                .observe(Level.WARN)
                .whenValid(() -> zones)
                .otherwise(Set::of);
        Set<VerticalLayer> layersOrNone = methodObserver.arguments(i -> i
                .notNull(layers, "layers"))
                .observe(Level.WARN)
                .whenValid(() -> layers)
                .otherwise(Set::of);
        List<String> supportingPlantsOrNone = methodObserver.arguments(i -> i
                .notNull(supportingPlants, "supportingPlants"))
                .observe(Level.WARN)
                .whenValid(() -> supportingPlants)
                .otherwise(List::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);

        Description description = new Description(
                descriptionPreschool,
                descriptionElementary,
                descriptionSecondary,
                descriptionUniversity);

        InsectSpeciesInfo.ChemicalDefense chemicalDefense = chemMechanism == null ? null
                : new InsectSpeciesInfo.ChemicalDefense(
                chemMechanism, chemSourceCompounds, chemAposematicSignal, protectedStagesOrNone);

        InsectSpeciesInfo.Voltinism voltinism = voltinismPattern == null ? null
                : new InsectSpeciesInfo.Voltinism(
                Enums.named(InsectSpeciesInfo.Voltinism.VoltinismPattern.class, voltinismPattern), voltinismNotes);

        HabitatProfile habitatProfile = zonesOrNone.isEmpty() ? null
                : new HabitatProfile(
                zonesOrNone,
                Enums.named(MoistureRegime.class, habitatMoisture),
                Enums.named(LightRegime.class, habitatLight),
                layersOrNone.isEmpty() ? null : layersOrNone);

        boolean anyRequirement = reqNectarSources != null || reqShelter != null
                || reqPreyAvailability != null || reqLighting != null || reqElevationRange != null;
        InsectSpeciesInfo.HabitatRequirements habitatRequirements = anyRequirement
                ? new InsectSpeciesInfo.HabitatRequirements(
                reqNectarSources, reqShelter, reqPreyAvailability, reqLighting, reqElevationRange)
                : null;

        boolean gardenPresent = !supportingPlantsOrNone.isEmpty()
                || gardenRelationshipToOtherBeneficials != null || gardenNaturalEnemies != null;
        InsectSpeciesInfo.GardenConnections gardenConnections = gardenPresent
                ? new InsectSpeciesInfo.GardenConnections(
                supportingPlantsOrNone, gardenRelationshipToOtherBeneficials, gardenNaturalEnemies)
                : null;

        InsectSpeciesInfo.BeneficialProfile beneficialProfile = beneficialSignificance == null ? null
                : new InsectSpeciesInfo.BeneficialProfile(
                beneficialSignificance, beneficialPestManagementValue, beneficialIpmNotes);

        boolean anyEcological = ecoIndicatorValue != null || ecoFoodWebPosition != null
                || ecoRegionalContext != null;
        InsectSpeciesInfo.EcologicalSignificance ecologicalSignificance = anyEcological
                ? new InsectSpeciesInfo.EcologicalSignificance(
                ecoIndicatorValue, ecoFoodWebPosition, ecoRegionalContext)
                : null;

        return new InsectSpeciesInfo(
                InsectSpeciesName.of(name),
                InsectGenusName.of(genusName),
                TaxonomicSpecies.of(epithet),
                description,
                commonNamesOrNone,
                sightingNotes,
                placedIn == null ? null : CladeName.of(placedIn),
                chemicalDefense,
                voltinism,
                habitatProfile,
                habitatRequirements,
                gardenConnections,
                beneficialProfile,
                ecologicalSignificance, eolPageId == null ? null : EolPageId.of(eolPageId));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .kebabFormat(genusName, "genusName")
                .notBlank(epithet, "epithet")
                .maxLength(epithet, 128, "epithet")
                .maxLength(voltinismPattern, 24, "voltinismPattern")
                .enumValue(voltinismPattern, InsectSpeciesInfo.Voltinism.VoltinismPattern.class, "voltinismPattern")
                .maxLength(habitatMoisture, 24, "habitatMoisture")
                .enumValue(habitatMoisture, MoistureRegime.class, "habitatMoisture")
                .maxLength(habitatLight, 24, "habitatLight")
                .enumValue(habitatLight, LightRegime.class, "habitatLight")
                .notBlank(descriptionPreschool, "descriptionPreschool")
                .notBlank(descriptionElementary, "descriptionElementary")
                .notBlank(descriptionSecondary, "descriptionSecondary")
                .notBlank(descriptionUniversity, "descriptionUniversity")
                .namedValueOrNull(eolPageId == null ? null : EolPageId.of(eolPageId), "eolPageId")
                .entityNameOrNull(placedIn == null ? null : CladeName.of(placedIn), "placedIn")
                .isTrue(chemistryColumnsHaveMechanism(), "chemistryColumnsHaveMechanism")
                .isTrue(voltinismNotesHavePattern(), "voltinismNotesHavePattern")
                .isTrue(beneficialColumnsHaveSignificance(), "beneficialColumnsHaveSignificance");
    }

    /** Whether the chemical-defence detail columns have the mechanism {@link #toEntity} needs to keep them. */
    private boolean chemistryColumnsHaveMechanism() {
        return chemMechanism != null || (chemSourceCompounds == null && chemAposematicSignal == null);
    }

    /** Whether {@code voltinismNotes} has the pattern {@link #toEntity} needs to keep it. */
    private boolean voltinismNotesHavePattern() {
        return voltinismPattern != null || voltinismNotes == null;
    }

    /** Whether the beneficial-profile detail columns have the significance {@link #toEntity} needs to keep them. */
    private boolean beneficialColumnsHaveSignificance() {
        return beneficialSignificance != null
                || (beneficialPestManagementValue == null && beneficialIpmNotes == null);
    }
}
