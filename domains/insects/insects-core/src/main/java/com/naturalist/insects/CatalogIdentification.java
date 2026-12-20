package com.naturalist.insects;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.Aggregate;
import com.naturalist.ddd.EntityName;
import com.naturalist.identification.RankCitation;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.taxonomy.TaxonomicClassification;

import java.util.List;
import java.util.Map;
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
 * <p>{@code citations} are the sources to cite for the identified rank and the ranks above it: the pages a vision
 * identification cites, or the EOL facts the identified rank's description states when it was written from its EOL page
 * (a naturalist's correction to a page). The transaction does not write them: the receiver's {@code commit} returns them
 * after the write, for the identification pipeline to write.
 *
 * <p>{@code parentPages} are the EOL pages of the parent ranks above the identified one, from the lineage EOL placed
 * the identification on, by the name each rank is catalogued under: a parent rank new to the catalogue is saved with
 * its page. A rank EOL did not place has none; an identification EOL did not check carries none at all.
 */
public record CatalogIdentification(
        IdentifiedRankEntity identifiedEntity,
        TaxonomicClassification taxonomy,
        List<InsectFeature> newFeatures,
        List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> featureAssignments,
        Set<InsectRankName> ranksToDescribe,
        List<RankCitation> citations,
        Map<InsectRankName, EolPageId> parentPages
) implements Aggregate {

    /** An identification whose parent ranks carry no EOL pages. */
    public CatalogIdentification(
            IdentifiedRankEntity identifiedEntity,
            TaxonomicClassification taxonomy,
            List<InsectFeature> newFeatures,
            List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> featureAssignments,
            Set<InsectRankName> ranksToDescribe,
            List<RankCitation> citations) {
        this(identifiedEntity, taxonomy, newFeatures, featureAssignments, ranksToDescribe, citations, Map.of());
    }

    /** An identification that cites nothing, and whose parent ranks carry no EOL pages. */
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
                .observableCollection(citations, "citations")
                .notNull(parentPages, "parentPages")
                .isTrue(parentPagesValid(), "parentPagesValid");
    }

    /** Every parent page is a valid EOL page id under a rank name. */
    private boolean parentPagesValid() {
        return parentPages == null || parentPages.entrySet().stream()
                .allMatch(page -> page.getKey() != null && page.getValue() != null && page.getValue().isValid());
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
