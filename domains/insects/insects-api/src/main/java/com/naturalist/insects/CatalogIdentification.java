package com.naturalist.insects;

import com.naturalist.ddd.Aggregate;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.taxonomy.TaxonomicClassification;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;

/**
 * Write-side consistency boundary for insect catalog identification — the
 * aggregate that a {@link com.naturalist.data.Transaction} persists
 * atomically when a naturalist identifies an insect from a photograph.
 *
 * <p>Carries the identified rank entity (polymorphic — species, genus,
 * family, or order), taxonomy, image, observation, structured features,
 * and pre-resolved parent rank descriptions. Cross-entity invariants
 * enforce FK consistency: the image and observation must reference the
 * identified rank.
 *
 * <p>The image and the observation are both present when the naturalist keeps the photo, and both
 * absent when the identification only names the organism: the ranks are written, the photo is not
 * kept. One without the other is invalid.
 */
public record CatalogIdentification(
        IdentifiedRankEntity identifiedEntity,
        TaxonomicClassification taxonomy,
        @Nullable OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image,
        @Nullable OrganismObservation<InsectObservationId, InsectRankName> observation,
        List<InsectFeature> newFeatures,
        List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> featureAssignments,
        Map<InsectRankName, Description> parentDescriptions
) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(identifiedEntity, "identifiedEntity")
                .whenNotNull(identifiedEntity, c -> c
                        .namedEntity(identifiedEntity.info(), "identifiedEntity.info"))
                .valueObject(taxonomy, "taxonomy")
                .namedEntityOrNull(image, "image")
                .namedEntityOrNull(observation, "observation")
                .isTrue(observationAndImageTogether(), "observationAndImageTogether")
                .observableCollection(newFeatures, "newFeatures")
                .observableCollection(featureAssignments, "featureAssignments")
                .notNull(parentDescriptions, "parentDescriptions")
                .whenNotNull(parentDescriptions, c -> c
                        .valueObjectCollection(parentDescriptions.values(), "parentDescriptions"))
                .isTrue(imageParentMatchesIdentifiedRank(),
                        "imageParentMatchesIdentifiedRank")
                .isTrue(observationSubjectMatchesIdentifiedRank(),
                        "observationSubjectMatchesIdentifiedRank")
                .isTrue(imageObservationIdMatchesObservation(),
                        "imageObservationIdMatchesObservation");
    }

    private boolean observationAndImageTogether() {
        return (image == null) == (observation == null);
    }

    private boolean imageParentMatchesIdentifiedRank() {
        return identifiedEntity == null || image == null
                || Objects.equals(image.parentName(), identifiedEntity.rankName());
    }

    private boolean observationSubjectMatchesIdentifiedRank() {
        return identifiedEntity == null || observation == null
                || Objects.equals(observation.subject(), identifiedEntity.rankName());
    }

    private boolean imageObservationIdMatchesObservation() {
        return image == null || observation == null
                || Objects.equals(image.observationId(), observation.id());
    }
}
