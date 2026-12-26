package com.naturalist.arachnids;

import com.naturalist.arachnids.ArachnidEntityCollections.FamilyCollection;
import java.util.Map;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.arachnids.ArachnidEntityCollections.GenusCollection;
import com.naturalist.arachnids.ArachnidEntityCollections.ImageCollection;
import com.naturalist.arachnids.ArachnidEntityCollections.ImageGallery;
import com.naturalist.arachnids.ArachnidEntityCollections.ObservationCollection;
import com.naturalist.arachnids.ArachnidEntityCollections.OrderCollection;
import com.naturalist.arachnids.ArachnidEntityCollections.SpeciesCollection;
import com.naturalist.data.EntityQuery;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;

import java.util.Optional;
import java.util.Set;

/**
 * Namespace query for the arachnids top-level sub-context — the single discoverable
 * entry point for reading arachnid catalog data.
 *
 * <p>Nested queries scope to a single entity each:
 * <ul>
 *   <li>{@link OrderQuery} — {@link ArachnidOrder} entities.</li>
 *   <li>{@link FamilyQuery} — {@link ArachnidFamily} entities.</li>
 *   <li>{@link GenusQuery} — {@link ArachnidGenus} entities.</li>
 *   <li>{@link SpeciesQuery} — {@link ArachnidSpecies} entities.</li>
 *   <li>{@link ObservationQuery} / {@link ImageQuery} — observations and their photographs.</li>
 * </ul>
 *
 * <p><b>Usage:</b>
 * <pre>{@code
 * arachnidQuery.orders().getByName(orderName);
 * arachnidQuery.families().forOrderName(orderName);   // families under an order
 * arachnidQuery.genera().forFamilyName(familyName);   // genera under a family
 * arachnidQuery.species().forGenusName(genusName);    // species under a genus
 * arachnidQuery.huntingStrategyOf(rankName);          // effective strategy at any rank
 * }</pre>
 */
public interface ArachnidQuery {

    EolPageQuery eolPages();

    OrderQuery orders();

    FamilyQuery families();

    GenusQuery genera();

    SpeciesQuery species();

    ObservationQuery observations();

    ImageQuery images();

    /**
     * The effective {@link HuntingStrategy} of a taxon at the given rank. A species answers
     * its own when it states one, else its genus's family's; a genus answers its family's;
     * a family answers its own. An order answers empty — an order spans too many ways of
     * hunting for one strategy to be true of it. Also empty when no record exists at that
     * rank name.
     */
    Optional<HuntingStrategy> huntingStrategyOf(ArachnidRankName rankName);

    interface OrderQuery extends EntityQuery<ArachnidOrderName, ArachnidOrder, OrderCollection> {
    }

    interface FamilyQuery extends EntityQuery<ArachnidFamilyName, ArachnidFamily, FamilyCollection> {

        /** Families under an order, joined on the family's typed upward FK. */
        FamilyCollection forOrderName(ArachnidOrderName orderName);

        /** Batched sibling of {@link #forOrderName(ArachnidOrderName)} across a set of orders. */
        FamilyCollection forOrderNames(Set<ArachnidOrderName> orderNames);
    }

    interface GenusQuery extends EntityQuery<ArachnidGenusName, ArachnidGenus, GenusCollection> {

        /**
         * Genera under a family, joined on the genus's typed {@link ArachnidGenus#familyName()}
         * upward FK — the family &rarr; genera rollup the family detail page renders.
         */
        GenusCollection forFamilyName(ArachnidFamilyName familyName);

        /** Batched sibling of {@link #forFamilyName(ArachnidFamilyName)} across a set of families. */
        GenusCollection forFamilyNames(Set<ArachnidFamilyName> familyNames);
    }

    interface SpeciesQuery extends EntityQuery<ArachnidSpeciesName, ArachnidSpecies, SpeciesCollection> {

        /**
         * Species under a genus, joined on the species' typed
         * {@link ArachnidSpecies#genusName()} upward FK — the genus &rarr; species rollup.
         */
        SpeciesCollection forGenusName(ArachnidGenusName genusName);

        /** Batched sibling of {@link #forGenusName(ArachnidGenusName)} across a set of genera. */
        SpeciesCollection forGenusNames(Set<ArachnidGenusName> genusNames);
    }

    interface ObservationQuery extends EntityQuery<ArachnidObservationId,
            OrganismObservation<ArachnidObservationId, ArachnidRankName>, ObservationCollection> {
    }

    interface ImageQuery extends EntityQuery<ArachnidImageId,
            OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>, ImageCollection> {

        /**
         * All photographs attached at the given rank name. Attachment is by the image's typed
         * {@link OrganismImage#parentName()}, so a genus-level identification surfaces the
         * genus's own photos, not its species'.
         */
        ImageCollection forParentName(ArachnidRankName parentName);

        /** Batched sibling of {@link #forParentName(ArachnidRankName)} across a set of ranks. */
        ImageCollection forParentNames(Set<ArachnidRankName> parentNames);

        /**
         * The photographs of each rank's whole subtree, grouped under that rank: a photo of a species
         * is in its genus's, family's and order's group. Every requested rank is a key, empty when its
         * subtree has no photos. When one requested rank lies below another, a photo goes to the
         * nearer one only, so ask with siblings. The child cards of a rank page read their pictures
         * from this; the page's own photos stay {@link #forParentName(ArachnidRankName)}, so none
         * shows twice.
         */
        ImageGallery forRankHierarchies(Set<ArachnidRankName> rankNames);
    }

    /**
     * The catalogued ranks and the EOL pages that name them, both ways, each in one batched read.
     * Which rank an EOL page names, and which page a rank is named by, are asked of what the catalogue
     * holds; a page or a rank the catalogue does not hold is simply absent from the answer.
     */
    interface EolPageQuery {

        /** The catalogued rank on each of {@code pages}; a page no catalogued rank holds is absent. */
        Map<EolPageId, ArachnidRankName> ranksOnPages(Set<EolPageId> pages);

        /** The EOL page of each of {@code ranks}; a rank not catalogued, or without a page, is absent. */
        Map<ArachnidRankName, EolPageId> pagesOf(Set<ArachnidRankName> ranks);
    }
}
