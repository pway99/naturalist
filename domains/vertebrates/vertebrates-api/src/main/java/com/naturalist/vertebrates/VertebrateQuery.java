package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import java.util.Map;
import com.naturalist.vertebrates.VertebrateEntityCollections.ObservationCollection;
import com.naturalist.vertebrates.VertebrateEntityCollections.ImageGallery;
import com.naturalist.vertebrates.VertebrateEntityCollections.ImageCollection;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.observation.OrganismImage;
import com.naturalist.data.EntityQuery;
import com.naturalist.vertebrates.VertebrateEntityCollections.ActivityCollection;
import com.naturalist.vertebrates.VertebrateEntityCollections.DietCollection;
import com.naturalist.vertebrates.VertebrateEntityCollections.FamilyCollection;
import com.naturalist.vertebrates.VertebrateEntityCollections.GenusCollection;
import com.naturalist.vertebrates.VertebrateEntityCollections.OrderCollection;
import com.naturalist.vertebrates.VertebrateEntityCollections.SpeciesCollection;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The entry point for reading the vertebrates catalogue: the four ranks, the facts every vertebrate may have, and
 * {@link #factsOf} for everything a rank page shows. Bird and reptile facts have queries of their own beside their
 * records.
 */
public interface VertebrateQuery {

    OrderQuery orders();

    FamilyQuery families();

    GenusQuery genera();

    SpeciesQuery species();

    DietQuery diets();

    ActivityQuery activities();

    ObservationQuery observations();

    ImageQuery images();

    EolPageQuery eolPages();

    /**
     * Every fact known of {@code rank}: its own where it has one, else the nearest recorded above it, within the
     * inheritance rules of each kind. Empty when the catalogue does not hold {@code rank}, or cannot walk it up to its
     * order.
     */
    Optional<VertebrateFacts> factsOf(VertebrateRankName rank);

    /**
     * {@link #factsOf(VertebrateRankName)} for a caller that has read the ancestry already, so that no rank is read twice.
     * {@code ranks} are the rank asked about, then each one above it, nearest first, ending in {@code order}'s name.
     */
    VertebrateFacts factsOf(VertebrateOrder order, List<VertebrateRankName> ranks);

    interface OrderQuery extends EntityQuery<VertebrateOrderName, VertebrateOrder, OrderCollection> {

        /** The orders of one group: the birds, or the reptiles. */
        OrderCollection forGroup(VertebrateGroup group);
    }

    interface FamilyQuery extends EntityQuery<VertebrateFamilyName, VertebrateFamily, FamilyCollection> {

        /** The families under an order. */
        FamilyCollection forOrderName(VertebrateOrderName orderName);

        /** Batched sibling of {@link #forOrderName} across a set. */
        FamilyCollection forOrderNames(Set<VertebrateOrderName> orderNames);
    }

    interface GenusQuery extends EntityQuery<VertebrateGenusName, VertebrateGenus, GenusCollection> {

        /** The genera under a family. */
        GenusCollection forFamilyName(VertebrateFamilyName familyName);

        /** Batched sibling of {@link #forFamilyName} across a set. */
        GenusCollection forFamilyNames(Set<VertebrateFamilyName> familyNames);
    }

    interface SpeciesQuery extends EntityQuery<VertebrateSpeciesName, VertebrateSpecies, SpeciesCollection> {

        /** The species under a genus. */
        SpeciesCollection forGenusName(VertebrateGenusName genusName);

        /** Batched sibling of {@link #forGenusName} across a set. */
        SpeciesCollection forGenusNames(Set<VertebrateGenusName> genusNames);
    }

    interface DietQuery extends EntityQuery<VertebrateDietId, VertebrateDiet, DietCollection> {

        /** The facts recorded for each of {@code subjects} itself, never for a rank above, in one read. */
        DietCollection forSubjects(Set<VertebrateRankName> subjects);
    }

    interface ActivityQuery extends EntityQuery<VertebrateActivityId, VertebrateActivity, ActivityCollection> {

        /** The facts recorded for each of {@code subjects} itself, never for a rank above, in one read. */
        ActivityCollection forSubjects(Set<VertebrateRankName> subjects);
    }

    interface ObservationQuery extends EntityQuery<VertebrateObservationId,
            OrganismObservation<VertebrateObservationId, VertebrateRankName>, ObservationCollection> {
    }

    interface ImageQuery extends EntityQuery<VertebrateImageId,
            OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>, ImageCollection> {

        /**
         * All photographs attached at the given rank name. Attachment is by the image's typed
         * {@link OrganismImage#parentName()}, so a genus-level identification surfaces the
         * genus's own photos, not its species'.
         */
        ImageCollection forParentName(VertebrateRankName parentName);

        /** Batched sibling of {@link #forParentName(VertebrateRankName)} across a set of ranks. */
        ImageCollection forParentNames(Set<VertebrateRankName> parentNames);

        /**
         * The photographs of each rank's whole subtree, grouped under that rank: a photo of a species
         * is in its genus's, family's and order's group. Every requested rank is a key, empty when its
         * subtree has no photos. When one requested rank lies below another, a photo goes to the
         * nearer one only, so ask with siblings. The child cards of a rank page read their pictures
         * from this; the page's own photos stay {@link #forParentName(VertebrateRankName)}, so none
         * shows twice.
         */
        ImageGallery forRankHierarchies(Set<VertebrateRankName> rankNames);
    }

    /**
     * The catalogued ranks and the EOL pages that name them, both ways, each in one batched read.
     * Which rank an EOL page names, and which page a rank is named by, are asked of what the catalogue
     * holds; a page or a rank the catalogue does not hold is simply absent from the answer.
     */
    interface EolPageQuery {

        /** The catalogued rank on each of {@code pages}; a page no catalogued rank holds is absent. */
        Map<EolPageId, VertebrateRankName> ranksOnPages(Set<EolPageId> pages);

        /** The EOL page of each of {@code ranks}; a rank not catalogued, or without a page, is absent. */
        Map<VertebrateRankName, EolPageId> pagesOf(Set<VertebrateRankName> ranks);
    }
}
