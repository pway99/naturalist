package com.naturalist.insects;

import com.naturalist.data.EntityQuery;
import java.util.Map;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.insects.InsectEntityCollections.FamilyCollection;
import com.naturalist.insects.InsectEntityCollections.FunctionalRoleCollection;
import com.naturalist.insects.InsectEntityCollections.GenusCollection;
import com.naturalist.insects.InsectEntityCollections.ImageCollection;
import com.naturalist.insects.InsectEntityCollections.ImageGallery;
import com.naturalist.insects.InsectEntityCollections.OrderCollection;
import com.naturalist.insects.InsectEntityCollections.SpeciesCollection;

import java.util.Optional;
import java.util.Set;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.taxonomy.OrganismFeatureView;

/**
 * Namespace query for the insects bounded context — the single discoverable entry point
 * for reading insect catalog data.
 *
 * <p>Nested queries scope to a single consistency concern each:
 * <ul>
 *   <li>{@link SpeciesQuery} — {@link InsectSpeciesInfo} entities in isolation.</li>
 *   <li>{@link ImageQuery} — {@link OrganismImage} entities in isolation.</li>
 *   <li>{@link FamilyQuery} — {@link InsectFamilyInfo} entities in isolation.</li>
 *   <li>{@link GenusQuery} — {@link InsectGenusInfo} entities in isolation.</li>
 *   <li>{@link FunctionalRoleQuery} — {@link InsectFunctionalRole} entities,
 *       carrying the cross-rank {@code (guilds, beneficial)} assignment.</li>
 * </ul>
 *
 * <p><b>Usage:</b>
 * <pre>{@code
 * insectQuery.species().getByName(speciesName);      // InsectSpeciesInfo
 * insectQuery.images().getByName(imageName);         // OrganismImage
 * insectQuery.families().getByName(familyName);      // InsectFamilyInfo
 * insectQuery.genera().getByName(genusName);         // InsectGenusInfo
 * insectQuery.genera().forFamilyName(familyName);    // genera under a family
 * insectQuery.species().forGenusName(genusName);     // species under a genus
 * insectQuery.species().forFamilyName(familyName);   // species under a family (typed FK)
 * insectQuery.functionalRoles().getByGuild(guild);   // InsectFunctionalRoleCollection
 * }</pre>
 */
public interface InsectQuery {

    EolPageQuery eolPages();

    SpeciesQuery species();

    ImageQuery images();

    ObservationQuery observations();

    FamilyQuery families();

    GenusQuery genera();

    FunctionalRoleQuery functionalRoles();

    OrderQuery orders();

    CitationQuery citations();

    FeatureQuery features();

    /**
     * Assembles the full {@link Insect} read model rooted at the given rank name.
     * Resolves the rank chain from the given name up to the order, fetches images,
     * life stages, and citations, then returns the composed result. Returns
     * {@link Optional#empty()} when no entity exists at the given name, or when
     * the name is an {@link InsectSubspeciesName} (no subspecies entity exists yet).
     */
    Optional<Insect> getByName(InsectRankName name);

    interface SpeciesQuery extends EntityQuery<InsectSpeciesName, InsectSpeciesInfo, SpeciesCollection> {

        /**
         * Members of a genus, joined on the species's typed {@link InsectSpeciesInfo#genusName()}
         * upward FK. Species without a catalogued parent genus carry a {@code null}
         * {@code genusName} and are absent from the result.
         */
        SpeciesCollection forGenusName(InsectGenusName genusName);

        /**
         * Members of a family, resolved through its genera: each species joins on its typed
         * {@link InsectSpeciesInfo#genusName()} upward FK, and each genus on its family (e.g.
         * {@code battus-philenor} → {@code battus} → {@code papilionidae}). Species whose genus
         * is not catalogued under the family are absent from the result.
         */
        SpeciesCollection forFamilyName(InsectFamilyName familyName);

        /** Batched sibling of {@link #forGenusName(InsectGenusName)} across a set of genera. */
        SpeciesCollection forGenusNames(Set<InsectGenusName> genusNames);
    }

    interface ImageQuery
            extends EntityQuery<InsectImageId, OrganismImage<InsectImageId, InsectObservationId, InsectRankName>, ImageCollection> {

        ImageCollection forParentName(InsectRankName parentName);

        /** Batched sibling of {@link #forParentName(InsectRankName)} across a set of ranks. */
        ImageCollection forParentNames(Set<InsectRankName> parentNames);

        /**
         * Returns all images for the given rank and all descendant ranks in the
         * Linnaean hierarchy. For a species, this is just the species' own images.
         * For a genus, it includes the genus' images plus all member species' images.
         * For a family, it walks genera and their species. For an order, it walks
         * families, genera, and species.
         */
        ImageCollection forRankHierarchy(InsectRankName rankName);

        /**
         * Batched sibling of {@link #forRankHierarchy(InsectRankName)}: for each root rank in
         * {@code rankNames}, its subtree images, returned as an {@link ImageGallery} keyed by that
         * root. Resolves every root's subtree in a fixed number of batched queries rather than one
         * {@code forRankHierarchy} call per root — the fan-out the query-hygiene gate forbids when
         * a caller renders a page of ranks each with its own gallery. Every requested root is
         * present as a key, with an empty collection when it has no subtree images.
         *
         * <p>The roots are expected to be <em>mutually non-ancestral</em> — the sibling set a page
         * or a parent's child cards produce (all one rank, or peers). When one root is an ancestor
         * of another the shared subtree's attribution is unspecified; callers with that shape want
         * {@link #forRankHierarchy(InsectRankName)} per root instead.
         */
        ImageGallery forRankHierarchies(Set<InsectRankName> rankNames);
    }

    interface ObservationQuery
            extends EntityQuery<InsectObservationId, OrganismObservation<InsectObservationId, InsectRankName>,
            InsectEntityCollections.ObservationCollection> {

        /** All of a naturalist's observations — used for the species-list "my collection" filter. */
        InsectEntityCollections.ObservationCollection forNaturalist(
                com.naturalist.naturalist.NaturalistName observedBy);

        /**
         * A naturalist's observations restricted to the given ranks — bounded read port for the
         * rank pages (order/family/genus/species detail), which pass the ranks they display to
         * render a per-entity "collected" indicator.
         */
        InsectEntityCollections.ObservationCollection forNaturalistAndSubjects(
                com.naturalist.naturalist.NaturalistName observedBy,
                java.util.Set<InsectRankName> subjects);
    }

    interface FamilyQuery extends EntityQuery<InsectFamilyName, InsectFamilyInfo, FamilyCollection> {

        FamilyCollection forOrderName(InsectOrderName orderName);

        /** Batched sibling of {@link #forOrderName(InsectOrderName)} across a set of orders. */
        FamilyCollection forOrderNames(Set<InsectOrderName> orderNames);
    }

    interface GenusQuery extends EntityQuery<InsectGenusName, InsectGenusInfo, GenusCollection> {

        GenusCollection forFamilyName(InsectFamilyName familyName);

        /** Batched sibling of {@link #forFamilyName(InsectFamilyName)} across a set of families. */
        GenusCollection forFamilyNames(Set<InsectFamilyName> familyNames);

        GenusCollection forOrderName(InsectOrderName orderName);
    }

    interface FunctionalRoleQuery
            extends EntityQuery<InsectFunctionalRoleId, InsectFunctionalRole, FunctionalRoleCollection> {

        FunctionalRoleCollection getByGuild(FunctionalGuild guild);

        Optional<InsectFunctionalRole> getByParentName(InsectRankName parentName);

        /** Batched sibling of {@link #getByParentName(InsectRankName)} across a set of ranks. */
        FunctionalRoleCollection getByParentNames(Set<InsectRankName> parentNames);
    }

    interface OrderQuery extends EntityQuery<InsectOrderName, InsectOrderInfo, OrderCollection> {
    }

    interface CitationQuery {
        InsectCitations findByRankName(InsectRankName rankName);
    }

    interface FeatureQuery {

        /**
         * Returns the lineage-composited, display-ready feature view for the
         * given rank — the full conspicuous-to-diagnostic groups the organism inherits
         * from its ancestry, one {@link OrganismFeatureView.RankGroup} per contributing rank.
         * Never {@code null}; {@link OrganismFeatureView#groups()} is empty when no rank in
         * the ancestry carries a feature assignment.
         */
        OrganismFeatureView<InsectRankName, InsectFeature> findByRankName(InsectRankName subject);

        /**
         * Returns the features assigned to each of the given ranks itself, none it inherits, ordinal-ordered; a rank
         * carrying no assignment carries none. Two batched reads whatever the number of ranks, without walking any
         * ancestry: what a writer reads to leave out the features a rank already carries.
         */
        InsectEntityCollections.AssignedFeatureCollection findAssignedTo(Set<InsectRankName> ranks);

        /**
         * Returns the ranks carrying the given feature — the reverse lookup ("which taxa
         * have chewing mouthparts"). Joins through {@link com.naturalist.taxonomy.OrganismFeatureAssignment} by
         * {@link InsectFeatureId}.
         */
        Set<InsectRankName> findByFeature(InsectFeatureId featureId);

        /** Every catalogued feature, streamed for search-corpus assembly (paged; never fans out). */
        java.util.stream.Stream<InsectFeature> corpus();
    }

    /**
     * The catalogued ranks and the EOL pages that name them, both ways, each in one batched read.
     * Which rank an EOL page names, and which page a rank is named by, are asked of what the catalogue
     * holds; a page or a rank the catalogue does not hold is simply absent from the answer.
     */
    interface EolPageQuery {

        /** The catalogued rank on each of {@code pages}; a page no catalogued rank holds is absent. */
        Map<EolPageId, InsectRankName> ranksOnPages(Set<EolPageId> pages);

        /** The EOL page of each of {@code ranks}; a rank not catalogued, or without a page, is absent. */
        Map<InsectRankName, EolPageId> pagesOf(Set<InsectRankName> ranks);
    }
}
