package com.naturalist.arachnids;

import com.naturalist.ddd.Aggregate;
import com.naturalist.observability.Constraints;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * What one arachnid identification adds to the catalogue, persisted as a unit by
 * {@link ArachnidCatalogIdentificationTransaction}: the ranks new to the catalogue (each null when it is
 * already catalogued or lies below the identified rank), the rank the photo was identified to, and the
 * observation and photo filed under it.
 *
 * <p>The observation and the photo are both present when the naturalist keeps the photo, and both absent
 * when the identification only names the organism: the ranks are written, the photo is not kept. One without
 * the other is invalid.
 *
 * <p>The new ranks are one unbroken run ending at {@code identified}: each new rank's parent is the next new
 * rank above it, or a rank already catalogued, named by its upward reference. A rank already catalogued under
 * a new one cannot exist, so a new rank never sits above a gap.
 */
record ArachnidCatalogIdentification(
        @Nullable ArachnidOrder newOrder,
        @Nullable ArachnidFamily newFamily,
        @Nullable ArachnidGenus newGenus,
        @Nullable ArachnidSpecies newSpecies,
        ArachnidRankName identified,
        @Nullable OrganismObservation<ArachnidObservationId, ArachnidRankName> observation,
        @Nullable OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image
) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntityOrNull(newOrder, "newOrder")
                .namedEntityOrNull(newFamily, "newFamily")
                .namedEntityOrNull(newGenus, "newGenus")
                .namedEntityOrNull(newSpecies, "newSpecies")
                .observable(identified, "identified")
                .namedEntityOrNull(observation, "observation")
                .namedEntityOrNull(image, "image")
                .isTrue(observationAndImageTogether(), "observationAndImageTogether")
                .isTrue(newFamilyUnderNewOrder(), "newFamilyUnderNewOrder")
                .isTrue(newGenusUnderNewFamily(), "newGenusUnderNewFamily")
                .isTrue(newSpeciesUnderNewGenus(), "newSpeciesUnderNewGenus")
                .isTrue(newRanksUnbroken(), "newRanksUnbroken")
                .isTrue(identifiedIsDeepestNewRank(), "identifiedIsDeepestNewRank")
                .isTrue(observationSubjectIsIdentified(), "observationSubjectIsIdentified")
                .isTrue(imageParentIsIdentified(), "imageParentIsIdentified")
                .isTrue(imageObservationIdMatchesObservation(), "imageObservationIdMatchesObservation");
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

    private boolean observationAndImageTogether() {
        return (image == null) == (observation == null);
    }

    private boolean observationSubjectIsIdentified() {
        return observation == null || Objects.equals(observation.subject(), identified);
    }

    private boolean imageParentIsIdentified() {
        return image == null || Objects.equals(image.parentName(), identified);
    }

    private boolean imageObservationIdMatchesObservation() {
        return image == null || observation == null || Objects.equals(image.observationId(), observation.id());
    }
}
