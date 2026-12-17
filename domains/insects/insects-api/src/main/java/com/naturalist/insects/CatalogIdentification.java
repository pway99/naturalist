package com.naturalist.insects;

import com.naturalist.authority.OnlineSource;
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
 * family, or order), taxonomy, structured features, and the ranks to be described in the background: the new
 * parent ranks saved with the placeholder, and the catalogued ranks of the lineage (the identified rank included)
 * that still hold it. It writes names and ranks only: no photo and no
 * observation come with it.
 *
 * <p>{@code factCitations} are the EOL facts the identified rank's description states when that description was
 * written from its EOL page (a naturalist's correction to a page); they are attributed to the rank after the write.
 * A vision identification carries none.
 */
public record CatalogIdentification(
        IdentifiedRankEntity identifiedEntity,
        TaxonomicClassification taxonomy,
        List<InsectFeature> newFeatures,
        List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> featureAssignments,
        Set<InsectRankName> ranksToDescribe,
        List<OnlineSource> factCitations
) implements Aggregate {

    /** An identification whose description states no EOL facts: the vision identification. */
    public CatalogIdentification(
            IdentifiedRankEntity identifiedEntity,
            TaxonomicClassification taxonomy,
            List<InsectFeature> newFeatures,
            List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> featureAssignments,
            Set<InsectRankName> ranksToDescribe) {
        this(identifiedEntity, taxonomy, newFeatures, featureAssignments, ranksToDescribe, List.of());
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(identifiedEntity, "identifiedEntity")
                .whenNotNull(identifiedEntity, c -> c
                        .namedEntity(identifiedEntity.info(), "identifiedEntity.info"))
                .valueObject(taxonomy, "taxonomy")
                .observableCollection(newFeatures, "newFeatures")
                .observableCollection(featureAssignments, "featureAssignments")
                .notNull(ranksToDescribe, "ranksToDescribe")
                .whenNotNull(ranksToDescribe, c -> c
                        .entityNameCollection(ranksToDescribe.stream().map(rank -> (EntityName) rank).toList(), "ranksToDescribe"))
                .isTrue(rankDescribable(), "rankDescribable")
                .observableCollection(factCitations, "factCitations");
    }

    /**
     * Every rank named is an order, a family or a genus: a receiver never queues a species, which it describes inline
     * (only the admin's Redescribe button publishes one).
     */
    private boolean rankDescribable() {
        return ranksToDescribe == null || ranksToDescribe.stream().allMatch(rank -> rank instanceof InsectOrderName
                || rank instanceof InsectFamilyName || rank instanceof InsectGenusName);
    }
}
