package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.RankName;

import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Two participants a naturalist has seen interact in one zone, in either direction: the pair is unordered, so
 * {@code first} is always the one that sorts first by {@link #REF_ORDER}.
 *
 * @param first     the participant that sorts first
 * @param second    the participant that sorts second
 * @param kinds     per kind of interaction between them, the sightings that recorded it; never empty
 * @param sightings the sightings with any interaction between them
 */
public record PairSeen(EntityRef first, EntityRef second, Map<InteractionKind, Integer> kinds, Integer sightings)
        implements ValueObject {

    /**
     * The one order of catalogue references in a zone's summary: by domain, then by rank (highest first, a name
     * that carries no rank last), then by name. Two references it ranks equal are the same reference.
     */
    public static final Comparator<EntityRef> REF_ORDER = Comparator
            .comparing((EntityRef ref) -> ref.domain().value())
            .thenComparingInt(PairSeen::rankOrder)
            .thenComparing(ref -> NamedValues.value(ref.name()))
            .thenComparing(ref -> ref.name().getClass().getName());

    private static int rankOrder(EntityRef ref) {
        return ref.name() instanceof RankName ranked ? ranked.rank().ordinal() : Integer.MAX_VALUE;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(first, "first")
                .valueObject(second, "second")
                .notEmpty(kinds, "kinds")
                .isTrue(kindsNamed(), "kindsNamed")
                .atLeast(sightings, 1, "sightingsPositive")
                .isTrue(pairOrdered(), "pairOrdered")
                .isTrue(kindsPositive(), "kindsPositive")
                .isTrue(kindsWithinSightings(), "kindsWithinSightings");
    }

    private boolean pairOrdered() {
        if (first == null || second == null || first.domain() == null || second.domain() == null
                || first.name() == null || second.name() == null) {
            return true;
        }
        return REF_ORDER.compare(first, second) < 0;
    }

    private boolean kindsNamed() {
        return kinds == null || kinds.keySet().stream().allMatch(Objects::nonNull);
    }

    private boolean kindsPositive() {
        return kinds == null || kinds.values().stream().allMatch(count -> count != null && count >= 1);
    }

    private boolean kindsWithinSightings() {
        return kinds == null || sightings == null
                || kinds.values().stream().allMatch(count -> count == null || count <= sightings);
    }
}
