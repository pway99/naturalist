package com.naturalist.zone;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.zone.subzone.SubZoneName;
import java.util.function.Consumer;

/**
 * The spatial entity that received a treatment event — either a whole Zone or a specific SubZone.
 * <p>
 * {@code TreatmentTarget} is a sealed interface enabling exhaustive pattern matching at the
 * application layer. It lives in the Zones module because it is defined purely in terms of
 * zone identity — it carries no knowledge of treatments themselves.
 * <p>
 * This design emerged from the April 7, 2026 thrips/TSWV outbreak in the garden, where neem oil
 * and dish soap treatment was applied to specific sections of the backyard garden row rather than
 * the whole bed. The system needs to record <em>which section</em> was treated in order to
 * build an accurate pest pressure and treatment history at sub-zone granularity.
 * <p>
 * Usage at the application layer with exhaustive pattern matching:
 * <pre>{@code
 * switch (event.target()) {
 *     case TreatmentTarget.ZoneTreatmentTarget z ->
 *         applyToWholeZone(z.zone());
 *     case TreatmentTarget.SubZoneTreatmentTarget s ->
 *         applyToSubZone(s.zone(), s.subZoneName());
 * }
 * }</pre>
 * <p>
 * Factory methods are provided for convenience:
 * <pre>{@code
 * TreatmentTarget.zone(zone)
 * TreatmentTarget.subZone(zone, subZoneName)
 * }</pre>
 */
public sealed interface TreatmentTarget extends ValueObject
        permits TreatmentTarget.ZoneTreatmentTarget,
        TreatmentTarget.SubZoneTreatmentTarget {

    /**
     * The Zone that this target belongs to.
     * <p>
     * Always present regardless of whether the target is a whole Zone or a SubZone.
     * SubZone targets carry the parent ZoneId so that callers can resolve zone context
     * without a separate lookup.
     *
     * @return the ZoneId of the targeted Zone or the SubZone's parent Zone
     */
    ZoneId zone();

    /**
     * A treatment that targets an entire Zone — all sub-zones receive the treatment uniformly.
     * <p>
     * Used for whole-bed applications: blanket irrigation, broadcast fertiliser, full-bed
     * neem oil when no sub-zone distinction is required. Less granular than a
     * {@link SubZoneTreatmentTarget} and results in a zone-level (not sub-zone-level)
     * entry in the treatment history.
     */
    record ZoneTreatmentTarget(ZoneId zone) implements TreatmentTarget {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .entityId(zone, "zone");
        }
    }

    /**
     * A treatment that targets a specific SubZone within a parent Zone.
     * <p>
     * Enables the system to record treatment history at sub-zone granularity, which
     * is required for accurate crop rotation planning. A sub-zone with documented
     * TSWV history should not receive Solanaceae plantings in the following season —
     * this decision is only possible if treatment and pest pressure records are
     * scoped to the sub-zone, not the whole bed.
     * <p>
     * Both {@code zone} and {@code subZoneName} are required because a SubZoneName is
     * always interpreted relative to its parent Zone.
     */
    record SubZoneTreatmentTarget(ZoneId zone, SubZoneName subZoneName) implements TreatmentTarget {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .entityId(zone, "zone")
                    .entityName(subZoneName, "subZoneName");
        }
    }

    /**
     * Creates a target scoped to an entire Zone.
     *
     * @param zone the Zone receiving the treatment
     * @return a {@link ZoneTreatmentTarget}
     */
    static TreatmentTarget zone(ZoneId zone) {
        return new ZoneTreatmentTarget(zone);
    }

    /**
     * Creates a target scoped to a specific SubZone within a Zone.
     *
     * @param zone    the parent Zone
     * @param subZoneName the specific SubZone receiving the treatment
     * @return a {@link SubZoneTreatmentTarget}
     */
    static TreatmentTarget subZone(ZoneId zone, SubZoneName subZoneName) {
        return new SubZoneTreatmentTarget(zone, subZoneName);
    }
}
