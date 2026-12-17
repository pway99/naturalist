package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.AttributionCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PageTraitsCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.ResourceCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TermCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TraitCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TraitReleaseCollection;
import com.naturalist.data.EntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;

import java.util.Optional;
import java.util.Set;

/**
 * Namespace query for EOL TraitBank: the single entry point for reading EOL's trait records.
 *
 * <ul>
 *   <li>{@link PageTraitsQuery}: one taxon page's facts, own and inherited, grouped by predicate.</li>
 *   <li>{@link TraitQuery}: trait records, one predicate on a page paged, and their attributions.</li>
 *   <li>{@link TermQuery}: the vocabulary records refer to by URI.</li>
 *   <li>{@link ResourceQuery}: the source datasets and their licences.</li>
 *   <li>{@link ReleaseQuery}: the imported TraitBank releases.</li>
 * </ul>
 */
public interface EolTraitQuery {

    PageTraitsQuery pageTraits();

    TraitQuery traits();

    TermQuery terms();

    ResourceQuery resources();

    ReleaseQuery releases();

    interface PageTraitsQuery {

        /**
         * The page's own and inherited facts, grouped by predicate, the first {@link EolPageTraits#FIRST_PER_GROUP}
         * of each with its attribution; empty when the page has no facts at all.
         */
        Optional<EolPageTraits> forPage(EolPageId page);

        /**
         * Batched sibling of {@link #forPage}: each page that has facts has exactly what {@code forPage} gives for it;
         * a page with none has nothing in the collection. A fixed number of reads, however many pages.
         */
        PageTraitsCollection forPages(Set<EolPageId> pages);
    }

    interface TraitQuery extends EntityQuery<EolTraitName, EolTrait, TraitCollection> {

        /** One predicate on one page: the page's own records, then those it inherits, each by trait name. */
        Page<EolTrait> forPage(EolPageId page, EolTermUri predicate, PageRequest request);

        /** The attributions of these records, read in two selects (resources and metadata) however many there are. */
        AttributionCollection attributions(TraitCollection traits);
    }

    interface TermQuery extends EntityQuery<EolTermName, EolTerm, TermCollection> {

        /** The terms with these URIs; URIs with no term are skipped. */
        TermCollection byUris(Set<EolTermUri> uris);
    }

    interface ResourceQuery extends EntityQuery<EolResourceName, EolResource, ResourceCollection> {

        /** Every source dataset, by name. */
        Page<EolResource> all(PageRequest request);
    }

    interface ReleaseQuery extends EntityQuery<EolTraitReleaseName, EolTraitRelease, TraitReleaseCollection> {

        /** The release imported last; empty when none is imported. */
        Optional<EolTraitRelease> current();
    }
}
