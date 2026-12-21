package com.naturalist.insects;

import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.naturalist.NaturalistName;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.Set;

/**
 * The read port for presentation: every call returns an {@link InsectViews} model.
 * Biology reads stay on {@link InsectQuery}.
 */
public interface InsectViewQuery {
    /**
     * The rank page for {@code name} as {@code viewer} sees it; {@code viewer} null means anonymous.
     * Empty when {@code InsectQuery.getByName(name)} is.
     */
    Optional<InsectViews.RankPage> rankPage(InsectRankName name, @Nullable NaturalistName viewer);

    /**
     * The species card for {@code species} as {@code viewer} sees it, for the naturalist app; {@code viewer} null means
     * anonymous. Built from the {@link #rankPage rank page}, so it reads what that reads. Empty when the catalogue has
     * no such species.
     */
    Optional<InsectSpeciesView> speciesView(InsectSpeciesName species, @Nullable NaturalistName viewer);

    /** A page of the species catalogue as cards; {@code viewer} null means anonymous (no card is collected). */
    Page<InsectViews.SpeciesCard> speciesCards(PageRequest request, @Nullable NaturalistName viewer);

    /**
     * A page over the species {@code viewer} has collected, ordered by species name: those they have observed here and
     * those in {@code recordedElsewhere} (the species of their own journal sightings, which the caller reads; a name the
     * catalogue does not hold is left out). {@code collected} is true on every card returned.
     */
    Page<InsectViews.SpeciesCard> collectedBy(NaturalistName viewer, Set<InsectSpeciesName> recordedElsewhere,
                                              PageRequest request);

    /**
     * The naturalist app's orders screen: the tree rows down to Class Insecta and the page of orders {@code request}
     * names, each with its growth and a gallery photo.
     */
    InsectOrdersView ordersView(PageRequest request);

    /** A page of orders as list cards (no parent). */
    Page<InsectViews.RankCard> orderCards(PageRequest request);

    /** A page of families as list cards; the parent is the order. */
    Page<InsectViews.RankCard> familyCards(PageRequest request);

    /** A page of genera as list cards; the parent is the family. */
    Page<InsectViews.RankCard> genusCards(PageRequest request);
}
