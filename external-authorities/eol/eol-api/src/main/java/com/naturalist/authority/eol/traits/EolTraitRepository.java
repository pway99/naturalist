package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

class EolTraitRepository {

    protected interface TraitRepository extends EntityRepository<EolTraitName, EolTrait> {

        /** The page's own records, counted per predicate; empty for a page with none. */
        Map<EolTermUri, Integer> getPredicateCounts(EolPageId page);

        /**
         * Up to {@code perPredicate} of the page's own records of each predicate, by predicate URI and then trait
         * name; {@code perPredicate} is at least 1.
         */
        List<EolTrait> getFirstPerPredicate(EolPageId page, Integer perPredicate);

        /** The page's own records of one predicate, by trait name. */
        Page<EolTrait> getByPageAndPredicate(EolPageId page, EolTermUri predicate, PageRequest request);

        /**
         * Batched sibling of {@link #getPredicateCounts}: each requested page maps to its counts, empty for a page with
         * none.
         */
        Map<EolPageId, Map<EolTermUri, Integer>> getPredicateCountsByPages(Set<EolPageId> pages);

        /**
         * Batched sibling of {@link #getFirstPerPredicate}: each requested page maps to its records, empty for a page
         * with none; {@code perPredicate} is at least 1.
         */
        Map<EolPageId, List<EolTrait>> getFirstPerPredicateByPages(Set<EolPageId> pages, Integer perPredicate);
    }

    protected interface MetadataRepository extends EntityRepository<EolMetadataName, EolTraitMetadata> {
    }

    protected interface TermRepository extends EntityRepository<EolTermName, EolTerm> {
    }

    protected interface ResourceRepository extends EntityRepository<EolResourceName, EolResource> {
    }

    protected interface InheritedTraitRepository extends EntityRepository<EolInheritedTraitName, EolInheritedTrait> {

        /** The links that apply another page's record to this page, by trait name; empty for none. */
        List<EolInheritedTrait> getByPage(EolPageId page);

        /** Batched sibling of {@link #getByPage}: each requested page maps to its links, empty for none. */
        Map<EolPageId, List<EolInheritedTrait>> getByPages(Set<EolPageId> pages);
    }

    protected interface ReleaseRepository extends EntityRepository<EolTraitReleaseName, EolTraitRelease> {

        /** The release with the latest {@code importedAt}; empty when none is imported. */
        Optional<EolTraitRelease> getCurrent();
    }
}
