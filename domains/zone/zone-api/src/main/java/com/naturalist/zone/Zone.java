package com.naturalist.zone;

import com.naturalist.ddd.Aggregate;
import com.naturalist.measurements.AreaSquareFeet;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.subzone.PestPressureRecord;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Aggregate root of the Zones bounded context.
 * <p>
 * A Zone is a named physical space on the garden's property with permanent geographic,
 * solar, and substrate characteristics. Zones exist independently of their occupants —
 * the plants, soil amendments, and pest treatments that operate within a Zone are managed
 * by other domain modules, which reference zones by {@link ZoneId} from the shared
 * identifiers module.
 * <p>
 * <b>Aggregate boundary:</b> Zone owns its {@link ZoneInfo} root entity, all characteristic
 * value objects ({@link SunExposure}, {@link Aspect}, {@link GeographicBoundary},
 * {@link Microclimate}, {@link SubstrateCharacteristics}, {@link Infrastructure}), and the
 * list of {@link SubZone} child entities. External modules access Zone data only through
 * Zone's curated public methods — the internal value objects are not exposed directly.
 * <p>
 * <b>Immutability and state changes:</b> Zone is immutable. Changes to sub-zone state —
 * recording pest pressure, updating mulch type — are made by producing a new Zone instance
 * via {@link #withUpdatedSubZone(SubZone)}. This keeps the aggregate boundary intact and
 * all mutations explicit.
 * <p>
 * Garden zones (as of April 2026):
 * <ul>
 *   <li><b>Garden Box 1</b> — raised bed, 48 sqft, worm casting blend, WH51 sensor,
 *       south-facing, FULL_SUN. Nitrogen over-application active issue (blood meal, April 2026).</li>
 *   <li><b>Backyard garden</b> — in-ground bed, 100 sqft, native clay amended, WH51 sensor,
 *       south-facing, FULL_SUN. TSWV/thrips outbreak active (April 7, 2026).</li>
 *   <li><b>Apiary</b> — oak hive location, east-facing, partial oak canopy, LOW thermal risk.
 *       Saskatraz colony installed April 1, 2026.</li>
 *   <li><b>Passion fruit fence</b> — linear border, trellis, south-facing.</li>
 * </ul>
 */
public record Zone(
        ZoneInfo zoneInfo,
        SunExposure sunExposure,
        Aspect aspect,
        GeographicBoundary boundary,
        Microclimate microclimate,
        SubstrateCharacteristics substrate,
        Infrastructure infrastructure,
        List<SubZone> subZones
) implements Aggregate {

    private static final Observer observer = Observer.forClass(Zone.class);

    // ── With methods ──────────────────────────────────────────────────────────

    public Zone withZoneInfo(ZoneInfo zoneInfo) {
        return new Zone(zoneInfo, sunExposure, aspect, boundary, microclimate,
                substrate, infrastructure, subZones);
    }

    public Zone withSunExposure(SunExposure sunExposure) {
        return new Zone(zoneInfo, sunExposure, aspect, boundary, microclimate,
                substrate, infrastructure, subZones);
    }

    public Zone withAspect(Aspect aspect) {
        return new Zone(zoneInfo, sunExposure, aspect, boundary, microclimate,
                substrate, infrastructure, subZones);
    }

    public Zone withBoundary(GeographicBoundary boundary) {
        return new Zone(zoneInfo, sunExposure, aspect, boundary, microclimate,
                substrate, infrastructure, subZones);
    }

    public Zone withMicroclimate(Microclimate microclimate) {
        return new Zone(zoneInfo, sunExposure, aspect, boundary, microclimate,
                substrate, infrastructure, subZones);
    }

    public Zone withSubstrate(SubstrateCharacteristics substrate) {
        return new Zone(zoneInfo, sunExposure, aspect, boundary, microclimate,
                substrate, infrastructure, subZones);
    }

    public Zone withInfrastructure(Infrastructure infrastructure) {
        return new Zone(zoneInfo, sunExposure, aspect, boundary, microclimate,
                substrate, infrastructure, subZones);
    }

    public Zone withSubZones(List<SubZone> subZones) {
        return new Zone(zoneInfo, sunExposure, aspect, boundary, microclimate,
                substrate, infrastructure, subZones);
    }

    // ── Identity delegates ───────────────────────────────────────────────────

    /**
     * The identity of this Zone: its UUIDv7 {@link ZoneId}, which other domains hold by value.
     *
     * @return the ZoneId of this Zone
     */
    public ZoneId zoneName() {
        return zoneInfo.id();
    }

    /**
     * The classification of this Zone.
     *
     * @return the ZoneType (RAISED_BED, IN_GROUND_BED, APIARY etc.)
     */
    public ZoneType zoneType() {
        return zoneInfo.type();
    }

    // ── Geographic delegates ─────────────────────────────────────────────────

    /**
     * The total area of this Zone in square feet.
     *
     * @return area as recorded in {@link GeographicBoundary}
     */
    public AreaSquareFeet areaSqft() {
        return boundary.areaSqft();
    }

    // ── Solar and thermal delegates ──────────────────────────────────────────

    /**
     * The summer thermal stress classification for this Zone in the Sacramento Valley climate.
     *
     * @return the thermal risk level of this Zone's microclimate
     */
    public ThermalRisk summerThermalRisk() {
        return microclimate.summerThermalRisk();
    }

    /**
     * Whether this Zone receives afternoon shade.
     *
     * @return {@code true} if afternoon shade is present in {@link SunExposure}
     */
    public boolean hasAfternoonShade() {
        return sunExposure.hasAfternoonShade();
    }

    // ── SubZone queries ───────────────────────────────────────────────────────

    /**
     * Finds a SubZone within this Zone by its natural key.
     * <p>
     * A missing name or a Zone with no {@code subZones} has nothing to find: it is counted at {@code WARN} and
     * answers empty. A malformed name is counted at {@code WARN} as {@code subZoneNameFormat} and still finds the
     * SubZone stored under it, so {@link #withPestPressureRecord} appends to that SubZone instead of replacing it
     * with a new one. A null or nameless SubZone in the list matches nothing; the zone's {@link #invariants()}
     * report it.
     *
     * @param subZoneName the name to look up
     * @return the matching SubZone, or empty if no SubZone with that name exists
     */
    public Optional<SubZone> subZone(SubZoneName subZoneName) {
        MethodObserver methodObserver = observer.forMethod("subZone");
        if (methodObserver.arguments(i -> i
                .notNull(subZoneName, "subZoneName"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        if (methodObserver.state(s -> s
                .notNull(subZones, "subZones"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        methodObserver.arguments(i -> i
                .entityName(subZoneName, "subZoneNameFormat"))
                .observe(Level.WARN);
        return subZones.stream()
                .filter(s -> s != null && s.name() != null && s.name().equals(subZoneName))
                .findFirst();
    }

    /**
     * Whether any SubZone in this Zone has documented TSWV pressure in any season.
     * <p>
     * A Zone with no {@code subZones} has nothing to read: it is counted at {@code WARN} and answers {@code false}.
     * A null SubZone in the list matches nothing; the zone's {@link #invariants()} report it.
     *
     * @return {@code true} if any SubZone has TSWV history
     */
    public boolean hasTswvHistory() {
        if (observer.state("hasTswvHistory", s -> s
                .notNull(subZones, "subZones"))
                .observe(Level.WARN)
                .isNotValid()) {
            return false;
        }
        return subZones.stream().anyMatch(s -> s != null && s.hasTswvHistory());
    }

    /**
     * Whether any SubZone in this Zone currently has unresolved pest pressure in the
     * given season.
     * <p>
     * A missing season, or a Zone with no {@code subZones}, has nothing to read: it is counted at {@code WARN} and
     * answers {@code false}. A null SubZone in the list matches nothing; the zone's {@link #invariants()} report it.
     *
     * @param season the growing season (calendar year) to query
     * @return {@code true} if any SubZone has unresolved pressure in the given season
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
                .notNull(subZones, "subZones"))
                .observe(Level.WARN)
                .isNotValid()) {
            return false;
        }
        return subZones.stream().anyMatch(s -> s != null && s.hasActivePressure(season));
    }

    // ── Aggregate mutations ───────────────────────────────────────────────────

    /**
     * Returns a new Zone with the given SubZone replacing the existing SubZone of the
     * same identity, or appended if no matching SubZone currently exists.
     *
     * A wither (C1): it never throws. A null or nameless SubZone in this Zone matches nothing and is kept as it
     * is, for the zone's {@link #invariants()} to report under {@code subZones}. A missing {@code updated} has
     * nothing to insert, and a Zone with no {@code subZones} has nothing to insert into: either is counted at
     * {@code WARN} and this Zone is returned unchanged.
     *
     * @param updated the SubZone to insert or replace; matched by {@link SubZone#name()}
     * @return a new Zone containing the updated SubZone list, or this Zone when there is nothing to insert
     */
    public Zone withUpdatedSubZone(SubZone updated) {
        MethodObserver methodObserver = observer.forMethod("withUpdatedSubZone");
        if (methodObserver.arguments(i -> i
                .notNull(updated, "updated"))
                .observe(Level.WARN)
                .isNotValid()) {
            return this;
        }
        if (methodObserver.state(s -> s
                .notNull(subZones, "subZones"))
                .observe(Level.WARN)
                .isNotValid()) {
            return this;
        }
        boolean replaced = subZones.stream()
                .anyMatch(s -> s != null && s.name() != null && s.name().equals(updated.name()));

        List<SubZone> newSubZones = replaced
                ? subZones.stream()
                .map(s -> s != null && s.name() != null && s.name().equals(updated.name()) ? updated : s)
                .toList()
                : Stream.concat(subZones.stream(), Stream.of(updated)).toList();

        return withSubZones(newSubZones);
    }

    /**
     * Returns a new Zone with a pest pressure record appended to the named SubZone. A wither (C1): it never throws,
     * and its "cannot hold" check is {@code notNull} only (M14, Pat 2026-11-29): it hands the record on as given,
     * and the {@code invariants()} of the consumer observing the zone it gets back judge it.
     * <p>
     * A name no SubZone of this Zone holds still gets the record: it is attached to a new SubZone of that name,
     * which records nothing else about the sub-zone (no position, area or surface habitat risk), so the zone's
     * {@link #invariants()} report it under {@code subZones}. A missing name or record has nothing to attach:
     * it is counted at {@code WARN} and this Zone is returned unchanged. So is a malformed Zone, one with no
     * {@code zoneInfo} or no {@code subZones} to attach to: its state is counted at {@code WARN} and it is
     * returned as it is. A null or nameless SubZone in the list matches nothing and is carried on as given, for
     * the zone's {@link #invariants()} to report.
     *
     * @param subZoneName the natural key of the target SubZone
     * @param record      the pest pressure record to append, as given
     * @return a new Zone whose target SubZone holds the appended record, or this Zone when there is nothing to
     * attach
     */
    public Zone withPestPressureRecord(SubZoneName subZoneName, PestPressureRecord record) {
        MethodObserver methodObserver = observer.forMethod("withPestPressureRecord");
        if (methodObserver.arguments(i -> i
                .notNull(subZoneName, "subZoneName")
                .notNull(record, "record"))
                .observe(Level.WARN)
                .isNotValid()) {
            return this;
        }
        if (methodObserver.state(s -> s
                .notNull(zoneInfo, "zoneInfo")
                .notNull(subZones, "subZones"))
                .observe(Level.WARN)
                .isNotValid()) {
            return this;
        }
        SubZone target = subZone(subZoneName)
                .orElseGet(() -> new SubZone(subZoneName, zoneName(), null, null, null, null, List.of()));
        return withUpdatedSubZone(target.withAddedPestPressureRecord(record));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntity(zoneInfo, "zoneInfo")
                .valueObject(sunExposure, "sunExposure")
                .valueObject(aspect, "aspect")
                .valueObject(boundary, "boundary")
                .valueObject(microclimate, "microclimate")
                .valueObject(substrate, "substrate")
                .valueObject(infrastructure, "infrastructure")
                .observableCollection(subZones, "subZones");
    }
}
