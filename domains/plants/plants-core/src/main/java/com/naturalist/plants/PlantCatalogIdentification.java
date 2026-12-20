package com.naturalist.plants;

import com.naturalist.ddd.Aggregate;
import com.naturalist.ddd.EntityName;
import com.naturalist.identification.RankCitation;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * What one plant identification adds to the catalogue, persisted as a unit by
 * {@link PlantCatalogIdentificationTransaction}: the ranks new to the catalogue (each null when it is
 * already catalogued or lies below the identified rank) and the rank the photo was identified to.
 *
 * <p>{@code toDescribe} names the parent ranks to be described in the background once the transaction commits: the new
 * ones, saved with the placeholder, and the catalogued ranks that still hold it, which heal here. On the vision path
 * those include the identified rank when it is catalogued and still holds the placeholder; a correction to an EOL page
 * describes its identified rank inline and never names it.
 *
 * <p>The new ranks are one unbroken run ending at {@code identified}: each new rank's parent is the next new
 * rank above it, or a rank already catalogued, named by its upward reference. A rank already catalogued under
 * a new one cannot exist, so a new rank never sits above a gap.
 *
 * <p>{@code citations} are the sources to cite: EOL's page for each new rank of a vision identification EOL placed, or
 * the EOL facts the identified rank's description states when it was written from its EOL page (a naturalist's
 * correction to a page). The transaction does not write them: the receiver's {@code commit} returns them after the
 * write, for the identification pipeline to write.
 */
record PlantCatalogIdentification(
        @Nullable PlantOrder newOrder,
        @Nullable PlantFamily newFamily,
        @Nullable PlantGenus newGenus,
        @Nullable PlantSpecies newSpecies,
        PlantRankName identified,
        Set<PlantRankName> toDescribe,
        List<RankCitation> citations
) implements Aggregate {

    /** An identification that cites nothing. */
    PlantCatalogIdentification(
            @Nullable PlantOrder newOrder,
            @Nullable PlantFamily newFamily,
            @Nullable PlantGenus newGenus,
            @Nullable PlantSpecies newSpecies,
            PlantRankName identified,
            Set<PlantRankName> toDescribe) {
        this(newOrder, newFamily, newGenus, newSpecies, identified, toDescribe, List.of());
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
                .observableCollection(citations, "citations");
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
        PlantRankName deepest = newSpecies != null ? newSpecies.name()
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
        return toDescribe == null || toDescribe.stream().allMatch(rank -> rank instanceof PlantOrderName
                || rank instanceof PlantFamilyName || rank instanceof PlantGenusName);
    }
}
