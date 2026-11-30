package com.naturalist.plants.heritage;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The origin and generational history of a seed lineage.
 * <p>
 * Provenance records who maintained the lineage, where, and for how many
 * generations. This is the chain of custody for irreplaceable genetic
 * heritage — Nick's Italian Pear traces back 50+ years of continuous
 * selection in coastal California.
 * <p>
 * {@code estimatedGenerations} is approximate for long-running family
 * lineages where exact annual records were not kept. For new adaptation
 * programs (Sacramento Valley 2026 onward), generation count will be exact.
 */
public record Provenance(
        String originator,
        String originLocation,
        Integer estimatedGenerations,
        @Nullable String sourceNotes
) implements ValueObject {

    /** The longest originator the store holds (the {@code seed_lineage.provenance_originator} column). */
    public static final Integer MAX_ORIGINATOR_LENGTH = 128;

    /** The longest origin location the store holds (the {@code seed_lineage.provenance_origin_location} column). */
    public static final Integer MAX_ORIGIN_LOCATION_LENGTH = 128;

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(originator, "originator")
                .maxLength(originator, MAX_ORIGINATOR_LENGTH, "originator")
                .notBlank(originLocation, "originLocation")
                .maxLength(originLocation, MAX_ORIGIN_LOCATION_LENGTH, "originLocation")
                .atLeast(estimatedGenerations, 0, "estimatedGenerations");
    }
}
