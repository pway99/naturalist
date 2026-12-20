package com.naturalist.garden;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantRankName;
import com.naturalist.plants.cultivar.CultivarName;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A bed and what is growing in it — the plants of one place, assembled on read by
 * {@code PlantedZoneFactory} and never stored.
 * <p>
 * <b>A record of what is and was, not of what is intended.</b> The name is deliberate: every
 * planting here has a date on which it actually went into the ground. Nothing in this type
 * expresses a plan, and a future-tense name would have invited one to be added.
 * <p>
 * <b>Keyed by place, not by crop.</b> It answers "what is in this bed", which is how a gardener
 * holds it: the back yard is not a tomato record and an eggplant record, it is one bed with both
 * in it. Grouping by crop would fragment a bed that is physically one thing, and it is beds that
 * get amended, irrigated and sampled.
 * <p>
 * <b>The place may be a zone or one subdivision of it.</b> {@code subZoneName} null covers the
 * whole zone, including everything planted in its sub-zones; set, it covers that subdivision
 * alone. The front garden is five boxes in a single zone, and reading the zone whole would lump
 * all five — so the box is the useful unit there, while the back yard reads usefully either whole
 * or row by row. The nullability mirrors {@code SoilProfileInfo} exactly, which is the same
 * distinction applied to sampling rather than planting.
 * <p>
 * The place is a soft {@link ZoneId} / {@link SubZoneName} into the zone domain, and garden holds
 * no root entity of its own for it — a read model needs no identity. Garden therefore cannot
 * distinguish "a bed with nothing planted" from "not a bed at all", which is why the query returns
 * empty rather than an empty record.
 */
public record PlantedZone(
        ZoneId zone,
        @Nullable SubZoneName subZoneName,
        PlantingCollection plantings
) implements ReadModel {

    private static final Observer observer = Observer.forClass(PlantedZone.class);

    /**
     * A lenient container: a missing collection reads as an empty one, as {@code BehavioralCollection}
     * does with a missing list, and the loss is counted at WARN rather than thrown.
     */
    public PlantedZone {
        PlantingCollection given = plantings;
        plantings = observer.arguments("constructor", i -> i
                .notNull(given, "plantings"))
                .observe(Level.WARN)
                .whenValid(() -> given)
                .otherwise(PlantingCollection::empty);
    }

    /** Whether this plan covers a whole zone rather than one subdivision of it. */
    public boolean coversWholeZone() {
        return subZoneName == null;
    }

    /** The distinct taxa growing here, in encounter order, each at its recorded rank. */
    public List<PlantRankName> plants() {
        return plantings.plants();
    }

    /** The distinct varieties recorded here, in encounter order. */
    public List<CultivarName> cultivars() {
        return plantings.stream()
                .map(Planting::cultivarName)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    /** What is in the ground on the given date, as against everything ever planted here. */
    public PlantingCollection activeOn(LocalDate asOf) {
        observer.arguments("activeOn", i -> i
                .notNull(asOf, "asOf"))
                .throwWhenInvalid();
        return plantings.activeOn(asOf);
    }

    /** Total plants recorded here; uncounted plantings contribute nothing rather than guessing. */
    public int plantCount() {
        return plantings.stream()
                .map(Planting::plantCount)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(zone, "zone")
                .entityNameOrNull(subZoneName, "subZoneName")
                .behavioralCollection(plantings, "plantings")
                .isTrue(plantingsInZone(), "plantingsInZone")
                .isTrue(plantingsInSubZone(), "plantingsInSubZone");
    }

    /** Every planting lies in this zone; a planting with no zone fails here as well as in its own invariants. */
    private boolean plantingsInZone() {
        return plantings == null || plantings.stream().allMatch(p -> p != null && Objects.equals(zone, p.zone()));
    }

    /** When this covers one subdivision, every planting lies in it. */
    private boolean plantingsInSubZone() {
        return subZoneName == null || plantings == null
                || plantings.stream().allMatch(p -> p != null && subZoneName.equals(p.subZoneName()));
    }
}
