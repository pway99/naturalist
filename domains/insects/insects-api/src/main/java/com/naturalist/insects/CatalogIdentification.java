package com.naturalist.insects;

import com.naturalist.ddd.Aggregate;
import com.naturalist.ddd.EntityName;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.taxonomy.TaxonomicClassification;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Write-side consistency boundary for insect catalog identification — the
 * aggregate that a {@link com.naturalist.data.Transaction} persists
 * atomically when a naturalist identifies an insect from a photograph.
 *
 * <p>Carries the identified rank entity (polymorphic — species, genus,
 * family, or order), taxonomy, structured features, and the new parent ranks that were saved with the placeholder
 * and are to be described in the background. It writes names and ranks only: no photo and no
 * observation come with it.
 */
public record CatalogIdentification(
        IdentifiedRankEntity identifiedEntity,
        TaxonomicClassification taxonomy,
        List<InsectFeature> newFeatures,
        List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> featureAssignments,
        Set<InsectRankName> parentsToDescribe
) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(identifiedEntity, "identifiedEntity")
                .whenNotNull(identifiedEntity, c -> c
                        .namedEntity(identifiedEntity.info(), "identifiedEntity.info"))
                .valueObject(taxonomy, "taxonomy")
                .observableCollection(newFeatures, "newFeatures")
                .observableCollection(featureAssignments, "featureAssignments")
                .notNull(parentsToDescribe, "parentsToDescribe")
                .whenNotNull(parentsToDescribe, c -> c
                        .entityNameCollection(parentsToDescribe.stream().map(rank -> (EntityName) rank).toList(), "parentsToDescribe"));
    }
}
