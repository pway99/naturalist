package com.naturalist.zone.subzone;

import com.naturalist.ddd.NamedEntity;
import com.naturalist.measurements.AreaSquareFeet;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.soil.SoilProfileName;
import com.naturalist.zone.ZoneId;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A named spatial subdivision within a Zone, representing a section of a bed or plot that
 * has distinct management characteristics, pest history, or current occupants.
 * <p>
 * SubZone is an entity within the Zone aggregate — it does not exist independently of
 * its parent Zone. A {@link SubZoneName} is always interpreted relative to the parent
 * {@link com.naturalist.zone.ZoneId}. Zone is the aggregate root.
 * <p>
 * <b>Origin of this concept:</b> SubZone emerged as a first-class domain object from a real
 * management event on April 7, 2026. A TSWV/thrips outbreak in the garden's backyard garden
 * row required treating specific sections differently: infected plants pulled from the north
 * end, Nick's Italian Pear protected in the centre, and Amish Paste starts monitored in the
 * south. The Zone granularity was too coarse to capture this spatial differentiation.
 * This is canonical DDD — ubiquitous language and model evolving together from real domain events.
 * <p>
 * <b>What SubZone enables:</b>
 * <ul>
 *   <li><b>Pest pressure history at sub-zone level</b> — which section of which bed had
 *       TSWV in 2026? This is required for rotation planning in 2027.</li>
 *   <li><b>Surface habitat risk tracking</b> — thrips overwintering risk of the current
 *       surface material, updated by the application layer when the soil domain records
 *       a mulch change.</li>
 *   <li><b>Soil profile association</b> — soft reference to the {@code SoilProfile}
 *       aggregate in the soil domain, enabling the application layer to correlate
 *       sensor readings, lab analyses, and amendment history with a specific sub-zone.</li>
 *   <li><b>Sensor correlation</b> — WH51L deep probes may reveal different moisture dynamics
 *       in different parts of the same bed; SubZones provide the spatial anchoring.</li>
 *   <li><b>Crop rotation planning</b> — the future CropRotation application module reads
 *       SubZone pest history to generate planting recommendations.</li>
 * </ul>
 * <p>
 * <b>Surface material and soil ownership:</b> The identity and physical management of
 * surface materials (mulch type, depth, application history) belongs to the soil domain
 * — {@code MulchType} and {@code MulchLayer} live in soil-api. Zone-api captures only
 * the ecological consequence via {@link ThripsHabitatRisk}, updated by the application
 * layer when the soil domain records a mulch change. This preserves the DAG dependency
 * direction: soil → zone (valid); zone → soil (forbidden cycle).
 * <p>
 * <b>Plant occupants live in garden, not here.</b> A sub-zone claims nothing about what is
 * planted in it. {@code garden.Planting} carries {@code subZoneName} alongside its
 * {@code plantName} and {@code cultivarName}, and {@code garden.PlantedZone} composes the
 * read model for "what is growing in this row" — at either the zone or sub-zone grain.
 * <p>
 * A reference here would be wrong on three counts: it would be single-valued where a row
 * genuinely holds several plantings at once, it would have nowhere to record the
 * planted/removed window that makes occupancy a fact about a period rather than a state,
 * and it would put cultivation intent in the domain that owns <i>where</i>. An earlier
 * javadoc promised this field pending the plants identifier being registered; the
 * identifier arrived and the field was correctly never added.
 */
public record SubZone(
        SubZoneName name,
        ZoneId parentZone,
        RelativePosition position,
        AreaSquareFeet areaSqft,
        ThripsHabitatRisk surfaceHabitatRisk,
        @Nullable SoilProfileName soilProfileName,
        List<PestPressureRecord> pestPressureHistory
) implements NamedEntity<SubZoneName> {

    private static final Observer observer = Observer.forClass(SubZone.class);

    public SubZone withSoilProfileName(@Nullable SoilProfileName soilProfileName) {
        return new SubZone(name, parentZone, position, areaSqft, surfaceHabitatRisk,
                soilProfileName, pestPressureHistory);
    }

    public SubZone withSurfaceHabitatRisk(ThripsHabitatRisk surfaceHabitatRisk) {
        return new SubZone(name, parentZone, position, areaSqft, surfaceHabitatRisk,
                soilProfileName, pestPressureHistory);
    }

    public SubZone withPestPressureHistory(List<PestPressureRecord> pestPressureHistory) {
        return new SubZone(name, parentZone, position, areaSqft, surfaceHabitatRisk,
                soilProfileName, pestPressureHistory);
    }

    // ── Domain queries ────────────────────────────────────────────────────────

    /**
     * Whether this SubZone has ever had documented TSWV pressure in any season.
     * <p>
     * Used by the CropRotation application module to flag SubZones where Solanaceae
     * planting should be avoided in the following season.
     *
     * <p>
     * A missing history has nothing to read: it is counted at {@code WARN} and answers {@code false}. A null record
     * in the history matches nothing; the sub-zone's {@link #invariants()} report it.
     *
     * @return {@code true} if any {@link PestPressureRecord.Pathogen#TSWV} record exists
     */
    public boolean hasTswvHistory() {
        if (observer.state("hasTswvHistory", s -> s
                .notNull(pestPressureHistory, "pestPressureHistory"))
                .observe(Level.WARN)
                .isNotValid()) {
            return false;
        }
        return pestPressureHistory.stream()
                .anyMatch(r -> r != null && r.pathogen() == PestPressureRecord.Pathogen.TSWV);
    }

    /**
     * Whether this SubZone currently has unresolved pest pressure in the given season.
     * <p>
     * A missing season or history has nothing to match: it is counted at {@code WARN} and answers {@code false}. A
     * null record in the history matches nothing; the sub-zone's {@link #invariants()} report it.
     *
     * @param season the growing season (calendar year) to query
     * @return {@code true} if any pressure record in the given season is unresolved
     */
    public boolean hasActivePressure(Integer season) {
        MethodObserver methodObserver = observer.forMethod("hasActivePressure");
        if (methodObserver.arguments(i -> i
                .notNull(season, "season"))
                .observe(Level.WARN)
                .isNotValid()) {
            return false;
        }
        if (methodObserver.state(s -> s
                .notNull(pestPressureHistory, "pestPressureHistory"))
                .observe(Level.WARN)
                .isNotValid()) {
            return false;
        }
        return pestPressureHistory.stream()
                .anyMatch(r -> r != null && r.season() == season && !r.resolved());
    }

    /**
     * Returns a new SubZone with the given pest pressure record appended to the history. A wither (C1): it never
     * throws. An invalid record is kept, and so is every element already in the history, null included, for the
     * consumer observing the sub-zone to judge. A missing record is counted at {@code WARN} and this SubZone is returned
     * unchanged. A missing history is counted at {@code WARN} and read as empty.
     *
     * @param record the new pressure record to append, as given
     * @return a new SubZone with the record added at the end of {@code pestPressureHistory}, or this SubZone when there
     * was none to add
     */
    public SubZone withAddedPestPressureRecord(PestPressureRecord record) {
        MethodObserver methodObserver = observer.forMethod("withAddedPestPressureRecord");
        if (methodObserver.arguments(i -> i
                .notNull(record, "record"))
                .observe(Level.WARN)
                .isNotValid()) {
            return this;
        }
        List<PestPressureRecord> history = methodObserver.state(s -> s
                .notNull(pestPressureHistory, "pestPressureHistory"))
                .observe(Level.WARN)
                .isNotValid()
                ? List.of()
                : pestPressureHistory;
        ArrayList<PestPressureRecord> updated = new ArrayList<>(history);
        updated.add(record);
        return withPestPressureHistory(Collections.unmodifiableList(updated));
    }

    public boolean matchesName(SubZoneName subZoneName) {
        return Objects.equals(name, subZoneName);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .entityId(parentZone, "parentZone")
                .entityNameOrNull(soilProfileName, "soilProfileName")
                .notNull(position, "position")
                .namedValue(areaSqft, "areaSqft")
                .notNull(surfaceHabitatRisk, "surfaceHabitatRisk")
                .valueObjectCollection(pestPressureHistory, "pestPressureHistory");
    }
}
