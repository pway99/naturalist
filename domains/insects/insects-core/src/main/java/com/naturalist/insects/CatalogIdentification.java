package com.naturalist.insects;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.Aggregate;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValue;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankCitation;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.taxonomy.TaxonomicClassification;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Write-side consistency boundary for insect catalog identification — the
 * aggregate that a {@link com.naturalist.data.Transaction} persists
 * atomically when a naturalist identifies an insect from a photograph.
 *
 * <p>Carries the identified rank entity (polymorphic — species, genus,
 * family, or order), taxonomy, structured features, and the ranks to be described in the background: the new
 * ranks saved with the placeholder, the identified rank included, and the catalogued ranks of the lineage that still
 * hold it. It writes names and ranks only: no photo and no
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
 *
 * <p>{@code held} are the ranks the catalogue already held when this was prepared: every other rank down to the
 * identified one is inserted. A rank catalogued since then is refused by its key.
 */
public record CatalogIdentification(
        IdentifiedRank identifiedRank,
        TaxonomicClassification taxonomy,
        List<InsectFeature> newFeatures,
        List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> featureAssignments,
        Set<InsectRankName> ranksToDescribe,
        List<RankCitation> citations,
        Map<InsectRankName, EolPageId> parentPages,
        HeldRanks held
) implements Aggregate {

    /** An identification whose ranks are all new to the catalogue, and whose parent ranks carry no EOL pages. */
    public CatalogIdentification(
            IdentifiedRank identifiedRank,
            TaxonomicClassification taxonomy,
            List<InsectFeature> newFeatures,
            List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> featureAssignments,
            Set<InsectRankName> ranksToDescribe,
            List<RankCitation> citations) {
        this(identifiedRank, taxonomy, newFeatures, featureAssignments, ranksToDescribe, citations, Map.of(),
                HeldRanks.NONE);
    }

    /** An identification that cites nothing, whose ranks are all new, and whose parent ranks carry no EOL pages. */
    public CatalogIdentification(
            IdentifiedRank identifiedRank,
            TaxonomicClassification taxonomy,
            List<InsectFeature> newFeatures,
            List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> featureAssignments,
            Set<InsectRankName> ranksToDescribe) {
        this(identifiedRank, taxonomy, newFeatures, featureAssignments, ranksToDescribe, List.of());
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .aggregate(identifiedRank, "identifiedRank")
                .valueObject(taxonomy, "taxonomy")
                .observableCollection(newFeatures, "newFeatures")
                .observableCollection(featureAssignments, "featureAssignments")
                .notNull(ranksToDescribe, "ranksToDescribe")
                .whenNotNull(ranksToDescribe, c -> c
                        .entityNameCollection(ranksToDescribe.stream().map(rank -> (EntityName) rank).toList(), "ranksToDescribe"))
                .isTrue(rankDescribable(), "rankDescribable")
                .isTrue(queuedIdentifiedRankHoldsPlaceholder(), "queuedIdentifiedRankHoldsPlaceholder")
                .observableCollection(citations, "citations")
                .entries(parentPages, "parentPages",
                        (c, rank) -> c.identifier(rank, "rank"),
                        (c, page) -> c.namedValue(page, "page"))
                .valueObject(held, "held")
                .isTrue(heldRanksAreOfThisTaxonomy(), "heldRanksAreOfThisTaxonomy");
    }

    /** A held rank is the one the taxonomy or the identified rank names, so no new rank goes under another. */
    private boolean heldRanksAreOfThisTaxonomy() {
        if (held == null || taxonomy == null || identifiedRank == null) {
            return true;
        }
        return (held.order() == null || isSlugOf(held.order().name(), taxonomy.order()))
                && (held.family() == null || isSlugOf(held.family().name(), taxonomy.family()))
                && (held.genus() == null || isSlugOf(held.genus().name(), taxonomy.genus()))
                && (held.species() == null || Objects.equals(held.species().name(), identifiedRank.rankName()));
    }

    private static boolean isSlugOf(EntityName name, @Nullable NamedValue<String> taxonomic) {
        return taxonomic != null && NamedValues.value(taxonomic) != null
                && NamedValues.value(taxonomic).toLowerCase(Locale.ROOT).equals(NamedValues.value(name));
    }

    /** Every rank named is an order, a family or a genus above the identified rank, or the identified rank itself. */
    private boolean rankDescribable() {
        return ranksToDescribe == null || ranksToDescribe.stream().allMatch(rank -> rank instanceof InsectOrderName
                || rank instanceof InsectFamilyName || rank instanceof InsectGenusName
                || rank instanceof InsectSpeciesName && identifiedRank != null
                && rank.equals(identifiedRank.rankName()));
    }

    /** An identified rank prepared with real text (a correction to an EOL page describes it inline) is not queued. */
    private boolean queuedIdentifiedRankHoldsPlaceholder() {
        // a missing record or name is counted by the identified rank's own invariants
        if (ranksToDescribe == null || identifiedRank == null || identifiedRank.rankName() == null
                || !ranksToDescribe.contains(identifiedRank.rankName())) {
            return true;
        }
        Description description = switch (identifiedRank) {
            case IdentifiedRank.Species(InsectSpeciesInfo species) -> species.description();
            case IdentifiedRank.Genus(InsectGenusInfo genus) -> genus.description();
            case IdentifiedRank.Family(InsectFamilyInfo family) -> family.description();
            case IdentifiedRank.Order(InsectOrderInfo order) -> order.description();
        };
        return description != null && description.isPlaceholderText();
    }
}
