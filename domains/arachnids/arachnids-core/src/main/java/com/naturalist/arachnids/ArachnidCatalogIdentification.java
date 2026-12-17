package com.naturalist.arachnids;

import com.naturalist.authority.OnlineSource;
import com.naturalist.ddd.Aggregate;
import com.naturalist.ddd.EntityName;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * What one arachnid identification adds to the catalogue, persisted as a unit by
 * {@link ArachnidCatalogIdentificationTransaction}: the ranks new to the catalogue (each null when it is
 * already catalogued or lies below the identified rank) and the rank the photo was identified to.
 *
 * <p>{@code toDescribe} names the ranks to be described in the background once the transaction commits: the new parent
 * ranks saved with the placeholder, and the catalogued ranks (the identified rank included) that still hold it, which heal here; it never names a
 * rank holding real text (the model's description, or the inline family call's).
 * When the catalogue is cut to the order, the identified order is itself a placeholder and is named.
 *
 * <p>The new ranks are one unbroken run ending at {@code identified}: each new rank's parent is the next new
 * rank above it, or a rank already catalogued, named by its upward reference. A rank already catalogued under
 * a new one cannot exist, so a new rank never sits above a gap.
 *
 * <p>{@code factCitations} are, by new rank, the EOL facts its description states when that description was written
 * from an EOL page a naturalist named (a correction): the identified rank, and a new family above it described for its
 * hunting strategy. They are attributed to the ranks after the write. A vision identification carries none here.
 */
record ArachnidCatalogIdentification(
        @Nullable ArachnidOrder newOrder,
        @Nullable ArachnidFamily newFamily,
        @Nullable ArachnidGenus newGenus,
        @Nullable ArachnidSpecies newSpecies,
        ArachnidRankName identified,
        Set<ArachnidRankName> toDescribe,
        Map<ArachnidRankName, List<OnlineSource>> factCitations
) implements Aggregate {

    /** An identification whose citations, if any, the receiver wrote itself: the vision identification. */
    ArachnidCatalogIdentification(
            @Nullable ArachnidOrder newOrder,
            @Nullable ArachnidFamily newFamily,
            @Nullable ArachnidGenus newGenus,
            @Nullable ArachnidSpecies newSpecies,
            ArachnidRankName identified,
            Set<ArachnidRankName> toDescribe) {
        this(newOrder, newFamily, newGenus, newSpecies, identified, toDescribe, Map.of());
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntityOrNull(newOrder, "newOrder")
                .namedEntityOrNull(newFamily, "newFamily")
                .namedEntityOrNull(newGenus, "newGenus")
                .namedEntityOrNull(newSpecies, "newSpecies")
                .observable(identified, "identified")
                .notNull(toDescribe, "toDescribe")
                .whenNotNull(toDescribe, c -> c
                        .entityNameCollection(toDescribe.stream().map(rank -> (EntityName) rank).toList(),
                                "toDescribe"))
                .isTrue(rankDescribable(), "rankDescribable")
                .isTrue(newFamilyUnderNewOrder(), "newFamilyUnderNewOrder")
                .isTrue(newGenusUnderNewFamily(), "newGenusUnderNewFamily")
                .isTrue(newSpeciesUnderNewGenus(), "newSpeciesUnderNewGenus")
                .isTrue(newRanksUnbroken(), "newRanksUnbroken")
                .isTrue(identifiedIsDeepestNewRank(), "identifiedIsDeepestNewRank")
                .notNull(factCitations, "factCitations")
                .whenNotNull(factCitations, c -> c
                        .entityNameCollection(factCitations.keySet().stream().map(rank -> (EntityName) rank).toList(),
                                "factCitations")
                        .isTrue(factCitations.values().stream().noneMatch(Objects::isNull), "factCitationsListed")
                        .observableCollection(factCitations.values().stream()
                                .filter(Objects::nonNull)
                                .flatMap(List::stream)
                                .toList(), "factCitations"));
    }

    private boolean newFamilyUnderNewOrder() {
        return newOrder == null || newFamily == null || Objects.equals(newFamily.orderName(), newOrder.name());
    }

    private boolean newGenusUnderNewFamily() {
        return newFamily == null || newGenus == null || Objects.equals(newGenus.familyName(), newFamily.name());
    }

    private boolean newSpeciesUnderNewGenus() {
        return newGenus == null || newSpecies == null || Objects.equals(newSpecies.genusName(), newGenus.name());
    }

    /** Below a new rank, the next rank is new too, unless the new rank is the deepest. */
    private boolean newRanksUnbroken() {
        boolean belowFamily = newGenus != null || newSpecies != null;
        boolean belowOrder = newFamily != null || belowFamily;
        return (newOrder == null || newFamily != null || !belowOrder)
                && (newFamily == null || newGenus != null || newSpecies == null);
    }

    /** {@code identified} is the deepest new rank; with no new rank it names one already catalogued. */
    private boolean identifiedIsDeepestNewRank() {
        ArachnidRankName deepest = newSpecies != null ? newSpecies.name()
                : newGenus != null ? newGenus.name()
                : newFamily != null ? newFamily.name()
                : newOrder != null ? newOrder.name()
                : null;
        return deepest == null || Objects.equals(deepest, identified);
    }

    /**
     * Every rank named is an order, a family or a genus: a receiver never queues a species, which it describes inline
     * (only the admin's Redescribe button publishes one).
     */
    private boolean rankDescribable() {
        return toDescribe == null || toDescribe.stream().allMatch(rank -> rank instanceof ArachnidOrderName
                || rank instanceof ArachnidFamilyName || rank instanceof ArachnidGenusName);
    }
}
